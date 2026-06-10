/*
 * Copyright (C) 2017 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file
 * except in compliance with the License. You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the specific language governing
 * permissions and limitations under the License.
 */

package com.android.systemui.qs;

import static android.app.StatusBarManager.DISABLE2_QUICK_SETTINGS;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import android.content.Context;
import android.content.ContentResolver;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.database.ContentObserver;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.TransitionDrawable;
import android.os.Handler;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.net.Uri;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Log;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.Space;

import com.android.systemui.android.header.StatusBarHeaderMachine;
import com.android.systemui.res.R;
import com.android.systemui.shade.LargeScreenHeaderHelper;
import com.android.systemui.util.LargeScreenUtils;
import com.android.systemui.qs.TouchAnimator;
import com.android.systemui.qs.TouchAnimator.Builder;

import com.bosphere.fadingedgelayout.FadingEdgeLayout;
import com.android.internal.graphics.ColorUtils;
import com.android.internal.policy.SystemBarUtils;
import com.android.settingslib.Utils;
import com.android.systemui.battery.BatteryMeterView;
import com.android.systemui.Dependency;
import com.android.systemui.plugins.ActivityStarter;
import com.android.systemui.statusbar.phone.StatusBarContentInsetsProvider;
import com.android.systemui.statusbar.policy.Clock;
import com.android.systemui.statusbar.policy.VariableDateView;
import com.android.systemui.tuner.TunerService;

import java.lang.Math;

/**
 * View that contains the top-most bits of the QS panel (primarily the status bar with date, time,
 * battery, carrier info and privacy icons) and also contains the {@link QuickQSPanel}.
 */
