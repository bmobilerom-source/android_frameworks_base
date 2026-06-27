/*
* Copyright (C) 2022-2024 crDroid Android Project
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
*
*/
package com.android.systemui.qs;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.UserHandle;
import android.provider.Settings;
import android.app.KeyguardManager;

import com.android.internal.policy.SystemBarUtils;
import com.android.systemui.qs.panels.ui.compose.IosQsStyleKt;
import com.android.systemui.res.R;
import com.android.systemui.flags.Flags;
import com.android.systemui.flags.RefactorFlag;
import com.android.systemui.shade.LargeScreenHeaderHelper;
import com.android.systemui.util.LargeScreenUtils;

public class TileUtils {

    private static boolean useSmallLandscapeLockscreenResources(Resources res) {
        return RefactorFlag.forView(Flags.LOCKSCREEN_ENABLE_LANDSCAPE).isEnabled()
                && res.getBoolean(R.bool.is_small_screen_landscape);
    }

    public static int getQSColumnsCount(Context context) {
        Resources res = context.getResources();
        int columns = useSmallLandscapeLockscreenResources(res)
                ? res.getInteger(R.integer.small_land_lockscreen_quick_settings_num_columns)
                : res.getInteger(R.integer.quick_settings_num_columns);
        return getQSColumnsCount(context, columns);
    }

    private static int getQSColumnsCount(Context context, int resourceCount) {
        final int QS_COLUMNS_MIN = 2;
        final Resources res = context.getResources();
        int value = QS_COLUMNS_MIN;
        if (res.getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT) {
            // QS_LAYOUT_COLUMNS setting not available - use default
            value = resourceCount;
        } else {
            // QS_LAYOUT_COLUMNS_LANDSCAPE setting not available - use default
            value = resourceCount;
        }
        return Math.max(QS_COLUMNS_MIN, value);
    }

    public static int getQSRowsCount(Context context) {
        final int QS_ROWS_MIN = 1;
        int value = QS_ROWS_MIN;
        int valueQQS = QS_ROWS_MIN;
        if (context.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT) {
            // QS layout settings not available - use defaults
            value = 4;
            valueQQS = 2;
        } else {
            // QS landscape layout settings not available - use defaults
            value = 2;
            valueQQS = 1;
        }
        return Math.max(value, valueQQS);
    }

    public static int getQQSRowsCount(Context context) {
        final int QS_ROWS_MIN = 1;
        int value = QS_ROWS_MIN;
        if (context.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT) {
            // QQS_LAYOUT_ROWS setting not available - use default
            value = 2;
        } else {
            // QQS_LAYOUT_ROWS_LANDSCAPE setting not available - use default
            value = 1;
        }
        return Math.max(QS_ROWS_MIN, value);
    }

    public static boolean getQSTileLabelHide(Context context) {
        // QS_TILE_LABEL_HIDE setting not available - return false (show labels)
        return false;
    }

    public static float getQSTileLabelSize(Context context) {
        // QS_TILE_LABEL_SIZE setting not available - use default
        int labelSize = 14;
        if (getQsUiStyle(context) != 0) labelSize = labelSize - 2;
        return (float) labelSize;
    }

    public static boolean getQSTileVerticalLayout(Context context) {
        // QS_TILE_VERTICAL_LAYOUT setting not available - return false (horizontal layout)
        return false;
    }

   public static int getQsUiStyle(Context context) {
       return Settings.System.getIntForUser(context.getContentResolver(),
               "qs_ios_style", IosQsStyleKt.QS_IOS_STYLE_DEFAULT, UserHandle.USER_CURRENT);
   }

   /** True when the Material labeled QS grid (style 6) is active. */
   public static boolean usesMaterialLabeledQsStyle(Context context) {
        return getQsUiStyle(context) == IosQsStyleKt.QS_IOS_STYLE_MATERIAL_LABELED;
   }

   /** True when an explicit iOS-style QS mode hides the legacy risingOS header widgets row. */
   public static boolean hidesLegacyQsControls(Context context) {
       return getQsUiStyle(context) >= 0;
   }

   public static boolean isCompactQSMediaPlayerEnforced(Context context) {
        return Settings.System.getIntForUser(context.getContentResolver(),
            "qs_compact_media_player_mode",0, UserHandle.USER_CURRENT) != 0;
   }

   public static boolean canShowSplitShade(Context context) {
        return Settings.System.getIntForUser(context.getContentResolver(),
            "qs_split_shade_enabled",0, UserHandle.USER_CURRENT) != 0
            && context.getResources().getConfiguration().orientation
            == Configuration.ORIENTATION_LANDSCAPE;
   }

   public static boolean isQsWidgetsEnabled(Context context) {
        // Default to enabled (1) so widgets are available after first boot without user toggle
        boolean enabledSetting = Settings.System.getIntForUser(context.getContentResolver(),
                "qs_widgets_enabled", 1, UserHandle.USER_CURRENT) != 0;
        // Pre-enable widgets on lockscreen regardless of setting
        KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
        boolean onKeyguard = km != null && km.isKeyguardLocked();
        return enabledSetting || onKeyguard;
   }

   public static boolean canShowQsWidgets(Context context) {
        if (hidesLegacyQsControls(context)) {
            return false;
        }
        return isQsWidgetsEnabled(context)
            && context.getResources().getConfiguration().orientation 
            != Configuration.ORIENTATION_LANDSCAPE;
   }

   /** True when a non-stock QS header clock style is selected. */
   public static boolean isCustomQsHeaderClockEnabled(Context context) {
        return Settings.System.getIntForUser(context.getContentResolver(),
                "qs_header_clock_style", 2, UserHandle.USER_CURRENT) != 0;
   }

