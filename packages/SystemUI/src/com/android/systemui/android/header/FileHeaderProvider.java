/*
 *  Copyright (C) 2018 The OmniROM Project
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
 *
 */

package com.android.systemui.android.header;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.UserHandle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.util.Calendar;

public class FileHeaderProvider implements
        StatusBarHeaderMachine.IStatusBarHeaderProvider {

    public static final String TAG = "FileHeaderProvider";
    private static final boolean DEBUG = false;
    private static final int MAX_LOAD_RETRIES = 10;
    private static final long RETRY_DELAY_MS = 1500L;

    private Context mContext;
    private Drawable mImage = null;
    private String mLastLoadedPath = null;
    private boolean mIsEnabled = false;
    private int mLoadRetryCount = 0;
    private final Handler mRetryHandler = new Handler(Looper.getMainLooper());
    private final Runnable mRetryLoadRunnable = new Runnable() {
        @Override
        public void run() {
            if (mIsEnabled && mImage == null) {
                loadHeaderImageInternal(true);
            }
        }
    };

    public FileHeaderProvider(Context context) {
        mContext = context;
    }

    @Override
    public String getName() {
        return "file";
    }

    @Override
    public void settingsChanged(Uri uri) {
        if (!mIsEnabled) {
            return;
        }
        final String newPath = getCustomHeaderPath();
        if (TextUtils.equals(newPath, mLastLoadedPath) && mImage != null) {
            return;
        }
        cleanupCurrentImage();
        mLastLoadedPath = null;
        mLoadRetryCount = 0;
        mRetryHandler.removeCallbacks(mRetryLoadRunnable);
        if (isCustomHeaderEnabled()) {
            loadHeaderImageInternal(false);
        }
    }
    
    private boolean isCustomHeaderEnabled() {
        return Settings.System.getIntForUser(mContext.getContentResolver(),
                Settings.System.STATUS_BAR_CUSTOM_HEADER, 0,
                UserHandle.USER_CURRENT) == 1;
    }
    
    private String getCustomHeaderPath() {
        return Settings.System.getStringForUser(mContext.getContentResolver(),
                    Settings.System.STATUS_BAR_FILE_HEADER_IMAGE,
                    UserHandle.USER_CURRENT);
    }

    @Override
    public void enableProvider() {
        mIsEnabled = true;
        if (isCustomHeaderEnabled()) {
            loadHeaderImage();
            // Animation starts when the drawable is bound to the QS ImageView.
        }
    }

    @Override
    public void disableProvider() {
        mIsEnabled = false;
        mLoadRetryCount = 0;
        mRetryHandler.removeCallbacks(mRetryLoadRunnable);
        stopAnimationIfNeeded();
    }

    private void loadHeaderImage() {
        loadHeaderImageInternal(false);
    }

    private void loadHeaderImageInternal(boolean isRetry) {
        if (mContext == null) return;
        String path = getCustomHeaderPath();
        if (path == null || path.isEmpty()) return;

        if (!isRetry && TextUtils.equals(path, mLastLoadedPath) && mImage != null) {
            return;
        }

        if (path.startsWith("android.resource://")) {
            Uri uri = Uri.parse(path);
            if (loadAnimatedImageFromUri(uri, path) || loadStaticImageFromUri(uri, path)) {
                mLastLoadedPath = path;
                mLoadRetryCount = 0;
                mRetryHandler.removeCallbacks(mRetryLoadRunnable);
                notifyLoadCompleted(isRetry);
            } else {
                scheduleLoadRetry(path);
            }
            return;
        }
        
        // Handle content:// URIs (from file picker)
        if (path.startsWith("content://") || path.startsWith("file://")) {
            Uri uri = Uri.parse(path);
            String lowerPath = path.toLowerCase();
            boolean isAnimatedCandidate = lowerPath.endsWith(".gif") || lowerPath.endsWith(".webp")
                    || QsHeaderGifSlowdown.isGifPath(path);

            if (isAnimatedCandidate && loadAnimatedImageFromUri(uri, path)) {
                mLastLoadedPath = path;
                mLoadRetryCount = 0;
                mRetryHandler.removeCallbacks(mRetryLoadRunnable);
                notifyLoadCompleted(isRetry);
                return;
            }
            if (loadStaticImageFromUri(uri, path)) {
                mLastLoadedPath = path;
                mLoadRetryCount = 0;
                mRetryHandler.removeCallbacks(mRetryLoadRunnable);
                notifyLoadCompleted(isRetry);
            } else {
                scheduleLoadRetry(path);
            }
            return;
        }

        // Handle file paths
        File file = new File(path);
        if (!file.exists()) {
            Log.w(TAG, "Custom header file missing: " + path + " (retry " + mLoadRetryCount + ")");
            mLastLoadedPath = null;
            scheduleLoadRetry(path);
            return;
        }

        String lowerPath = path.toLowerCase();
        boolean isAnimatedCandidate = lowerPath.endsWith(".gif") || lowerPath.endsWith(".webp")
                || QsHeaderGifSlowdown.isGifPath(path);
        if (isAnimatedCandidate && loadAnimatedImage(file, path)) {
            mLastLoadedPath = path;
            mLoadRetryCount = 0;
            mRetryHandler.removeCallbacks(mRetryLoadRunnable);
            notifyLoadCompleted(isRetry);
            return;
        }

        if (loadStaticImage(path)) {
            mLastLoadedPath = path;
            mLoadRetryCount = 0;
            mRetryHandler.removeCallbacks(mRetryLoadRunnable);
            notifyLoadCompleted(isRetry);
        } else {
            mLastLoadedPath = null;
            scheduleLoadRetry(path);
        }
    }

    private void scheduleLoadRetry(String path) {
        if (!mIsEnabled || mLoadRetryCount >= MAX_LOAD_RETRIES) {
            return;
        }
        if (!TextUtils.equals(path, getCustomHeaderPath())) {
            return;
        }
        mLoadRetryCount++;
        mRetryHandler.removeCallbacks(mRetryLoadRunnable);
        mRetryHandler.postDelayed(mRetryLoadRunnable, RETRY_DELAY_MS);
    }

    /** Ping header observers after a deferred load (e.g. boot race with Settings). */
    private void notifyLoadCompleted(boolean fromRetry) {
        if (!fromRetry) {
            return;
        }
        try {
            mContext.getContentResolver().notifyChange(
                    Settings.System.getUriFor(Settings.System.STATUS_BAR_FILE_HEADER_IMAGE),
                    null);
        } catch (Exception ignored) {
        }
    }

    @Override
    public Drawable getCurrent(final Calendar now) {
        if (mImage == null && isCustomHeaderEnabled()) {
        loadHeaderImage();
        }
        return mImage;
    }

    private boolean loadAnimatedImage(File imageFile, String path) {
        try {
            ImageDecoder.Source source = QsHeaderGifSlowdown.createSource(imageFile);
            Drawable drawable = ImageDecoder.decodeDrawable(source,
                    (decoder, info, src) ->
                            QsHeaderImageDecode.configureAnimatedDecoder(decoder, info, mContext));
            if (drawable == null) {
                Log.w(TAG, "ImageDecoder returned null for " + path);
                return false;
            }
            cleanupCurrentImage();
            mImage = drawable;
            if (drawable instanceof AnimatedImageDrawable) {
                AnimatedImageDrawable animDrawable = (AnimatedImageDrawable) drawable;
                animDrawable.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
                // Do not start() here — no ImageView callback yet. ShadeHeaderController
                // starts animation after setImageDrawable via QsHeaderAnimatable.
                if (DEBUG) Log.d(TAG, "Animated header applied: " + path);
            }
            return true;
        } catch (IOException | OutOfMemoryError e) {
            Log.e(TAG, "Failed to load animated header: " + path, e);
        }
        return false;
    }

    private boolean loadStaticImage(String path) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, options);
        if (options.outWidth <= 0 || options.outHeight <= 0) {
            Log.w(TAG, "Invalid image bounds for " + path);
            return false;
        }
        options.inSampleSize =
                QsHeaderImageDecode.computeStaticInSampleSize(
                        options.outWidth, options.outHeight);
        options.inJustDecodeBounds = false;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try {
            Bitmap bitmap = BitmapFactory.decodeFile(path, options);
            if (bitmap == null) {
                Log.w(TAG, "Failed to decode bitmap for " + path);
                return false;
            }
            cleanupCurrentImage();
            mImage = new BitmapDrawable(mContext.getResources(), bitmap);
            if (DEBUG) Log.d(TAG, "Static header applied: " + path);
            return true;
        } catch (OutOfMemoryError e) {
            Log.e(TAG, "OOM decoding header: " + path, e);
            return false;
        }
    }

    private boolean loadAnimatedImageFromUri(Uri uri, String path) {
        try {
            ContentResolver resolver = mContext.getContentResolver();
            ImageDecoder.Source source = QsHeaderGifSlowdown.createSource(resolver, uri, path);
            Drawable drawable = ImageDecoder.decodeDrawable(source,
                    (decoder, info, src) ->
                            QsHeaderImageDecode.configureAnimatedDecoder(decoder, info, mContext));
            if (drawable == null) {
                Log.w(TAG, "ImageDecoder returned null for URI: " + path);
                return false;
            }
            cleanupCurrentImage();
            mImage = drawable;
            if (drawable instanceof AnimatedImageDrawable) {
                AnimatedImageDrawable animDrawable = (AnimatedImageDrawable) drawable;
                animDrawable.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
                // Do not start() here — no ImageView callback yet. ShadeHeaderController
                // starts animation after setImageDrawable via QsHeaderAnimatable.
                if (DEBUG) Log.d(TAG, "Animated header applied from URI: " + path);
            }
            return true;
        } catch (SecurityException e) {
            Log.e(TAG, "SecurityException: SystemUI lacks permission to access picker URI: " + path + " - This is expected for photo picker URIs", e);
            // Don't crash - just log the error. The photo picker grants temporary access that SystemUI can't use.
        } catch (IOException | OutOfMemoryError e) {
            Log.e(TAG, "Failed to load animated header from URI: " + path, e);
        } catch (Exception e) {
            Log.e(TAG, "Unexpected exception loading animated header from URI: " + path, e);
        }
        return false;
    }

    private boolean loadStaticImageFromUri(Uri uri, String path) {
        try {
            ContentResolver resolver = mContext.getContentResolver();
            ParcelFileDescriptor pfd = resolver.openFileDescriptor(uri, "r");
            if (pfd == null) {
                Log.w(TAG, "Failed to open file descriptor for URI: " + path);
                return false;
            }

            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFileDescriptor(pfd.getFileDescriptor(), null, options);
            if (options.outWidth <= 0 || options.outHeight <= 0) {
                Log.w(TAG, "Invalid image bounds for URI: " + path);
                pfd.close();
                return false;
            }
            options.inSampleSize =
                    QsHeaderImageDecode.computeStaticInSampleSize(
                            options.outWidth, options.outHeight);
            options.inJustDecodeBounds = false;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;

            Bitmap bitmap = BitmapFactory.decodeFileDescriptor(pfd.getFileDescriptor(), null, options);
            pfd.close();

            if (bitmap == null) {
                Log.w(TAG, "Failed to decode bitmap from URI: " + path);
                return false;
            }
            cleanupCurrentImage();
            mImage = new BitmapDrawable(mContext.getResources(), bitmap);
            if (DEBUG) Log.d(TAG, "Static header applied from URI: " + path);
            return true;
        } catch (SecurityException e) {
            Log.e(TAG, "SecurityException: SystemUI lacks permission to access picker URI: " + path + " - This is expected for photo picker URIs", e);
        } catch (IOException | OutOfMemoryError e) {
            Log.e(TAG, "Failed to load static header from URI: " + path, e);
        } catch (Exception e) {
            Log.e(TAG, "Unexpected exception loading static header from URI: " + path, e);
        }
        return false;
    }

    private void cleanupCurrentImage() {
        if (mImage instanceof AnimatedImageDrawable) {
            AnimatedImageDrawable anim = (AnimatedImageDrawable) mImage;
            if (anim.isRunning()) {
                anim.stop();
            }
        } else if (mImage instanceof BitmapDrawable) {
            Bitmap bmp = ((BitmapDrawable) mImage).getBitmap();
            if (bmp != null && !bmp.isRecycled()) {
                bmp.recycle();
            }
        }
        mImage = null;
    }

    private void startAnimationIfNeeded() {
        if (mImage instanceof AnimatedImageDrawable) {
            AnimatedImageDrawable anim = (AnimatedImageDrawable) mImage;
            if (!anim.isRunning()) {
                anim.start();
            }
        }
    }

    private void stopAnimationIfNeeded() {
        if (mImage instanceof AnimatedImageDrawable) {
            AnimatedImageDrawable anim = (AnimatedImageDrawable) mImage;
            if (anim.isRunning()) {
                anim.stop();
            }
        }
    }
}
