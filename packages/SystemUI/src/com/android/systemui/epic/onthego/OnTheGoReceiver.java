/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.systemui.epic.onthego;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.util.Log;

/**
 * Broadcast receiver to handle OnTheGo service control from Settings.
 * Starts/stops via {@link Context#startForegroundService} so Android 14+
 * keeps the {@code :onthego} process alive with an FGS notification.
 */
public class OnTheGoReceiver extends BroadcastReceiver {

    private static final String TAG = "OnTheGoReceiver";
    private static final ComponentName ONTHEGO_SERVICE = new ComponentName(
            "com.android.systemui",
            "com.android.systemui.epic.onthego.OnTheGoService");

    @Override
    public void onReceive(Context context, Intent intent) {
        final String action = intent != null ? intent.getAction() : null;
        Log.i(TAG, "OnTheGoReceiver action=" + action);

        if (OnTheGoService.ACTION_BROADCAST_START.equals(action)) {
            Settings.System.putInt(context.getContentResolver(),
                    Settings.System.ON_THE_GO_ENABLED, 1);
            dispatchService(context, OnTheGoService.ACTION_START);
        } else if (OnTheGoService.ACTION_BROADCAST_STOP.equals(action)) {
            Settings.System.putInt(context.getContentResolver(),
                    Settings.System.ON_THE_GO_ENABLED, 0);
            dispatchService(context, OnTheGoService.ACTION_STOP);
        } else {
            Log.w(TAG, "Unknown action: " + action);
        }
    }

    private void dispatchService(Context context, String serviceAction) {
        try {
            Intent serviceIntent = new Intent();
            serviceIntent.setComponent(ONTHEGO_SERVICE);
            serviceIntent.setAction(serviceAction);
            ComponentName result = context.startForegroundService(serviceIntent);
            Log.i(TAG, "startForegroundService action=" + serviceAction + " result=" + result);
        } catch (Exception e) {
            Log.e(TAG, "startForegroundService failed action=" + serviceAction, e);
            try {
                Intent fallback = new Intent();
                fallback.setComponent(ONTHEGO_SERVICE);
                fallback.setAction(serviceAction);
                context.startService(fallback);
            } catch (Exception e2) {
                Log.e(TAG, "startService fallback failed", e2);
            }
        }
    }
}