   private static final int CUSTOM_HEADER_HEIGHT_MIN_DP = 80;
   private static final int CUSTOM_HEADER_HEIGHT_MAX_DP = 700;
   private static final int CUSTOM_HEADER_HEIGHT_DEFAULT_DP = 156;
   private static final float CUSTOM_HEADER_HEIGHT_VISUAL_BOOST = 1.1f;

   /**
    * User-selected QS header background band height (dp, clamped). Affects only the decorative
    * background image — not QS scroll padding or tile layout.
    */
   public static int getCustomHeaderHeightSettingDp(Context context) {
        return Math.max(
                CUSTOM_HEADER_HEIGHT_MIN_DP,
                Math.min(
                        CUSTOM_HEADER_HEIGHT_MAX_DP,
                        Settings.System.getIntForUser(
                                context.getContentResolver(),
                                Settings.System.STATUS_BAR_CUSTOM_HEADER_HEIGHT,
                                CUSTOM_HEADER_HEIGHT_DEFAULT_DP,
                                UserHandle.USER_CURRENT)));
   }

   public static int getCustomHeaderHeightSettingPx(Context context) {
        return (int)
                android.util.TypedValue.applyDimension(
                        android.util.TypedValue.COMPLEX_UNIT_DIP,
                        getCustomHeaderHeightSettingDp(context) * CUSTOM_HEADER_HEIGHT_VISUAL_BOOST,
                        context.getResources().getDisplayMetrics());
   }

    /** True when the custom QS header image is enabled (defaults on, like legacy QS header). */
    public static boolean isCustomHeaderImageEnabled(Context context) {
        return Settings.System.getIntForUser(
                        context.getContentResolver(),
                        Settings.System.STATUS_BAR_CUSTOM_HEADER,
                        1,
                        UserHandle.USER_CURRENT)
                == 1;
    }

   /** Content row height for the active custom QS header clock (excludes status bar / notch). */
   public static int getCustomQsHeaderContentHeight(Context context) {
        Resources res = context.getResources();
        // status_bar_custom_header_height is decorative (full-panel background only). Layout
        // insets follow the clock row so the height slider never shifts QS tiles.
        int style = Settings.System.getIntForUser(context.getContentResolver(),
                "qs_header_clock_style", 2, UserHandle.USER_CURRENT);
        if (style == 3) {
            return res.getDimensionPixelSize(R.dimen.qs_header_height_custom_analog);
        }
        if (style == 10) {
            return res.getDimensionPixelSize(R.dimen.qs_header_height_custom_weather);
        }
        if (style == 12) {
            return res.getDimensionPixelSize(R.dimen.qs_header_height_custom_lily);
        }
        return res.getDimensionPixelSize(R.dimen.qs_header_height_custom);
   }

   /**
    * Full shade header height for custom QS clocks: content row + status bar inset (notch safe).
    * [STATUS_BAR_CUSTOM_HEADER_HEIGHT] affects only the decorative background image, not this inset.
    */
   public static int getCustomQsShadeHeaderHeight(Context context) {
        return getCustomQsHeaderContentHeight(context)
                + SystemBarUtils.getStatusBarHeight(context);
   }

   /** Height of the QS widgets row (sliders + pager), excluding the shade header clock band. */
   public static int getQsControlsBandHeight(Context context) {
        Resources res = context.getResources();
        return res.getDimensionPixelSize(R.dimen.qs_controls_center_height)
                + res.getDimensionPixelSize(R.dimen.qs_controls_margin_bottom)
                + 2; // qs_controls_layout inner marginTop
   }

   /**
    * Scroll-view top inset: positions expanded QS content below split_shade_status_bar (clock).
    */
   public static int getQsScrollViewPaddingTop(Context context) {
        Resources res = context.getResources();
        if (LargeScreenUtils.shouldUseLargeScreenShadeHeader(res)) {
            return QSUtils.getQsHeaderSystemIconsAreaHeight(context);
        }
        KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
        boolean onKeyguard = km != null && km.isKeyguardLocked();
        // Lockscreen QS: decorative custom header image is hidden — avoid large scroll inset jumps.
        if (onKeyguard) {
            if (isCustomQsHeaderClockEnabled(context)) {
                return getCustomQsShadeHeaderHeight(context);
            }
            return LargeScreenHeaderHelper.getLargeScreenHeaderHeight(context);
        }
        if (isCustomQsHeaderClockEnabled(context) || isCustomHeaderImageEnabled(context)) {
            return getCustomQsShadeHeaderHeight(context);
        }
        return LargeScreenHeaderHelper.getLargeScreenHeaderHeight(context);
   }

   /** Top padding for the expanded QS tile grid, accounting for header + widgets. */
   public static int getQsPanelPaddingTop(Context context) {
        Resources res = context.getResources();
        if (usesMaterialLabeledQsStyle(context)) {
            return res.getDimensionPixelSize(R.dimen.qs_panel_padding_top_custom);
        }
        if (isCustomQsHeaderClockEnabled(context)) {
            if (canShowQsWidgets(context)) {
                // Scroll view already clears the custom header; pad only for widgets + tiles gap.
                return getQsControlsBandHeight(context)
                        + res.getDimensionPixelSize(R.dimen.qs_panel_padding_top_custom);
            }
            return res.getDimensionPixelSize(R.dimen.qs_panel_padding_top_custom);
        }
        return res.getDimensionPixelSize(canShowQsWidgets(context)
                ? R.dimen.qs_controls_padding_top
                : R.dimen.qs_panel_padding_top);
   }
}
