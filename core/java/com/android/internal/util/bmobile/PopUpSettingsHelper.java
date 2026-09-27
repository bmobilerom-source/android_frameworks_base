/*
 * Copyright (C) 2024 The Nameless-AOSP Project
 * Copyright (C) 2026 The LineageOS Project
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.internal.util.bmobile;

import static android.provider.Settings.System.POP_UP_DOUBLE_TAP_ACTION;
import static android.provider.Settings.System.POP_UP_NOTIFICATION_BLACKLIST;
import static android.provider.Settings.System.POP_UP_NOTIFICATION_JUMP_LANDSCAPE;
import static android.provider.Settings.System.POP_UP_NOTIFICATION_JUMP_PORTRAIT;
import static android.provider.Settings.System.POP_UP_SINGLE_TAP_ACTION;

import android.content.Context;
import android.os.UserHandle;
import android.provider.Settings;
import android.text.TextUtils;

import com.android.internal.R;

/** @hide */
public final class PopUpSettingsHelper {

    private PopUpSettingsHelper() {}

    public static boolean isNotificationJumpEnabled(Context context, boolean landscape) {
        return isNotificationJumpEnabled(context, landscape, UserHandle.USER_CURRENT);
    }

    public static boolean isNotificationJumpEnabled(Context context, boolean landscape, int userId) {
        final boolean defaultEnabled = landscape
                ? context.getResources().getBoolean(
                        R.bool.config_popUpView_defaultNotificationLandJump)
                : context.getResources().getBoolean(
                        R.bool.config_popUpView_defaultNotificationPortJump);
        return Settings.System.getIntForUser(context.getContentResolver(), landscape
                        ? POP_UP_NOTIFICATION_JUMP_LANDSCAPE : POP_UP_NOTIFICATION_JUMP_PORTRAIT,
                defaultEnabled ? 1 : 0, userId) == 1;
    }

    public static String getNotificationJumpBlacklist(Context context) {
        return getNotificationJumpBlacklist(context, UserHandle.USER_CURRENT);
    }

    public static String getNotificationJumpBlacklist(Context context, int userId) {
        return Settings.System.getStringForUser(context.getContentResolver(),
                POP_UP_NOTIFICATION_BLACKLIST, userId);
    }

    public static int getSingleTapAction(Context context) {
        return getSingleTapAction(context, UserHandle.USER_CURRENT);
    }

    public static int getSingleTapAction(Context context, int userId) {
        final int defaultAction = context.getResources().getInteger(
                R.integer.config_popUpView_defaultSingleTapAction);
        return Settings.System.getIntForUser(context.getContentResolver(),
                POP_UP_SINGLE_TAP_ACTION, defaultAction, userId);
    }

    public static int getDoubleTapAction(Context context) {
        return getDoubleTapAction(context, UserHandle.USER_CURRENT);
    }

    public static int getDoubleTapAction(Context context, int userId) {
        final int defaultAction = context.getResources().getInteger(
                R.integer.config_popUpView_defaultDoubleTapAction);
        return Settings.System.getIntForUser(context.getContentResolver(),
                POP_UP_DOUBLE_TAP_ACTION, defaultAction, userId);
    }

    public static boolean isPackageBlacklisted(Context context, String packageName, int userId) {
        if (TextUtils.isEmpty(packageName)
                || BmobilePopUpConstants.isInSystemNotificationBlacklist(packageName)) {
            return true;
        }
        final String raw = getNotificationJumpBlacklist(context, userId);
        if (TextUtils.isEmpty(raw)) {
            return false;
        }
        for (String entry : raw.split(",")) {
            final String trimmed = entry.trim();
            if (!trimmed.isEmpty() && trimmed.equals(packageName)) {
                return true;
            }
        }
        return false;
    }
}
