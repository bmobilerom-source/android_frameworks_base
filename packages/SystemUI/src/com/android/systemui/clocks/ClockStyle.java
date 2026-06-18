/*
 * Copyright (C) 2023-2024 the risingOS Android Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.systemui.clocks;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Handler;
import android.os.UserHandle;
import android.provider.Settings;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextClock;
import android.widget.TextView;

import com.android.settingslib.Utils;
import com.android.systemui.res.R;
import com.android.systemui.Dependency;
import com.android.systemui.plugins.statusbar.StatusBarStateController;

public class ClockStyle extends RelativeLayout {

    private static final int[] CLOCK_LAYOUTS = {
            0,
            R.layout.keyguard_clock_oos,
            R.layout.keyguard_clock_center,
            R.layout.keyguard_clock_simple,
            R.layout.keyguard_clock_ide,
            R.layout.keyguard_clock_miui,
            R.layout.keyguard_clock_moto,
            R.layout.keyguard_clock_presentation,
            R.layout.keyguard_clock_fern,
            R.layout.keyguard_clock_bloom,
            R.layout.keyguard_clock_clover,
            R.layout.keyguard_clock_weather,
            R.layout.keyguard_clock_chip,
            R.layout.keyguard_clock_analog,
            R.layout.keyguard_clock_azalea
    };

    public static final String CLOCK_STYLE_KEY = "clock_style";
    public static final String CLOCK_TAGLINE_KEY = "lockscreen_clock_tagline";

    private static final String TAG_ACCENT = "accent";
    private static final String TAG_SECONDARY = "secondary";
    private static final String TAG_LIGHT = "light";
    private static final int CLOCK_SHADOW_COLOR = 0x99000000;
    private static final float LOCKSCREEN_CLOCK_SCALE = 1.15f;

    private final Context mContext;
    private final KeyguardManager mKeyguardManager;

    private View currentClockView;
    private RelativeLayout mClockFrame;
    private int mClockStyle;

    private final ContentObserver mClockStyleObserver = new ContentObserver(new Handler()) {
        @Override
        public void onChange(boolean selfChange, Uri uri) {
            updateClockStyle();
        }
    };

    private final ContentObserver mClockTaglineObserver = new ContentObserver(new Handler()) {
        @Override
        public void onChange(boolean selfChange, Uri uri) {
            applyTagline();
        }
    };

    private static final long UPDATE_INTERVAL_MILLIS = 15 * 1000;
    private long lastUpdateTimeMillis = 0;

    private final StatusBarStateController mStatusBarStateController;

    private boolean mDozing;

    // Burn-in protection
    private static final int BURN_IN_PROTECTION_INTERVAL = 10000;
    private static final int BURN_IN_PROTECTION_MAX_SHIFT = 4;
    private final Handler mBurnInProtectionHandler = new Handler();
    private int mCurrentShiftX = 0;
    private int mCurrentShiftY = 0;

    private final BroadcastReceiver mScreenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (mKeyguardManager != null && mKeyguardManager.isKeyguardLocked()) {
                onTimeChanged();
            }
        }
    };

    private final Runnable mBurnInProtectionRunnable = new Runnable() {
        @Override
        public void run() {
            if (mDozing) {
                mCurrentShiftX = (int) (Math.random() * BURN_IN_PROTECTION_MAX_SHIFT * 2)
                        - BURN_IN_PROTECTION_MAX_SHIFT;
                mCurrentShiftY = (int) (Math.random() * BURN_IN_PROTECTION_MAX_SHIFT * 2)
                        - BURN_IN_PROTECTION_MAX_SHIFT;
                if (currentClockView != null) {
                    currentClockView.setTranslationX(mCurrentShiftX);
                    currentClockView.setTranslationY(mCurrentShiftY);
                }
                invalidate();
                mBurnInProtectionHandler.postDelayed(this, BURN_IN_PROTECTION_INTERVAL);
            }
        }
    };

    private final StatusBarStateController.StateListener mStatusBarStateListener =
            new StatusBarStateController.StateListener() {
        @Override
        public void onStateChanged(int newState) {}

        @Override
        public void onDozingChanged(boolean dozing) {
            if (mDozing == dozing) {
                return;
            }
            mDozing = dozing;
            if (mDozing) {
                startBurnInProtection();
            } else {
                stopBurnInProtection();
            }
        }
    };

    public ClockStyle(Context context, AttributeSet attrs) {
        super(context, attrs);
        mContext = context;
        mKeyguardManager = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);

        mStatusBarStateController = Dependency.get(StatusBarStateController.class);
        mStatusBarStateController.addCallback(mStatusBarStateListener);
        mStatusBarStateListener.onDozingChanged(mStatusBarStateController.isDozing());

        mContext.getContentResolver().registerContentObserver(
            Settings.Secure.getUriFor(CLOCK_STYLE_KEY),
            false,
            mClockStyleObserver
        );
        mContext.getContentResolver().registerContentObserver(
            Settings.Secure.getUriFor(CLOCK_TAGLINE_KEY),
            false,
            mClockTaglineObserver
        );

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction("com.android.systemui.doze.pulse");
        mContext.registerReceiver(mScreenReceiver, filter, Context.RECEIVER_EXPORTED);
    }

    @Override
    protected void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyWallpaperColors();
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        mClockFrame = findViewById(R.id.clock_frame);
        updateClockStyle();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        mStatusBarStateController.removeCallback(mStatusBarStateListener);
        mContext.getContentResolver().unregisterContentObserver(mClockStyleObserver);
        mContext.getContentResolver().unregisterContentObserver(mClockTaglineObserver);
        mBurnInProtectionHandler.removeCallbacks(mBurnInProtectionRunnable);
        mContext.unregisterReceiver(mScreenReceiver);
    }

    private void startBurnInProtection() {
        if (mClockStyle == 0) return;
        mBurnInProtectionHandler.post(mBurnInProtectionRunnable);
    }

    private void stopBurnInProtection() {
        if (mClockStyle == 0) return;
        mBurnInProtectionHandler.removeCallbacks(mBurnInProtectionRunnable);
        if (currentClockView != null) {
            currentClockView.setTranslationX(0);
            currentClockView.setTranslationY(0);
        }
    }

    private void updateTextClockViews(View view) {
        if (view instanceof ViewGroup) {
            ViewGroup viewGroup = (ViewGroup) view;
            for (int i = 0; i < viewGroup.getChildCount(); i++) {
                View childView = viewGroup.getChildAt(i);
                updateTextClockViews(childView);
                if (childView instanceof TextClock) {
                    ((TextClock) childView).refreshTime();
                }
            }
        }
    }

    public void onTimeChanged() {
        long currentTimeMillis = System.currentTimeMillis();
        if (currentTimeMillis - lastUpdateTimeMillis >= UPDATE_INTERVAL_MILLIS) {
            if (currentClockView != null) {
                updateTextClockViews(currentClockView);
                lastUpdateTimeMillis = currentTimeMillis;
            }
        }
    }

    private void updateClockStyle() {
        mClockStyle = Settings.Secure.getInt(mContext.getContentResolver(), CLOCK_STYLE_KEY, 1);

        if (mClockStyle < 0 || mClockStyle >= CLOCK_LAYOUTS.length) {
            mClockStyle = 1;
            Settings.Secure.putInt(mContext.getContentResolver(), CLOCK_STYLE_KEY, 1);
        }

        updateClockView();
    }

    private void updateClockView() {
        if (mClockFrame == null) {
            return;
        }
        if (currentClockView != null) {
            mClockFrame.removeView(currentClockView);
            currentClockView = null;
        }
        if (mClockStyle > 0 && mClockStyle < CLOCK_LAYOUTS.length) {
            currentClockView = LayoutInflater.from(mContext).inflate(
                    CLOCK_LAYOUTS[mClockStyle], mClockFrame, false);
            RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                    mClockStyle == 1 ? ViewGroup.LayoutParams.MATCH_PARENT
                            : ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            if (mClockStyle != 1) {
                lp.addRule(RelativeLayout.CENTER_HORIZONTAL);
            }
            mClockFrame.addView(currentClockView, lp);
            applyLockscreenClockScale(currentClockView);

            applyTagline();
            applyWallpaperColors();
        }
        onTimeChanged();

        if (mClockStyle > 0) {
            setVisibility(View.VISIBLE);
            if (currentClockView != null) {
                currentClockView.setVisibility(View.VISIBLE);
            }
        } else {
            setVisibility(View.GONE);
        }
    }

    private void applyLockscreenClockScale(View clockView) {
        clockView.post(() -> {
            clockView.setPivotX(clockView.getWidth() / 2f);
            clockView.setPivotY(clockView.getHeight() / 2f);
            clockView.setScaleX(LOCKSCREEN_CLOCK_SCALE);
            clockView.setScaleY(LOCKSCREEN_CLOCK_SCALE);
        });
    }

    private void applyTagline() {
        if (currentClockView == null) {
            return;
        }
        TextView summary = currentClockView.findViewById(R.id.summary);
        if (summary == null) {
            return;
        }
        if (!usesTagline(mClockStyle)) {
            summary.setVisibility(View.GONE);
            return;
        }
        String tagline = Settings.Secure.getString(
                mContext.getContentResolver(), CLOCK_TAGLINE_KEY);
        if (TextUtils.isEmpty(tagline)) {
            summary.setVisibility(View.GONE);
            return;
        }
        summary.setText(tagline);
        summary.setVisibility(View.VISIBLE);
    }

    /** Lockscreen styles that still expose the configurable tagline row. */
    public static boolean usesTagline(int style) {
        return style == 4   // Orchid
                || style == 7   // Lily
                || style == 8   // Fern
                || style == 14; // Azalea
    }

    /** Tint clock text from wallpaper / monet theme (same attrs as keyguard smartspace). */
    private void applyWallpaperColors() {
        if (currentClockView == null || usesFixedClockColors(mClockStyle)) {
            // Magnolia, Bloom, and Hazel keep layout-defined colors.
            return;
        }
        final int primary = Utils.getColorAttrDefaultColor(mContext, R.attr.wallpaperTextColor);
        final int secondary =
                Utils.getColorAttrDefaultColor(mContext, R.attr.wallpaperTextColorSecondary);
        final int accent =
                Utils.getColorAttrDefaultColor(mContext, R.attr.wallpaperTextColorAccent);
        applyClockTextStyle(currentClockView, primary, secondary, accent);
    }

    private static boolean usesFixedClockColors(int style) {
        return style == 1 || style == 9 || style == 12;
    }

    private void applyClockTextStyle(View view, int primary, int secondary, int accent) {
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            Object tag = tv.getTag();
            if (TAG_ACCENT.equals(tag)) {
                tv.setTextColor(accent);
            } else if (TAG_SECONDARY.equals(tag)) {
                tv.setTextColor(secondary);
            } else {
                tv.setTextColor(primary);
            }
            if (TAG_LIGHT.equals(tag)) {
                tv.setTypeface(tv.getTypeface(), Typeface.NORMAL);
            } else {
                tv.setTypeface(tv.getTypeface(), Typeface.BOLD);
            }
            // Slightly tighter tracking on large bold digits only.
            if (!TAG_LIGHT.equals(tag)
                    && tv.getTextSize() >= 48 * mContext.getResources().getDisplayMetrics().scaledDensity) {
                tv.setLetterSpacing(-0.01f);
            }
            if (!TAG_LIGHT.equals(tag)) {
                tv.setShadowLayer(2.5f, 0f, 1f, CLOCK_SHADOW_COLOR);
            }
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyClockTextStyle(group.getChildAt(i), primary, secondary, accent);
            }
        }
    }
}
