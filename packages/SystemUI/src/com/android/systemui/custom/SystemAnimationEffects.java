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
import android.os.UserHandle;
import android.provider.Settings;

/**
 * Reads user-facing system animation effect settings from Settings.System.
 */
public final class SystemAnimationEffects {

    public static final String KEY_CHARGING_ANIMATION_ENABLED = "charging_animation_enabled";
    public static final String KEY_SCREEN_OFF_ANIMATION_STYLE = "screen_off_animation_style";
    public static final String KEY_QS_TILE_ANIMATION_STYLE = "qs_tile_animation_style";

    /** Screen-off: 0 stock, 1 slow fade, 2 fast fade */
    public static final int SCREEN_OFF_STOCK = 0;
    public static final int SCREEN_OFF_SLOW = 1;
    public static final int SCREEN_OFF_FAST = 2;

    /** QS tile press: 0 stock bounce, 1 minimal, 2 extra bounce */
    public static final int QS_TILE_STOCK = 0;
    public static final int QS_TILE_MINIMAL = 1;
    public static final int QS_TILE_BOUNCE = 2;

    // Durations kept far apart so stock / slow / fast are obvious on device.
    private static final long SCREEN_OFF_DURATION_STOCK_MS = 500L;
    private static final long SCREEN_OFF_DURATION_SLOW_MS = 1100L;
    private static final long SCREEN_OFF_DURATION_FAST_MS = 160L;

    private SystemAnimationEffects() {}

    public static boolean isChargingAnimationEnabled(Context context) {
        return Settings.System.getIntForUser(context.getContentResolver(),
                KEY_CHARGING_ANIMATION_ENABLED, 1, UserHandle.USER_CURRENT) != 0;
    }

    public static int getScreenOffAnimationStyle(Context context) {
        return Settings.System.getIntForUser(context.getContentResolver(),
                KEY_SCREEN_OFF_ANIMATION_STYLE, SCREEN_OFF_STOCK, UserHandle.USER_CURRENT);
    }

    public static long getScreenOffLightRevealDurationMs(Context context) {
        switch (getScreenOffAnimationStyle(context)) {
            case SCREEN_OFF_SLOW:
                return SCREEN_OFF_DURATION_SLOW_MS;
            case SCREEN_OFF_FAST:
                return SCREEN_OFF_DURATION_FAST_MS;
            case SCREEN_OFF_STOCK:
            default:
                return SCREEN_OFF_DURATION_STOCK_MS;
        }
    }

    public static int getQsTileAnimationStyle(Context context) {
        return Settings.System.getIntForUser(context.getContentResolver(),
                KEY_QS_TILE_ANIMATION_STYLE, QS_TILE_STOCK, UserHandle.USER_CURRENT);
    }

    public static boolean isQsTilePhysicsEnabled(Context context) {
        return getQsTileAnimationStyle(context) != QS_TILE_MINIMAL;
    }

    public static float getQsTilePressScale(Context context) {
        switch (getQsTileAnimationStyle(context)) {
            case QS_TILE_BOUNCE:
                return 0.62f;
            case QS_TILE_MINIMAL:
                return 1.0f;
            case QS_TILE_STOCK:
            default:
                return 0.76f;
        }
    }

    public static float getQsTileBounceScale(Context context) {
        switch (getQsTileAnimationStyle(context)) {
            case QS_TILE_BOUNCE:
                return 1.14f;
            case QS_TILE_MINIMAL:
                return 1.0f;
            case QS_TILE_STOCK:
            default:
                return 1.10f;
        }
    }
}
