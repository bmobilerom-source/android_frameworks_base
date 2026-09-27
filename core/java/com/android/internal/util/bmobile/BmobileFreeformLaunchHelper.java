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

package com.android.internal.util.bmobile;

import static android.provider.Settings.Global.DEVELOPMENT_ENABLE_FREEFORM_WINDOWS_SUPPORT;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.UserHandle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Slog;

/** Routes Avium-style pop-up policy to LMO freeform windows. */
public final class BmobileFreeformLaunchHelper {

    private static final String TAG = "BmobileFreeformLaunch";

    private BmobileFreeformLaunchHelper() {}

    public static boolean isFreeformEnabled(Context context) {
        return Settings.Global.getInt(context.getContentResolver(),
                DEVELOPMENT_ENABLE_FREEFORM_WINDOWS_SUPPORT, 0) != 0;
    }

    public static boolean isWorkingSpaceSessionActive(Context context, int userId) {
        return Settings.Secure.getIntForUser(context.getContentResolver(),
                BmobilePopUpConstants.SECURE_WORKSPACE_SESSION_ACTIVE, 0, userId) == 1;
    }

    public static boolean canLaunchPopUp(Context context, String packageName, int userId) {
        if (context == null || TextUtils.isEmpty(packageName)) {
            return false;
        }
        if (!isFreeformEnabled(context)) {
            return false;
        }
        if (isWorkingSpaceSessionActive(context, userId)) {
            return false;
        }
        if (PopUpSettingsHelper.isPackageBlacklisted(context, packageName, userId)) {
            return false;
        }
        return isPackageInstalled(context, packageName);
    }

    public static boolean launchPackage(Context context, String packageName, String activityName,
            int userId, int taskId) {
        if (!canLaunchPopUp(context, packageName, userId)) {
            return false;
        }
        if (TextUtils.isEmpty(activityName)) {
            final Intent launch = context.getPackageManager()
                    .getLaunchIntentForPackage(packageName);
            if (launch == null || launch.getComponent() == null) {
                return false;
            }
            activityName = launch.getComponent().getClassName();
        }
        return sendStartFreeformBroadcast(context, packageName, activityName, userId, taskId);
    }

    /**
     * Attempt to open a notification pending intent in LMO freeform instead of full-screen.
     *
     * @return true if the freeform launch was dispatched (caller should skip default intent send).
     */
    public static boolean tryLaunchFromNotificationPendingIntent(Context context,
            PendingIntent pendingIntent, int userId) {
        if (pendingIntent == null || !isFreeformEnabled(context)) {
            return false;
        }
        final String creatorPackage = pendingIntent.getCreatorPackage();
        if (!canLaunchPopUp(context, creatorPackage, userId)) {
            return false;
        }
        String activityName = null;
        final Intent launch = context.getPackageManager()
                .getLaunchIntentForPackage(creatorPackage);
        if (launch != null && launch.getComponent() != null) {
            activityName = launch.getComponent().getClassName();
        }
        if (TextUtils.isEmpty(activityName)) {
            return false;
        }
        return sendStartFreeformBroadcast(context, creatorPackage, activityName, userId, -1);
    }

    /** Handles {@link BmobilePopUpConstants#ACTION_START_MINI_WINDOW}. */
    public static void handleStartMiniWindowIntent(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        final String packageName = intent.getStringExtra(BmobilePopUpConstants.EXTRA_PACKAGE_NAME);
        if (TextUtils.isEmpty(packageName)) {
            return;
        }
        final String activityName = intent.getStringExtra(BmobilePopUpConstants.EXTRA_ACTIVITY_NAME);
        final int userId = intent.getIntExtra(BmobilePopUpConstants.EXTRA_USER_ID,
                UserHandle.USER_CURRENT);
        final int taskId = intent.getIntExtra(BmobilePopUpConstants.EXTRA_TASK_ID, -1);
        launchPackage(context, packageName, activityName, userId, taskId);
    }

    private static boolean sendStartFreeformBroadcast(Context context, String packageName,
            String activityName, int userId, int taskId) {
        final Intent intent = new Intent(BmobilePopUpConstants.ACTION_START_FREEFORM);
        intent.setComponent(new ComponentName(
                BmobilePopUpConstants.LMO_FREEFORM_PACKAGE,
                BmobilePopUpConstants.LMO_START_RECEIVER));
        intent.putExtra(BmobilePopUpConstants.EXTRA_PACKAGE_NAME, packageName);
        intent.putExtra(BmobilePopUpConstants.EXTRA_ACTIVITY_NAME, activityName);
        intent.putExtra(BmobilePopUpConstants.EXTRA_USER_ID, userId);
        intent.putExtra(BmobilePopUpConstants.EXTRA_TASK_ID, taskId);
        try {
            context.sendBroadcast(intent, BmobilePopUpConstants.PERMISSION_START_FREEFORM);
            return true;
        } catch (Exception e) {
            Slog.e(TAG, "START_FREEFORM broadcast failed for " + packageName, e);
            return false;
        }
    }

    private static boolean isPackageInstalled(Context context, String packageName) {
        try {
            context.getPackageManager().getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}
