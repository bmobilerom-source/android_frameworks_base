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

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.util.Log;

import com.android.systemui.CoreStartable;
import com.android.systemui.dagger.SysUISingleton;

import javax.inject.Inject;

/**
 * Registers {@link OnTheGoObserver} and restores On-The-Go after SystemUI start
 * when {@link Settings.System#ON_THE_GO_ENABLED} is already set.
 */
@SysUISingleton
public class OnTheGoStartable implements CoreStartable {

    private static final String TAG = "OnTheGoStartable";
    private static final ComponentName ONTHEGO_SERVICE = new ComponentName(
            "com.android.systemui",
            "com.android.systemui.epic.onthego.OnTheGoService");

    private final Context mContext;
    private final OnTheGoObserver mObserver;

    @Inject
    public OnTheGoStartable(Context context) {
        mContext = context;
        mObserver = new OnTheGoObserver(context);
    }

    @Override
    public void start() {
        mObserver.register();
        if (Settings.System.getInt(mContext.getContentResolver(),
                Settings.System.ON_THE_GO_ENABLED, 0) != 1) {
            return;
        }
        Log.i(TAG, "Restoring OnTheGo after SystemUI start");
        try {
            Intent serviceIntent = new Intent();
            serviceIntent.setComponent(ONTHEGO_SERVICE);
            serviceIntent.setAction(OnTheGoService.ACTION_START);
            mContext.startForegroundService(serviceIntent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to restore OnTheGo", e);
        }
    }
}
