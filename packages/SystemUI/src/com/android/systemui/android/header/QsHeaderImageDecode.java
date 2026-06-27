/*
 * Copyright (C) 2026 BMobile
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 */
package com.android.systemui.android.header;

import android.content.Context;
import android.graphics.ImageDecoder;
import android.util.DisplayMetrics;
import android.util.Size;

/**
 * Decode sizing for animated QS header GIFs/WebP.
 * Keep near-original frame size and let ImageView CENTER_CROP fill the panel —
 * do not rebake/letterbox to full panel pixels (that boxed/broke gallery look).
 */
public final class QsHeaderImageDecode {

    /** Soft cap so large uploads still decode safely. */
    private static final int MAX_DECODE_DIMENSION_PX = 2048;
    /** Static file decode cap — avoids OOM without blocking the UI on full-panel re-encode. */
    private static final int MAX_STATIC_DECODE_DIMENSION_PX = 2048;

    private QsHeaderImageDecode() {}

    public static int[] getPanelCoverSizePx(Context context) {
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int width = Math.max(dm.widthPixels, 1);
        int height = Math.max(dm.heightPixels, 1);
        return new int[] {width, height};
    }

    public static int computeInSampleSize(int srcWidth, int srcHeight, int maxDimension) {
        if (srcWidth <= 0 || srcHeight <= 0) {
            return 1;
        }
        int maxSrc = Math.max(srcWidth, srcHeight);
        if (maxSrc <= maxDimension) {
            return 1;
        }
        int sample = 1;
        while (maxSrc / sample > maxDimension) {
            sample *= 2;
        }
        return sample;
    }

    public static int computeStaticInSampleSize(int srcWidth, int srcHeight) {
        return computeInSampleSize(srcWidth, srcHeight, MAX_STATIC_DECODE_DIMENSION_PX);
    }

    /**
     * Prefer original aspect; only downscale if larger than {@link #MAX_DECODE_DIMENSION_PX}.
     * Display uses CENTER_CROP so we must not stretch frames to panel size here.
     */
    public static int[] computeCoverDecodeSize(int srcWidth, int srcHeight, Context context) {
        if (srcWidth <= 0 || srcHeight <= 0) {
            return new int[] {540, 304};
        }
        final int maxSrc = Math.max(srcWidth, srcHeight);
        if (maxSrc <= MAX_DECODE_DIMENSION_PX) {
            return new int[] {srcWidth, srcHeight};
        }
        float scale = MAX_DECODE_DIMENSION_PX / (float) maxSrc;
        return new int[] {
            Math.max(1, Math.round(srcWidth * scale)),
            Math.max(1, Math.round(srcHeight * scale)),
        };
    }

    public static void configureAnimatedDecoder(
            ImageDecoder decoder, ImageDecoder.ImageInfo info, Context context) {
        Size size = info.getSize();
        int[] target = computeCoverDecodeSize(size.getWidth(), size.getHeight(), context);
        decoder.setTargetSize(target[0], target[1]);
        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
    }
}