public class QuickStatusBarHeader extends FrameLayout
            implements StatusBarHeaderMachine.IStatusBarHeaderMachineObserver {

    // No QS_HEADER_IMAGE in AOSP; feature uses StatusBarHeaderMachine providers

    private boolean mExpanded;
    private boolean mQsDisabled;

    protected QuickQSPanel mHeaderQsPanel;

    private boolean mSceneContainerEnabled;
    
    public TouchAnimator mQQSContainerAnimator;
    
    private ViewGroup mQSControlLayout;

    // QS Header
    private ImageView mQsHeaderImageView;
    private FadingEdgeLayout mQsHeaderLayout;
    private boolean mHeaderImageEnabled;
    private StatusBarHeaderMachine mStatusBarHeaderMachine;
    private Drawable mCurrentBackground;
    private int mHeaderImageHeight;
    private final Handler mHandler = new Handler();

    private class OmniSettingsObserver extends ContentObserver {
        OmniSettingsObserver(Handler handler) {
            super(handler);
        }

        void observe() {
            ContentResolver resolver = getContext().getContentResolver();
            resolver.registerContentObserver(Settings.System
                    .getUriFor(Settings.System.STATUS_BAR_CUSTOM_HEADER), false,
                    this, UserHandle.USER_ALL);
            resolver.registerContentObserver(Settings.System.getUriFor(
                    Settings.System.STATUS_BAR_CUSTOM_HEADER_HEIGHT), false,
                    this, UserHandle.USER_ALL);
            }

        @Override
        public void onChange(boolean selfChange) {
            updateSettings();
        }
    }
    private OmniSettingsObserver mOmniSettingsObserver = new OmniSettingsObserver(mHandler);

    public QuickStatusBarHeader(Context context, AttributeSet attrs) {
        super(context, attrs);
        mStatusBarHeaderMachine = new StatusBarHeaderMachine(context);
        mOmniSettingsObserver.observe();
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        mHeaderQsPanel = findViewById(R.id.quick_qs_panel);

        mQsHeaderLayout = findViewById(R.id.layout_header);
        mQsHeaderImageView = findViewById(R.id.qs_header_image_view);
        mQSControlLayout = findViewById(R.id.qs_controls);
        mQsHeaderImageView.setClipToOutline(true);

        updateSettings();
    }

    void setSceneContainerEnabled(boolean enabled) {
        mSceneContainerEnabled = enabled;
        if (mSceneContainerEnabled) {
            updateResources();
        }
        // updateAnimators() not present in this tree
    }

    @Override
    protected void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        updateSettings();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mStatusBarHeaderMachine.addObserver(this);
        mStatusBarHeaderMachine.updateEnablement();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        mStatusBarHeaderMachine.removeObserver(this);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        // Only react to touches inside QuickQSPanel
        if (event.getY() > mHeaderQsPanel.getTop()) {
            return super.onTouchEvent(event);
        } else {
            return false;
        }
    }

    public void updateResources() {
        Resources resources = mContext.getResources();
        boolean largeScreenHeaderActive =
                LargeScreenUtils.shouldUseLargeScreenShadeHeader(resources);
        int orientation = getResources().getConfiguration().orientation;

        ViewGroup.LayoutParams lp = getLayoutParams();
        if (mQsDisabled) {
            lp.height = 0;
        } else {
            lp.height = WRAP_CONTENT;
        }
        setLayoutParams(lp);
        
        boolean mQsWidgetsEnabled = TileUtils.canShowQsWidgets(mContext);
 
        MarginLayoutParams qqsLP = (MarginLayoutParams) mHeaderQsPanel.getLayoutParams();
        if (mSceneContainerEnabled) {
            qqsLP.topMargin = 0;
        } else if (largeScreenHeaderActive) {
            qqsLP.topMargin = mContext.getResources()
                    .getDimensionPixelSize(R.dimen.qqs_layout_margin_top);
        } else {
            qqsLP.topMargin = LargeScreenHeaderHelper.getLargeScreenHeaderHeight(mContext);
        }

        int qqsTopMargin = mContext.getResources()
                    .getDimensionPixelSize(largeScreenHeaderActive 
                    ? R.dimen.qqs_layout_margin_top 
                    : R.dimen.large_screen_shade_header_min_height);
        qqsLP.topMargin = mQsWidgetsEnabled ? 0 : qqsTopMargin;
        mHeaderQsPanel.setLayoutParams(qqsLP);

        if (mQsWidgetsEnabled && !mQsDisabled) {
            mQSControlLayout.setVisibility(View.VISIBLE);
            MarginLayoutParams qsControlsLp = (MarginLayoutParams) mQSControlLayout.getLayoutParams();
            int qqsMarginTop = resources.getDimensionPixelSize(largeScreenHeaderActive ?
                                R.dimen.qqs_layout_margin_top : R.dimen.large_screen_shade_header_min_height);
            int headerHeight = TileUtils.isCustomQsHeaderClockEnabled(mContext)
                    ? TileUtils.getCustomQsShadeHeaderHeight(mContext)
                    : resources.getDimensionPixelSize(R.dimen.qs_header_height);
            if (TileUtils.isCustomQsHeaderClockEnabled(mContext)) {
                // Sit widgets below the split_shade_status_bar clock band (notch-safe height).
                qsControlsLp.topMargin = headerHeight;
            } else {
                qsControlsLp.topMargin = qqsMarginTop;
            }
            mQSControlLayout.setLayoutParams(qsControlsLp);

            float qqsExpandY;
            if (TileUtils.isCustomQsHeaderClockEnabled(mContext)) {
                qqsExpandY = resources.getDimensionPixelSize(R.dimen.qs_controls_top_margin);
            } else {
                qqsExpandY = headerHeight
                        + resources.getDimensionPixelSize(R.dimen.qs_controls_top_margin)
                        - qqsMarginTop;
            }
            TouchAnimator.Builder builderP = new TouchAnimator.Builder()
                .addFloat(mQSControlLayout, "translationY", 0, qqsExpandY);
            mQQSContainerAnimator = builderP.build();
        } else {
            mQSControlLayout.setVisibility(View.GONE);
        }

        Configuration config = mContext.getResources().getConfiguration();
        if (config.orientation != Configuration.ORIENTATION_LANDSCAPE) {
            final boolean hasDrawable = mQsHeaderImageView != null && mQsHeaderImageView.getDrawable() != null;
            // Always show header layout if enabled or has drawable, or if we have a default header
            boolean shouldShow = mHeaderImageEnabled || hasDrawable || (mCurrentBackground != null);
            mQsHeaderLayout.setVisibility(shouldShow ? View.VISIBLE : View.GONE);
        } else {
            mQsHeaderLayout.setVisibility(View.GONE);
        }
    }

    public void setExpanded(boolean expanded, QuickQSPanelController quickQSPanelController) {
        if (mExpanded == expanded) return;
        boolean wasExpanded = mExpanded;
        mExpanded = expanded;
        quickQSPanelController.setExpanded(expanded);
        Log.d("QSHeader", "QS expansion state changed: " + wasExpanded + " -> " + expanded);
        // #region agent log
        try {
            java.io.FileWriter fw = new java.io.FileWriter("/media/linuxmain/lineageos/android/lineageos/.cursor/debug.log", true);
            fw.write("{\"id\":\"log_" + System.currentTimeMillis() + "\",\"timestamp\":" + System.currentTimeMillis() + ",\"location\":\"QuickStatusBarHeader.java:237\",\"message\":\"QS expansion state changed\",\"data\":{\"from\":" + wasExpanded + ",\"to\":" + expanded + ",\"qsHeaderImageViewSize\":\"" + (mQsHeaderImageView != null ? mQsHeaderImageView.getWidth() + "x" + mQsHeaderImageView.getHeight() : "null") + "\"},\"sessionId\":\"debug-session\",\"runId\":\"qs-centering-test\",\"hypothesisId\":\"L\"}\n");
            fw.close();
        } catch (Exception e) { Log.d("QSHeader", "Log write failed", e); }
        // #endregion
    }

    public void setExpansion(boolean forceExpanded, float expansionFraction, float panelTranslationY) {
        if (!TileUtils.canShowQsWidgets(mContext)) return;
        if (mQQSContainerAnimator != null) {
            mQQSContainerAnimator.setPosition(forceExpanded ? 1f : expansionFraction);
        }
        // Apply alpha only to header image/layout, not entire header to keep tiles visible
        // Use minimum alpha of 0.7f to ensure tiles remain visible when header extends
        float headerAlpha = forceExpanded ? expansionFraction : 1f;
        float minAlpha = 0.7f; // Minimum alpha to ensure tiles are always visible
        headerAlpha = Math.max(headerAlpha, minAlpha);
        
        // Apply alpha only to header image, not the entire header view (which contains tiles)
        if (mQsHeaderLayout != null) {
            mQsHeaderLayout.setAlpha(headerAlpha);
        }
        if (mQsHeaderImageView != null) {
            mQsHeaderImageView.setAlpha(headerAlpha);
        }
        // Keep header container (with tiles) at full opacity
        super.setAlpha(1f);
        
        // When fully expanded, make header layout fill the entire QS panel height
        if (mQsHeaderLayout != null && mHeaderImageEnabled) {
            ViewGroup.LayoutParams layoutParams = mQsHeaderLayout.getLayoutParams();
            if (layoutParams != null) {
                if (forceExpanded || expansionFraction >= 0.95f) {
                    // Fully expanded - fill entire panel
                    layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT;
                } else {
                    // Collapsed or partially expanded - use wrap_content for small header strip
                    layoutParams.height = mHeaderImageHeight > 0 ? mHeaderImageHeight : ViewGroup.LayoutParams.WRAP_CONTENT;
                }
                mQsHeaderLayout.setLayoutParams(layoutParams);
            }
        }
	}

    public void disable(int state1, int state2, boolean animate) {
        final boolean disabled = (state2 & DISABLE2_QUICK_SETTINGS) != 0;
        if (disabled == mQsDisabled) return;
        mQsDisabled = disabled;
        mHeaderQsPanel.setDisabledByPolicy(disabled);
        updateResources();
    }

    private void updateSettings() {
        // Default to enabled (1) if not set, so headers are visible by default
        mHeaderImageEnabled = Settings.System.getIntForUser(getContext().getContentResolver(),
                Settings.System.STATUS_BAR_CUSTOM_HEADER, 1,
                UserHandle.USER_CURRENT) == 1;
        updateHeaderImage();
        updateResources();
    }

    private void setContentMargins(View view, int marginStart, int marginEnd) {
        MarginLayoutParams lp = (MarginLayoutParams) view.getLayoutParams();
        lp.setMarginStart(marginStart);
        lp.setMarginEnd(marginEnd);
        view.setLayoutParams(lp);
    }

    /**
     * @return height with the squishiness fraction applied.
     */
    public int getSquishedHeight() {
        return mHeaderQsPanel.getSquishedHeight();
    }

    @Override
    public void updateHeader(final Drawable headerImage, final boolean force) {
        Log.d("QSHeader", "updateHeader called - drawable: " + headerImage + ", force: " + force);
        if (headerImage != null) {
            Log.d("QSHeader", "Header drawable type: " + headerImage.getClass().getSimpleName());
            Log.d("QSHeader", "Header drawable bounds: " + headerImage.getBounds());
            if (headerImage instanceof android.graphics.drawable.ColorDrawable) {
                int color = ((android.graphics.drawable.ColorDrawable) headerImage).getColor();
                Log.d("QSHeader", "ColorDrawable color: #" + Integer.toHexString(color));
            }
            // #region agent log
            try {
                java.io.FileWriter fw = new java.io.FileWriter("/media/linuxmain/lineageos/android/lineageos/.cursor/debug.log", true);
                fw.write("{\"id\":\"log_" + System.currentTimeMillis() + "\",\"timestamp\":" + System.currentTimeMillis() + ",\"location\":\"QuickStatusBarHeader.java:312\",\"message\":\"updateHeader called\",\"data\":{\"drawableType\":\"" + headerImage.getClass().getSimpleName() + "\",\"bounds\":\"" + headerImage.getBounds() + "\",\"force\":" + force + ",\"mExpanded\":" + mExpanded + "},\"sessionId\":\"debug-session\",\"runId\":\"qs-centering-test\",\"hypothesisId\":\"J\"}\n");
                fw.close();
            } catch (Exception e) { Log.d("QSHeader", "Log write failed", e); }
            // #endregion
        } else {
            Log.w("QSHeader", "updateHeader called with null drawable!");
            // #region agent log
            try {
                java.io.FileWriter fw = new java.io.FileWriter("/media/linuxmain/lineageos/android/lineageos/.cursor/debug.log", true);
                fw.write("{\"id\":\"log_" + System.currentTimeMillis() + "\",\"timestamp\":" + System.currentTimeMillis() + ",\"location\":\"QuickStatusBarHeader.java:312\",\"message\":\"updateHeader called with null drawable\",\"data\":{\"force\":" + force + ",\"mExpanded\":" + mExpanded + "},\"sessionId\":\"debug-session\",\"runId\":\"qs-centering-test\",\"hypothesisId\":\"J\"}\n");
                fw.close();
            } catch (Exception e) { Log.d("QSHeader", "Log write failed", e); }
            // #endregion
        }
        post(new Runnable() {
            public void run() {
                doUpdateStatusBarCustomHeader(headerImage, force);
            }
        });
    }

    @Override
    public void disableHeader() {
        post(new Runnable() {
            public void run() {
                // When custom header is disabled, show a default/fallback header instead of hiding
                mCurrentBackground = null;

                // Try to load any available header image as default
                // Include references to all 101 headers (0-100) to ensure they're compiled into the APK
                int[] possibleDefaults = {
                    R.drawable.qs_header_image_0,
                    R.drawable.qs_header_image_1,
                    R.drawable.qs_header_image_2,
                    R.drawable.qs_header_image_3,
                    R.drawable.qs_header_image_4,
                    R.drawable.qs_header_image_5,
                    R.drawable.qs_header_image_6,
                    R.drawable.qs_header_image_7,
                    R.drawable.qs_header_image_8,
                    R.drawable.qs_header_image_9,
                    R.drawable.qs_header_image_10,
                    R.drawable.qs_header_image_11,
                    R.drawable.qs_header_image_12,
                    R.drawable.qs_header_image_13,
                    R.drawable.qs_header_image_14,
                    R.drawable.qs_header_image_15,
                    R.drawable.qs_header_image_16,
                    R.drawable.qs_header_image_17,
                    R.drawable.qs_header_image_18,
                    R.drawable.qs_header_image_19,
                    R.drawable.qs_header_image_20,
                    R.drawable.qs_header_image_21,
                    R.drawable.qs_header_image_22,
                    R.drawable.qs_header_image_23,
                    R.drawable.qs_header_image_24,
                    R.drawable.qs_header_image_25,
                    R.drawable.qs_header_image_26,
                    R.drawable.qs_header_image_27,
                    R.drawable.qs_header_image_28,
                    R.drawable.qs_header_image_29,
                    R.drawable.qs_header_image_30,
                    R.drawable.qs_header_image_31,
                    R.drawable.qs_header_image_32,
                    R.drawable.qs_header_image_33,
                    R.drawable.qs_header_image_34,
                    R.drawable.qs_header_image_35,
                    R.drawable.qs_header_image_36,
                    R.drawable.qs_header_image_37,
                    R.drawable.qs_header_image_38,
                    R.drawable.qs_header_image_39,
                    R.drawable.qs_header_image_40,
                    R.drawable.qs_header_image_41,
                    R.drawable.qs_header_image_42,
                    R.drawable.qs_header_image_43,
                    R.drawable.qs_header_image_44,
                    R.drawable.qs_header_image_45,
                    R.drawable.qs_header_image_46,
                    R.drawable.qs_header_image_47,
                    R.drawable.qs_header_image_48,
                    R.drawable.qs_header_image_49,
                    R.drawable.qs_header_image_50,
                    R.drawable.qs_header_image_51,
                    R.drawable.qs_header_image_52,
                    R.drawable.qs_header_image_53,
                    R.drawable.qs_header_image_54,
                    R.drawable.qs_header_image_55,
                    R.drawable.qs_header_image_56,
                    R.drawable.qs_header_image_57,
                    R.drawable.qs_header_image_58,
                    R.drawable.qs_header_image_59,
                    R.drawable.qs_header_image_60,
                    R.drawable.qs_header_image_61,
                    R.drawable.qs_header_image_62,
                    R.drawable.qs_header_image_63,
                    R.drawable.qs_header_image_64,
                    R.drawable.qs_header_image_65,
                    R.drawable.qs_header_image_66,
                    R.drawable.qs_header_image_67,
                    R.drawable.qs_header_image_68,
                    R.drawable.qs_header_image_69,
                    R.drawable.qs_header_image_70,
                    R.drawable.qs_header_image_71,
                    R.drawable.qs_header_image_72,
                    R.drawable.qs_header_image_73,
                    R.drawable.qs_header_image_74,
                    R.drawable.qs_header_image_75,
                    R.drawable.qs_header_image_76,
                    R.drawable.qs_header_image_77,
                    R.drawable.qs_header_image_78,
                    R.drawable.qs_header_image_79,
                    R.drawable.qs_header_image_75,
                    R.drawable.qs_header_image_76,
                    R.drawable.qs_header_image_77,
                    R.drawable.qs_header_image_78,
                    R.drawable.qs_header_image_79
                };

                for (int resId : possibleDefaults) {
                    try {
                        mCurrentBackground = getContext().getDrawable(resId);
                        if (mCurrentBackground != null) {
                            Log.d("QSHeader", "Loaded default header drawable from resId: " + resId + " - " + mCurrentBackground);
                            break;
                        }
                    } catch (Exception e) {
                        Log.d("QSHeader", "Failed to load drawable resId: " + resId + " - " + e.getMessage());
                    }
                }

                if (mCurrentBackground == null) {
                    Log.w("QSHeader", "No default header drawables available");
                }
                if (mCurrentBackground != null) {
                    Log.d("QSHeader", "Setting fallback drawable: " + mCurrentBackground +
                          " to view: " + mQsHeaderImageView);
                    mQsHeaderImageView.setImageDrawable(mCurrentBackground);
                    mQsHeaderImageView.setVisibility(View.VISIBLE);

                    // Debug drawable properties
                    Log.d("QSHeader", "Fallback drawable type: " + mCurrentBackground.getClass().getSimpleName());
                    Log.d("QSHeader", "Fallback drawable bounds: " + mCurrentBackground.getBounds());
                    if (mCurrentBackground instanceof android.graphics.drawable.ColorDrawable) {
                        int color = ((android.graphics.drawable.ColorDrawable) mCurrentBackground).getColor();
                        Log.d("QSHeader", "Fallback ColorDrawable color: #" + Integer.toHexString(color));
                    }
                } else {
                    mQsHeaderImageView.setVisibility(View.GONE);
                }
                // Keep header visible when we have a fallback drawable
                mHeaderImageEnabled = (mCurrentBackground != null);
                updateResources();
            }
        });
    }

    @Override
    public void refreshHeader() {
        post(new Runnable() {
            public void run() {
                doUpdateStatusBarCustomHeader(mCurrentBackground, true);
            }
        });
    }

    private void doUpdateStatusBarCustomHeader(final Drawable next, final boolean force) {
        if (next != null) {
            mCurrentBackground = next;
            // Show header image in the small header strip
            // Also apply to full QS background via ShadeHeaderController for full coverage
            mQsHeaderImageView.setImageDrawable(next);
            mQsHeaderImageView.setVisibility(View.VISIBLE);
            mHeaderImageEnabled = true;
            updateResources();
        } else {
            mCurrentBackground = null;
            // When no header is set, try to show a default header
            try {
                Drawable defaultHeader = getContext().getDrawable(R.drawable.qs_header_image_1);
                if (defaultHeader != null) {
                    mQsHeaderImageView.setImageDrawable(defaultHeader);
                    mQsHeaderImageView.setVisibility(View.VISIBLE);
                    mHeaderImageEnabled = true;
                } else {
                    mQsHeaderImageView.setVisibility(View.GONE);
                    mHeaderImageEnabled = false;
                }
            } catch (Exception e) {
                mQsHeaderImageView.setVisibility(View.GONE);
                mHeaderImageEnabled = false;
            }
            updateResources();
        }
    }

    private void setNotificationPanelHeaderBackground(final Drawable dw, final boolean force) {
        if (mQsHeaderImageView.getDrawable() != null && !force) {
            Drawable[] arrayDrawable = new Drawable[2];
            arrayDrawable[0] = mQsHeaderImageView.getDrawable();
            arrayDrawable[1] = dw;

            TransitionDrawable transitionDrawable = new TransitionDrawable(arrayDrawable);
            transitionDrawable.setCrossFadeEnabled(true);
            mQsHeaderImageView.setImageDrawable(transitionDrawable);
            transitionDrawable.startTransition(1000);
        } else {
            mQsHeaderImageView.setImageDrawable(dw);
        }
        applyHeaderBackgroundShadow();
    }

    private void applyHeaderBackgroundShadow() {
        final int headerShadow = Settings.System.getIntForUser(mContext.getContentResolver(),
                Settings.System.STATUS_BAR_CUSTOM_HEADER_SHADOW, 0,
                UserHandle.USER_CURRENT);
        if (mCurrentBackground != null && mQsHeaderImageView.getDrawable() != null) {
            mQsHeaderImageView.setImageAlpha(255 - headerShadow);
        }
    }

    private void updateHeaderImage() {
        // Default to enabled (1) if not set, so headers are visible by default
        mHeaderImageEnabled = Settings.System.getIntForUser(getContext().getContentResolver(),
                Settings.System.STATUS_BAR_CUSTOM_HEADER, 1,
                UserHandle.USER_CURRENT) == 1;
        int headerHeight = Settings.System.getIntForUser(getContext().getContentResolver(),
                Settings.System.STATUS_BAR_CUSTOM_HEADER_HEIGHT, 142,
                UserHandle.USER_CURRENT);

        // Ensure header height stays within a sane range to avoid layout issues
        if (headerHeight < 80) headerHeight = 80;
        if (headerHeight > 260) headerHeight = 260;

        // Fade size as a fraction of header height (default ~55.5%)
        int bottomFadeSize = (int) Math.round(headerHeight * 0.60f);

        // Set the image header size
        mHeaderImageHeight = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 
            headerHeight, getContext().getResources().getDisplayMetrics());
        ViewGroup.MarginLayoutParams qsHeaderParams = 
            (ViewGroup.MarginLayoutParams) mQsHeaderLayout.getLayoutParams();
        qsHeaderParams.height = mHeaderImageHeight;
        mQsHeaderLayout.setLayoutParams(qsHeaderParams);

        // Set the image fade size (it has to be a 55,5% related to the main size)
        mQsHeaderLayout.setFadeSizes(0,0,(int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 
            bottomFadeSize, getContext().getResources().getDisplayMetrics()), 0);
    }
}
