/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.packageinstaller;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.provider.Settings;
import android.text.TextUtils;

/**
 * Install-source whitelist policy for bMobile PackageInstaller enforcement.
 */
public final class InstallAppWhitelistPolicy {

    private static final String SETTINGS_KEY = "install_app_whitelist_enabled";
    private static final String[] DEFAULT_ALLOWED_PACKAGES = new String[] {
            "com.aurora.store",
            "com.aurora.store.nightly",
            "com.aurora.services",
            "com.android.vending",
            "com.android.packageinstaller",
            "com.android.providers.downloads",
            "com.android.documentsui"
    };

    private InstallAppWhitelistPolicy() {}

    public static boolean isEnabled(Context context) {
        // Default off so Aurora Store works until the user opts into the restriction.
        return Settings.Secure.getInt(
                context.getContentResolver(), SETTINGS_KEY, 0) != 0;
    }

    /**
     * Whether this install request may proceed when the AppSec whitelist is on.
     * Checks the UI caller, the session installer, and the originating UID.
     */
    public static boolean isInstallAllowed(Context context, String callingPackage,
            int originatingUid, String installerPackageName) {
        if (!isEnabled(context)) {
            return true;
        }
        if (isPackageWhitelisted(context, callingPackage)
                || isPackageWhitelisted(context, installerPackageName)
                || isUidWhitelisted(context, originatingUid)) {
            return true;
        }
        return false;
    }

    public static boolean isPackageWhitelisted(Context context, String packageName) {
        if (context == null || TextUtils.isEmpty(packageName)) {
            return false;
        }
        for (String allowedPackage : getAllowedPackages(context)) {
            if (TextUtils.equals(allowedPackage, packageName)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isUidWhitelisted(Context context, int uid) {
        if (context == null || uid < 0) {
            return false;
        }
        final PackageManager packageManager = context.getPackageManager();
        final String[] packageNames = packageManager.getPackagesForUid(uid);
        if (packageNames == null || packageNames.length == 0) {
            return false;
        }
        for (String packageName : packageNames) {
            if (isPackageWhitelisted(context, packageName)) {
                return true;
            }
        }
        return false;
    }

    private static String[] getAllowedPackages(Context context) {
        try {
            final Resources resources = context.getResources();
            final int id = resources.getIdentifier(
                    "config_allowed_install_app_packages", "array", "android");
            if (id != 0) {
                final String[] packages = resources.getStringArray(id);
                if (packages != null && packages.length > 0) {
                    return packages;
                }
            }
        } catch (Resources.NotFoundException ignored) {
            // Fall back to built-ins below.
        }
        return DEFAULT_ALLOWED_PACKAGES;
    }
}
