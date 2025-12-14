/*
 * Copyright (C) 2014 The Android Open Source Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.android.systemui.custom;

import android.content.Context;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.TransitionDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import com.android.internal.util.android.ImageHelper;
import com.android.systemui.res.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class AmbientCustomImage extends FrameLayout {

    public static final String TAG = "AmbientCustomImage";
    private static final String AMBIENT_IMAGE_FILE_NAME = "custom_file_ambient_image";

    private Drawable mImage;
    private ImageView mCustomImage;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService mBackgroundExecutor = Executors.newSingleThreadExecutor();
    private final AtomicInteger mLoadGeneration = new AtomicInteger();

    public AmbientCustomImage(Context context) {
        this(context, null);
    }

    public AmbientCustomImage(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public AmbientCustomImage(Context context, AttributeSet attrs, int defStyleAttr) {
        this(context, attrs, defStyleAttr, 0);
    }

    public AmbientCustomImage(Context context, AttributeSet attrs, int defStyleAttr,
            int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
        setClickable(false);
        setFocusable(false);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        mCustomImage = findViewById(R.id.custom_image);
    }

    public void update() {
        final int generation = mLoadGeneration.incrementAndGet();
        mBackgroundExecutor.execute(() -> {
            final Drawable loaded = loadImageDrawable();
            mMainHandler.post(() -> {
                if (generation != mLoadGeneration.get()) {
                    return;
                }
                if (loaded == null) {
                    hide();
                    return;
                }
                mImage = loaded;
                setCustomImage(mImage);
                setVisibility(View.VISIBLE);
            });
        });
    }

    public void hide() {
        mLoadGeneration.incrementAndGet();
        mImage = null;
        if (mCustomImage != null) {
            mCustomImage.setImageDrawable(null);
        }
        setVisibility(View.GONE);
    }

    private Drawable loadImageDrawable() {
        String imageFile = Settings.System.getStringForUser(mContext.getContentResolver(),
                Settings.System.AMBIENT_IMAGE_FILE, UserHandle.USER_CURRENT);
        if (imageFile != null && !imageFile.isEmpty()) {
            return loadFromPath(imageFile);
        }

        String imageUri = Settings.System.getStringForUser(mContext.getContentResolver(),
                Settings.System.AMBIENT_CUSTOM_IMAGE, UserHandle.USER_CURRENT);
        if (imageUri != null && !imageUri.isEmpty()) {
            saveAmbientImage(Uri.parse(imageUri));
        }
        return loadFromPath(new File(mContext.getFilesDir(), AMBIENT_IMAGE_FILE_NAME)
                .getAbsolutePath());
    }

    private Drawable loadFromPath(String path) {
        if (path == null || path.isEmpty()) {
            return null;
        }
        File file = new File(path);
        if (!file.exists()) {
            return null;
        }
        try {
            final android.graphics.Bitmap image = ImageHelper.getCompressedBitmap(path);
            if (image == null) {
                return null;
            }
            return new BitmapDrawable(mContext.getResources(), image);
        } catch (Exception e) {
            Log.e(TAG, "Failed to load ambient image from " + path, e);
            return null;
        }
    }

    private void saveAmbientImage(Uri imageUri) {
        try (InputStream imageStream = mContext.getContentResolver().openInputStream(imageUri)) {
            if (imageStream == null) {
                return;
            }
            File file = new File(mContext.getFilesDir(), AMBIENT_IMAGE_FILE_NAME);
            if (file.exists()) {
                file.delete();
            }
            try (FileOutputStream output = new FileOutputStream(file)) {
                byte[] buffer = new byte[8 * 1024];
                int read;
                while ((read = imageStream.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                }
                output.flush();
            }
        } catch (IOException e) {
            Log.e(TAG, "Save ambient image failed " + imageUri, e);
        }
    }

    private void setCustomImage(final Drawable dw) {
        if (mCustomImage == null || dw == null) {
            return;
        }
        if (mCustomImage.getDrawable() != null) {
            Drawable[] arrayDrawable = new Drawable[2];
            arrayDrawable[0] = mCustomImage.getDrawable();
            arrayDrawable[1] = dw;
            TransitionDrawable transitionDrawable = new TransitionDrawable(arrayDrawable);
            transitionDrawable.setCrossFadeEnabled(true);
            mCustomImage.setImageDrawable(transitionDrawable);
            transitionDrawable.startTransition(1000);
        } else {
            mCustomImage.setImageDrawable(dw);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        hide();
        mBackgroundExecutor.shutdownNow();
        super.onDetachedFromWindow();
    }
}
