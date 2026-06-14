/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.custom;

import android.content.Context;
import android.os.SystemProperties;
import android.os.UserHandle;
import android.provider.Settings;
import android.text.TextUtils;

/**
 * Central gate for bmobile ambient customization overlays in SystemUI.
 *
 * Rollback without reflash:
 *   adb shell setprop persist.sys.disable_ambient_customization 1
 *   adb shell settings put system ambient_text 0
 *   adb shell settings put system ambient_image 0
 */
public final class AmbientCustomizationController {

    /** When "1", ambient overlays are never shown regardless of user settings. */
    public static final String DISABLE_PROPERTY = "persist.sys.disable_ambient_customization";

    private AmbientCustomizationController() {
    }

    public static boolean isKillSwitchActive() {
        return SystemProperties.getBoolean(DISABLE_PROPERTY, false);
    }

    public static boolean isAmbientTextSettingEnabled(Context context) {
        return Settings.System.getIntForUser(context.getContentResolver(),
                Settings.System.AMBIENT_TEXT, 0, UserHandle.USER_CURRENT) != 0;
    }

    public static boolean isAmbientImageSettingEnabled(Context context) {
        return Settings.System.getIntForUser(context.getContentResolver(),
                Settings.System.AMBIENT_IMAGE, 0, UserHandle.USER_CURRENT) != 0;
    }

    public static boolean isAmbientTextAnimationEnabled(Context context) {
        return Settings.System.getIntForUser(context.getContentResolver(),
                Settings.System.AMBIENT_TEXT_ANIMATION, 0, UserHandle.USER_CURRENT) != 0;
    }

    /** Overlays must only appear while dozing or during an ambient pulse. */
    public static boolean shouldShowAmbientOverlays(Context context, boolean dozing,
            boolean pulsing) {
        if (isKillSwitchActive()) {
            return false;
        }
        return dozing || pulsing;
    }

    public static boolean shouldShowAmbientText(Context context, boolean dozing, boolean pulsing) {
        if (!shouldShowAmbientOverlays(context, dozing, pulsing)) {
            return false;
        }
        if (!isAmbientTextSettingEnabled(context)) {
            return false;
        }
        return hasAmbientTextContent(context);
    }

    public static boolean shouldShowAmbientImage(Context context, boolean dozing, boolean pulsing) {
        if (!shouldShowAmbientOverlays(context, dozing, pulsing)) {
            return false;
        }
        if (!isAmbientImageSettingEnabled(context)) {
            return false;
        }
        return hasAmbientImageSource(context);
    }

    /** Stock lock screen clock stays visible; custom AOD clock overlay is disabled for now. */
    public static boolean shouldSuppressKeyguardClock(Context context, boolean dozing,
            boolean pulsing) {
        return false;
    }

    private static boolean hasAmbientTextContent(Context context) {
        final String text = Settings.System.getStringForUser(
                context.getContentResolver(), Settings.System.AMBIENT_TEXT_STRING,
                UserHandle.USER_CURRENT);
        if (!TextUtils.isEmpty(text)) {
            return true;
        }
        // Enabled without custom copy still shows the text overlay path (lock screen clock above).
        return isAmbientTextSettingEnabled(context);
    }

    private static boolean hasAmbientImageSource(Context context) {
        final String imageFile = Settings.System.getStringForUser(
                context.getContentResolver(), Settings.System.AMBIENT_IMAGE_FILE,
                UserHandle.USER_CURRENT);
        if (!TextUtils.isEmpty(imageFile)) {
            return true;
        }
        final String imageUri = Settings.System.getStringForUser(
                context.getContentResolver(), Settings.System.AMBIENT_CUSTOM_IMAGE,
                UserHandle.USER_CURRENT);
        return !TextUtils.isEmpty(imageUri);
    }
}
