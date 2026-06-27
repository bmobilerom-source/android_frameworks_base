/*
 * Copyright (C) 2026 BMobile
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 */
package com.android.systemui.android.header;

import android.content.ContentResolver;
import android.graphics.ImageDecoder;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;

/**
 * Slows bundled and user GIF headers by scaling Graphic Control Extension frame delays
 * before {@link ImageDecoder} builds an {@link android.graphics.drawable.AnimatedImageDrawable}.
 */
public final class QsHeaderGifSlowdown {

    /** Scale GIF frame delays so animated headers feel less hectic in QS. */
    public static final float DURATION_MULTIPLIER = 2.5f;

    private static final int BLOCK_TRAILER = 0x3B;
    private static final int EXTENSION_INTRODUCER = 0x21;
    private static final int IMAGE_DESCRIPTOR = 0x2C;
    private static final int GCE_LABEL = 0xF9;
    private static final int GCE_BLOCK_SIZE = 0x04;
    /** GIF stores 0 delay as unset; decoders typically treat that as ~100 ms. */
    private static final int DEFAULT_DELAY_CENTISECONDS = 10;
    private static final int MAX_DELAY_CENTISECONDS = 65535;

    private QsHeaderGifSlowdown() {}

    public static boolean isGifPath(String path) {
        if (path == null) {
            return false;
        }
        final String lower = path.toLowerCase();
        if (lower.endsWith(".gif")) {
            return true;
        }
        // Settings stores android.resource://.../raw/qs_header_anim_* (no .gif suffix).
        return lower.contains("qs_header_anim_") || lower.contains("/raw/qs_header_anim");
    }

    public static ImageDecoder.Source createSource(File file) throws IOException {
        if (!isGifPath(file.getName())) {
            return ImageDecoder.createSource(file);
        }
        return ImageDecoder.createSource(ByteBuffer.wrap(slowGifDelays(Files.readAllBytes(file.toPath()))));
    }

    public static ImageDecoder.Source createSource(
            ContentResolver resolver, Uri uri, String pathHint) throws IOException {
        final String hint = pathHint != null ? pathHint
                : (uri != null ? uri.getLastPathSegment() : null);
        if (!isGifPath(hint)) {
            return ImageDecoder.createSource(resolver, uri);
        }
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) {
                throw new IOException("Unable to open " + uri);
            }
            return ImageDecoder.createSource(ByteBuffer.wrap(slowGifDelays(in.readAllBytes())));
        }
    }

    static byte[] slowGifDelays(byte[] gif) {
        if (DURATION_MULTIPLIER <= 1.0f || gif.length < 13) {
            return gif;
        }
        if (!isGifHeader(gif)) {
            return gif;
        }
        byte[] out = gif.clone();
        int pos = skipLogicalScreenDescriptor(out, 6);
        if (pos < 0) {
            return gif;
        }
        while (pos < out.length) {
            final int block = out[pos] & 0xFF;
            if (block == BLOCK_TRAILER) {
                break;
            }
            if (block == EXTENSION_INTRODUCER) {
                pos = scaleGraphicControlDelay(out, pos);
            } else if (block == IMAGE_DESCRIPTOR) {
                pos = skipImageDescriptor(out, pos);
            } else {
                break;
            }
        }
        return out;
    }

    private static boolean isGifHeader(byte[] gif) {
        return gif.length >= 6
                && gif[0] == 'G' && gif[1] == 'I' && gif[2] == 'F'
                && gif[3] == '8' && (gif[4] == '7' || gif[4] == '9') && gif[5] == 'a';
    }

    private static int skipLogicalScreenDescriptor(byte[] gif, int pos) {
        if (pos + 7 > gif.length) {
            return -1;
        }
        final int packed = gif[pos + 4] & 0xFF;
        pos += 7;
        if ((packed & 0x80) != 0) {
            final int tableBytes = 3 * (1 << ((packed & 0x07) + 1));
            pos += tableBytes;
        }
        return pos <= gif.length ? pos : -1;
    }

    private static int scaleGraphicControlDelay(byte[] gif, int pos) {
        if (pos + 3 > gif.length) {
            return gif.length;
        }
        final int label = gif[pos + 1] & 0xFF;
        final int blockSize = gif[pos + 2] & 0xFF;
        if (label == GCE_LABEL && blockSize == GCE_BLOCK_SIZE && pos + 2 + blockSize + 1 <= gif.length) {
            final int delayIndex = pos + 4;
            int delayCentiseconds =
                    (gif[delayIndex] & 0xFF) | ((gif[delayIndex + 1] & 0xFF) << 8);
            if (delayCentiseconds == 0) {
                delayCentiseconds = DEFAULT_DELAY_CENTISECONDS;
            }
            int scaled = Math.min(
                    MAX_DELAY_CENTISECONDS, Math.round(delayCentiseconds * DURATION_MULTIPLIER));
            if (scaled < 1) {
                scaled = 1;
            }
            gif[delayIndex] = (byte) (scaled & 0xFF);
            gif[delayIndex + 1] = (byte) ((scaled >> 8) & 0xFF);
        }
        return skipExtensionBlock(gif, pos);
    }

    private static int skipExtensionBlock(byte[] gif, int pos) {
        if (pos + 2 >= gif.length) {
            return gif.length;
        }
        final int label = gif[pos + 1] & 0xFF;
        pos += 2;
        if (label == GCE_LABEL) {
            if (pos >= gif.length) {
                return gif.length;
            }
            final int blockSize = gif[pos] & 0xFF;
            return Math.min(gif.length, pos + 1 + blockSize + 1);
        }
        return skipDataSubBlocks(gif, pos);
    }

    private static int skipImageDescriptor(byte[] gif, int pos) {
        if (pos + 10 > gif.length) {
            return gif.length;
        }
        final int packed = gif[pos + 9] & 0xFF;
        pos += 10;
        if ((packed & 0x80) != 0) {
            final int tableBytes = 3 * (1 << ((packed & 0x07) + 1));
            pos += tableBytes;
        }
        if (pos >= gif.length) {
            return gif.length;
        }
        pos++; // LZW minimum code size
        return skipDataSubBlocks(gif, pos);
    }

    private static int skipDataSubBlocks(byte[] gif, int pos) {
        while (pos < gif.length) {
            final int blockSize = gif[pos] & 0xFF;
            pos++;
            if (blockSize == 0) {
                break;
            }
            pos += blockSize;
        }
        return Math.min(gif.length, pos);
    }
}
