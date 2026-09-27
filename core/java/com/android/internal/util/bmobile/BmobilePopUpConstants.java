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

import android.util.ArraySet;

/** Avium-compatible mini-window intents; LMO freeform is the rendering engine. */
public final class BmobilePopUpConstants {

    /** Legacy Rising / Avium broadcast for third-party launchers. */
    public static final String ACTION_START_MINI_WINDOW = "org.rising.intent.START_MINI_WINDOW";

    public static final String ACTION_START_FREEFORM = "com.libremobileos.freeform.START_FREEFORM";

    public static final String PERMISSION_START_FREEFORM =
            "com.libremobileos.permission.START_FREEFORM";

    public static final String EXTRA_PACKAGE_NAME = "packageName";
    public static final String EXTRA_ACTIVITY_NAME = "activityName";
    public static final String EXTRA_USER_ID = "userId";
    public static final String EXTRA_TASK_ID = "taskId";

    public static final String LMO_FREEFORM_PACKAGE = "com.libremobileos.freeform";
    public static final String LMO_START_RECEIVER =
            "com.libremobileos.freeform.receiver.StartFreeformReceiver";

    public static final String SECURE_WORKSPACE_SESSION_ACTIVE = "workingspace_session_active";

    public static final int TAP_ACTION_PIN_WINDOW = 0;
    public static final int TAP_ACTION_EXIT = 1;
    public static final int TAP_ACTION_NOTHING = 2;

    private static final ArraySet<String> SYSTEM_NOTIFICATION_BLACKLIST = new ArraySet<>();

    static {
        SYSTEM_NOTIFICATION_BLACKLIST.add("android");
        SYSTEM_NOTIFICATION_BLACKLIST.add("com.android.systemui");
        SYSTEM_NOTIFICATION_BLACKLIST.add("com.android.chrome");
        SYSTEM_NOTIFICATION_BLACKLIST.add("com.android.packageinstaller");
        SYSTEM_NOTIFICATION_BLACKLIST.add("com.google.android.gms");
        SYSTEM_NOTIFICATION_BLACKLIST.add("com.google.android.packageinstaller");
    }

    private BmobilePopUpConstants() {}

    public static boolean isInSystemNotificationBlacklist(String packageName) {
        return packageName != null && SYSTEM_NOTIFICATION_BLACKLIST.contains(packageName);
    }
}
