/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 */
package com.android.server.wm;

import android.content.Context;
import android.os.BatteryManager;
import android.os.SystemProperties;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Slog;

import com.android.internal.app.IWorkingSpaceCallback;

import java.util.List;

import lineageos.health.HealthInterface;

class SessionStateDispatcher {

    private static final String TAG = "SessionStateDispatcher";
    private static final String KEY_SESSION_ACTIVE = "workingspace_session_active";
    private static final String KEY_FOCUS_MODE_ACTIVE = "workingspace_focus_mode_active";
    private static final String KEY_BYPASS_CHARGE_ENABLED = "bypass_charge_enabled";

    private final Context mContext;
    private final List<IWorkingSpaceCallback> mCallbacks;

    private int mChargeControlLimit = 100;
    private boolean mWasChargingControlEnabled = false;

    SessionStateDispatcher(Context context, List<IWorkingSpaceCallback> callbacks) {
        mContext = context;
        mCallbacks = callbacks;
    }

    void dispatchSessionState(boolean active, String packageName) {
        Settings.Secure.putIntForUser(mContext.getContentResolver(),
                KEY_SESSION_ACTIVE, active ? 1 : 0, UserHandle.USER_CURRENT);

        for (IWorkingSpaceCallback callback : mCallbacks) {
            try {
                if (active && packageName != null) {
                    callback.onSessionStart(packageName);
                } else {
                    callback.onSessionEnd();
                }
            } catch (Exception e) {
                Slog.w(TAG, "Removing dead callback", e);
                mCallbacks.remove(callback);
            }
        }

        if (active) {
            if (bypassChargeEnabled()) {
                mChargeControlLimit = getChargingLimit();
                setBypassActive(true);
                setSmartChargeLvl(battLevel());
            }
        } else if (bypassChargeEnabled()) {
            setBypassActive(false);
            setSmartChargeLvl(mChargeControlLimit);
        }
    }

    boolean isFocusModeActive() {
        return Settings.Secure.getIntForUser(mContext.getContentResolver(),
                KEY_FOCUS_MODE_ACTIVE, 0, UserHandle.USER_CURRENT) == 1;
    }

    void boostPerf(boolean enable) {
        int perfByUser = Settings.System.getIntForUser(
                mContext.getContentResolver(), "power_mode_perf_by_user", 0,
                UserHandle.USER_CURRENT);
        if (perfByUser == 1) {
            return;
        }
        Settings.System.putIntForUser(mContext.getContentResolver(),
                "persist.sys.power_mode_perf", enable ? 1 : 0,
                UserHandle.USER_CURRENT);
        SystemProperties.set("persist.sys.power_mode_perf", enable ? "1" : "0");
    }

    private boolean bypassChargeEnabled() {
        return Settings.System.getIntForUser(mContext.getContentResolver(),
                KEY_BYPASS_CHARGE_ENABLED, 0, UserHandle.USER_CURRENT) == 1;
    }

    private int getChargingLimit() {
        try {
            HealthInterface health = HealthInterface.getInstance(mContext);
            mWasChargingControlEnabled = health.getEnabled();
            if (mWasChargingControlEnabled) {
                return health.getLimit();
            }
        } catch (Exception e) {
            Slog.w(TAG, "Failed to get charging limit", e);
        }
        return 100;
    }

    private int battLevel() {
        BatteryManager bm = mContext.getSystemService(BatteryManager.class);
        return bm != null ? bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) : -1;
    }

    private void setSmartChargeLvl(int value) {
        try {
            HealthInterface health = HealthInterface.getInstance(mContext);
            health.setMode(HealthInterface.MODE_LIMIT);
            health.setLimit(value);
        } catch (Exception e) {
            Slog.w(TAG, "Failed to set charging limit", e);
        }
    }

    private void setBypassActive(boolean value) {
        try {
            HealthInterface health = HealthInterface.getInstance(mContext);
            health.setEnabled(value || mWasChargingControlEnabled);
        } catch (Exception e) {
            Slog.w(TAG, "Failed to set charging bypass", e);
        }
    }
}
