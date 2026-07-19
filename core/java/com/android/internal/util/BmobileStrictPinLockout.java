/*
 * Copyright (C) 2026 BashaMobile
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://apache.org/licenses/LICENSE-2.0
 */

package com.android.internal.util;

import android.content.Context;
import android.provider.Settings;

/**
 * ROM stricter lockscreen lockout layered on Gatekeeper timeouts.
 * When enabled, uses max(gatekeeperTimeout, ROM table).
 *
 * @hide
 */
public final class BmobileStrictPinLockout {
    private static final int MS_60S = 60_000;
    private static final int MS_5M = 5 * 60_000;
    private static final int MS_30M = 30 * 60_000;
    private static final int MS_24H = 24 * 60 * 60_000;

    private BmobileStrictPinLockout() {}

    public static boolean isEnabled(Context context) {
        if (context == null) {
            return false;
        }
        return Settings.Secure.getInt(context.getContentResolver(),
                Settings.Secure.BMOBILE_AP_STRICT_PIN_LOCKOUT, 0) == 1;
    }

    /**
     * @param failedAttemptCount count after this failure (1-based for this attempt)
     * @param gatekeeperTimeoutMs timeout from Gatekeeper (may be 0)
     */
    public static int adjustTimeoutMs(Context context, int failedAttemptCount,
            int gatekeeperTimeoutMs) {
        if (!isEnabled(context)) {
            return gatekeeperTimeoutMs;
        }
        final int rom = romTableTimeoutMs(failedAttemptCount);
        return Math.max(gatekeeperTimeoutMs, rom);
    }

    private static int romTableTimeoutMs(int fails) {
        if (fails >= 15) {
            return MS_24H;
        }
        if (fails >= 10) {
            return MS_30M;
        }
        if (fails >= 8) {
            return MS_5M;
        }
        if (fails >= 5) {
            return MS_60S;
        }
        return 0;
    }
}
