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

package com.android.server.location.privacy;

import android.content.ContentResolver;
import android.content.Context;
import android.location.Location;
import android.location.util.identity.CallerIdentity;
import android.os.Process;
import android.os.SystemProperties;
import android.provider.Settings;
import android.util.Log;

import java.util.Calendar;
import java.util.Random;
import java.util.Set;

/**
 * System-server side location privacy policy for bMobile controls.
 */
public final class BLocationPrivacyPolicy {

    private static final String TAG = "BLocationPrivacyPolicy";
    private static final boolean DEBUG = Log.isLoggable(TAG, Log.DEBUG);

    /** Set persist.bmobile.blocation_enforce=0 to disable masking at runtime. */
    private static final String PROP_ENFORCE = "persist.bmobile.blocation_enforce";

    public static final String KEY_LOCATION_PRECISION = "location_precision";
    public static final String KEY_LOCATION_SHARING = "location_sharing_enabled";
    public static final String KEY_BACKGROUND_ACCESS = "location_background_access_enabled";
    public static final String KEY_TIME_RESTRICTIONS = "location_time_restrictions_enabled";
    public static final String KEY_ALLOWED_TIMES = "location_allowed_times";

    private static final float COARSE_NOISE_RADIUS_METERS = 5000.0f;
    private static final float APPROXIMATE_NOISE_RADIUS_METERS = 1000.0f;

    private static final Set<String> EXEMPT_PACKAGES = Set.of(
            "android",
            "com.android.settings",
            "com.android.phone",
            "com.android.systemui",
            "com.android.emergency"
    );

    private final ContentResolver mResolver;
    private final Random mRandom = new Random();

    public BLocationPrivacyPolicy(Context context) {
        mResolver = context.getContentResolver();
    }

    public boolean isEnforcementEnabled() {
        return SystemProperties.getBoolean(PROP_ENFORCE, true);
    }

    public boolean shouldMaskLocation(CallerIdentity identity, boolean isBackground,
            boolean onlyBypassPermitted, boolean inEmergencySession) {
        if (!isEnforcementEnabled()) {
            return false;
        }
        if (onlyBypassPermitted || inEmergencySession) {
            return false;
        }
        if (identity != null) {
            if (identity.getUid() == Process.SYSTEM_UID) {
                return false;
            }
            final String packageName = identity.getPackageName();
            if (packageName != null && EXEMPT_PACKAGES.contains(packageName)) {
                return false;
            }
        }

        boolean sharingEnabled = Settings.Secure.getInt(
                mResolver, KEY_LOCATION_SHARING, 1) == 1;
        if (!sharingEnabled) {
            logMask(identity, "sharing disabled");
            return true;
        }

        if (isBackground) {
            boolean backgroundEnabled = Settings.Secure.getInt(
                    mResolver, KEY_BACKGROUND_ACCESS, 1) == 1;
            if (!backgroundEnabled) {
                logMask(identity, "background access disabled");
                return true;
            }
        }

        boolean timeRestrictionsEnabled = Settings.Secure.getInt(
                mResolver, KEY_TIME_RESTRICTIONS, 0) == 1;
        if (timeRestrictionsEnabled && !isTimeAllowed()) {
            logMask(identity, "time restrictions active");
            return true;
        }

        return false;
    }

    public boolean shouldMaskLocation(boolean isBackground) {
        return shouldMaskLocation(null, isBackground, false, false);
    }

    public Location applyPrecision(Location location) {
        if (location == null || !isEnforcementEnabled()) {
            return location;
        }
        String precision = Settings.Secure.getString(mResolver, KEY_LOCATION_PRECISION);
        if (precision == null) {
            precision = "precise";
        }

        if ("precise".equals(precision)) {
            return location;
        }

        Location coarsened = new Location(location);
        if ("coarse".equals(precision)) {
            coarsenLocationWithNoise(coarsened, COARSE_NOISE_RADIUS_METERS);
            coarsened.setAccuracy(Math.max(coarsened.getAccuracy(), 5000.0f));
        } else if ("approximate".equals(precision)) {
            coarsenLocationWithNoise(coarsened, APPROXIMATE_NOISE_RADIUS_METERS);
            coarsened.setAccuracy(Math.max(coarsened.getAccuracy(), 1000.0f));
        }
        return coarsened;
    }

    private void logMask(CallerIdentity identity, String reason) {
        if (DEBUG) {
            final String pkg = identity != null ? identity.getPackageName() : "?";
            Log.d(TAG, "masking location for " + pkg + ": " + reason);
        }
    }

    private boolean isTimeAllowed() {
        String allowedTimes = Settings.Secure.getString(mResolver, KEY_ALLOWED_TIMES);
        if (allowedTimes == null || "always".equals(allowedTimes)) {
            return true;
        }

        int currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        switch (allowedTimes) {
            case "daytime":
                return currentHour >= 6 && currentHour < 22;
            case "business":
                return currentHour >= 9 && currentHour < 17;
            case "evening":
                return currentHour >= 18 && currentHour < 23;
            default:
                return true;
        }
    }

    private void coarsenLocationWithNoise(Location location, float radiusMeters) {
        double angle = mRandom.nextDouble() * 2 * Math.PI;
        double distance = mRandom.nextDouble() * radiusMeters;

        double latOffset = distance * Math.cos(angle) / 111320.0;
        double lonOffset = distance * Math.sin(angle)
                / (111320.0 * Math.cos(Math.toRadians(location.getLatitude())));

        location.setLatitude(location.getLatitude() + latOffset);
        location.setLongitude(location.getLongitude() + lonOffset);
    }
}
