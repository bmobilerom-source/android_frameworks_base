/*
 * Copyright (C) 2014 The Android Open Source Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */
package com.android.systemui.custom;

import android.animation.ValueAnimator;
import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.android.settingslib.Utils;
import com.android.systemui.res.R;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AmbientText extends FrameLayout {

    private static final String TAG = "AmbientText";

    private ValueAnimator mTextAnimator;
    private AODClockView mAODClockView;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService mBackgroundExecutor = Executors.newSingleThreadExecutor();

    public AmbientText(Context context) {
        this(context, null);
    }

    public AmbientText(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public AmbientText(Context context, AttributeSet attrs, int defStyleAttr) {
        this(context, attrs, defStyleAttr, 0);
    }

    public AmbientText(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
        setClickable(false);
        setFocusable(false);
        initializeAODComponents();
    }

    public void update() {
        updateAODComponents();
    }

    /** Hide overlay and stop all animations immediately. */
    public void hide() {
        stopAnimations();
        if (mAODClockView != null) {
            mAODClockView.stopAnimationLoop();
            mAODClockView.setVisibility(View.GONE);
        }
        final TextView textView = findViewById(R.id.ambient_text);
        if (textView != null) {
            textView.setAlpha(1f);
        }
        setVisibility(View.GONE);
    }

    public void stopAnimations() {
        if (mTextAnimator != null) {
            mTextAnimator.cancel();
            mTextAnimator = null;
        }
    }

    private void initializeAODComponents() {
        mAODClockView = new AODClockView(getContext());
        final int clockSize = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 230,
                getResources().getDisplayMetrics());
        FrameLayout.LayoutParams clockParams = new FrameLayout.LayoutParams(clockSize, clockSize);
        clockParams.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        clockParams.topMargin = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 60,
                getResources().getDisplayMetrics());
        mAODClockView.setLayoutParams(clockParams);
        mAODClockView.setVisibility(View.GONE);
        addView(mAODClockView);
    }

    private void updateAODComponents() {
        final ContentResolver resolver = getContext().getContentResolver();
        final TextView textView = findViewById(R.id.ambient_text);
        if (textView == null) {
            return;
        }

        final String text = Settings.System.getStringForUser(resolver,
                Settings.System.AMBIENT_TEXT_STRING, UserHandle.USER_CURRENT);
        final String displayText = combineInboxAiLine(resolver, text);
        final boolean hasText = !TextUtils.isEmpty(displayText);

        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) textView.getLayoutParams();
        final int align = Settings.System.getIntForUser(resolver,
                Settings.System.AMBIENT_TEXT_ALIGNMENT, 3, UserHandle.USER_CURRENT);

        switch (align) {
            case 0:
                textView.setGravity(Gravity.START | Gravity.TOP);
                lp.gravity = Gravity.START | Gravity.TOP;
                break;
            case 1:
                textView.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                lp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
                break;
            case 2:
                textView.setGravity(Gravity.START | Gravity.BOTTOM);
                lp.gravity = Gravity.START | Gravity.BOTTOM;
                break;
            case 4:
                textView.setGravity(Gravity.END | Gravity.TOP);
                lp.gravity = Gravity.END | Gravity.TOP;
                break;
            case 5:
                textView.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                lp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
                break;
            case 6:
                textView.setGravity(Gravity.END | Gravity.BOTTOM);
                lp.gravity = Gravity.END | Gravity.BOTTOM;
                break;
            case 3:
            default:
                textView.setGravity(Gravity.CENTER);
                lp.gravity = Gravity.CENTER;
                break;
        }

        if (mAODClockView != null && mAODClockView.getVisibility() == View.VISIBLE) {
            lp.topMargin = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 140,
                    getResources().getDisplayMetrics());
        } else {
            lp.topMargin = hasText ? (int) TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 120, getResources().getDisplayMetrics()) : 0;
        }

        textView.setLayoutParams(lp);
        textView.setText(displayText);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_PX, updateTextSize());
        textView.setVisibility(hasText ? View.VISIBLE : View.GONE);

        updateAODClock(hasText);
    }

    private static String combineInboxAiLine(ContentResolver resolver, String ambientText) {
        if (Settings.System.getIntForUser(resolver, "bmobile_inboxai_out_aod", 0,
                UserHandle.USER_CURRENT) != 1) {
            return ambientText;
        }
        final String inboxLine = readInboxAodLine(resolver);
        if (TextUtils.isEmpty(inboxLine)) {
            return ambientText;
        }
        if (TextUtils.isEmpty(ambientText)) {
            return inboxLine;
        }
        return ambientText + "\n" + inboxLine;
    }

    private static String readInboxAodLine(ContentResolver resolver) {
        final String settingsLine = Settings.System.getStringForUser(resolver,
                "bmobile_inboxai_aod_line", UserHandle.USER_CURRENT);
        if (!TextUtils.isEmpty(settingsLine)) {
            return settingsLine;
        }
        final Uri aodUri = Uri.parse("content://com.bmobile.inboxai.status/aod");
        try (Cursor cursor = resolver.query(aodUri, new String[] {"aod_line"},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        } catch (RuntimeException ignored) {
        }
        return "";
    }

    private void updateAODClock(boolean hasText) {
        // TODO(dev): custom AOD clock styles disabled — lock screen clock is used instead.
        // Re-enable when AODClockView overlay is fixed and aod_clock_style returns to Settings.
        if (mAODClockView == null) {
            return;
        }
        mAODClockView.stopAnimationLoop();
        mAODClockView.setVisibility(View.GONE);
    }

    private int updateTextSize() {
        final ContentResolver resolver = mContext.getContentResolver();
        final int ambientTextSize = Settings.System.getIntForUser(resolver,
                Settings.System.AMBIENT_TEXT_SIZE, 30, UserHandle.USER_CURRENT);
        return (int) mContext.getResources().getDimension(R.dimen.amb_font_base_multiplier_dp)
                * ambientTextSize;
    }

    public void animateText(boolean enableAnimation) {
        final TextView text = findViewById(R.id.ambient_text);
        if (text == null || text.getVisibility() != View.VISIBLE) {
            stopAnimations();
            return;
        }

        stopAnimations();

        final int textColorType = Settings.System.getIntForUser(mContext.getContentResolver(),
                Settings.System.AMBIENT_TEXT_TYPE_COLOR, 0, UserHandle.USER_CURRENT);
        final int fallbackColor = Utils.getColorAccentDefaultColor(getContext());

        if (textColorType == 2) {
            applyTextColor(text, Settings.System.getIntForUser(mContext.getContentResolver(),
                    Settings.System.AMBIENT_TEXT_COLOR, 0xFF3980FF, UserHandle.USER_CURRENT),
                    enableAnimation);
            return;
        }

        applyTextColor(text, fallbackColor, enableAnimation);

        if (textColorType == 1) {
            mBackgroundExecutor.execute(() -> {
                final int wallColor = resolveWallpaperColor(fallbackColor);
                mMainHandler.post(() -> {
                    if (getVisibility() == View.VISIBLE) {
                        applyTextColor(text, wallColor, enableAnimation);
                    }
                });
            });
        }
    }

    private int resolveWallpaperColor(int fallbackColor) {
        try {
            final android.app.WallpaperManager wallpaperManager =
                    android.app.WallpaperManager.getInstance(mContext);
            if (wallpaperManager.getWallpaperInfo() != null) {
                return fallbackColor;
            }
            final Drawable wallpaperDrawable = wallpaperManager.getDrawable();
            if (!(wallpaperDrawable instanceof android.graphics.drawable.BitmapDrawable)) {
                return fallbackColor;
            }
            final android.graphics.Bitmap bitmap =
                    ((android.graphics.drawable.BitmapDrawable) wallpaperDrawable).getBitmap();
            if (bitmap == null) {
                return fallbackColor;
            }
            final androidx.palette.graphics.Palette palette =
                    androidx.palette.graphics.Palette.from(bitmap).generate();
            final int wallColor = palette.getDominantColor(fallbackColor);
            return wallColor != fallbackColor ? wallColor : fallbackColor;
        } catch (Exception e) {
            return fallbackColor;
        }
    }

    private void applyTextColor(TextView text, int color, boolean enableAnimation) {
        text.setTextColor(color);
        if (!enableAnimation) {
            text.setAlpha(1f);
            return;
        }

        mTextAnimator = ValueAnimator.ofFloat(0.0f, 2.0f);
        mTextAnimator.setDuration(5000);
        mTextAnimator.setRepeatCount(ValueAnimator.INFINITE);
        mTextAnimator.setRepeatMode(ValueAnimator.REVERSE);
        mTextAnimator.addUpdateListener(animation -> {
            final float progress = (Float) animation.getAnimatedValue();
            float alpha = 1.0f;
            if (progress <= 0.3f) {
                alpha = progress / 0.3f;
            } else if (progress >= 1.0f) {
                alpha = 2.0f - progress;
            }
            text.setAlpha(alpha);
        });
        mTextAnimator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        hide();
        mBackgroundExecutor.shutdownNow();
        super.onDetachedFromWindow();
    }
}
