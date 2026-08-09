/*
 * SPDX-FileCopyrightText: 2026 BMobile / LineageOS contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.server.bmobile;

import android.app.BmobileAlerterAction;
import android.app.BmobileAlerterRequest;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Handler;
import android.os.PowerManager;
import android.os.UpdateEngine;
import android.os.UpdateEngineCallback;
import android.provider.Settings;
import android.util.Slog;

import com.android.server.LocalServices;
import com.android.server.SystemService;
import com.android.server.notification.NotificationManagerInternal;

import java.util.UUID;

/**
 * Shows trusted system-wide BMobile alert banners for OTA reboot and battery saver events.
 *
 * @hide
 */
public final class BmobileSystemAlerterService extends SystemService {

    private static final String TAG = "BmobileSystemAlerter";
    private static final String ACTION_REBOOT_NOW = "com.bmobile.action.SYSTEM_ALERTER_REBOOT_NOW";
    private static final String TOKEN_OTA_REBOOT = "system:ota-reboot";
    private static final String TOKEN_BATTERY_SAVER = "system:battery-saver";
    private static final long SYSTEMUI_READY_DELAY_MS = 8_000L;

    private final Handler mHandler;
    private NotificationManagerInternal mNotificationInternal;
    private boolean mOtaBannerShown;
    private boolean mBatterySaverBannerShown;
    private int mLastBatterySaver;

    public BmobileSystemAlerterService(Context context) {
        super(context);
        mHandler = new Handler(context.getMainLooper());
    }

    @Override
    public void onStart() {
    }

    @Override
    public void onBootPhase(int phase) {
        if (phase == SystemService.PHASE_SYSTEM_SERVICES_READY) {
            mNotificationInternal = LocalServices.getService(NotificationManagerInternal.class);
            registerRebootReceiver();
            registerBatterySaverObserver();
            registerOtaObserver();
            mHandler.postDelayed(this::maybeShowPendingOtaBanner, SYSTEMUI_READY_DELAY_MS);
        }
    }

    private void registerRebootReceiver() {
        IntentFilter filter = new IntentFilter(ACTION_REBOOT_NOW);
        getContext().registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                PowerManager pm = context.getSystemService(PowerManager.class);
                if (pm != null) {
                    pm.reboot(null);
                }
            }
        }, filter, Context.RECEIVER_NOT_EXPORTED);
    }

    private void registerBatterySaverObserver() {
        mLastBatterySaver = Settings.Global.getInt(getContext().getContentResolver(),
                Settings.Global.LOW_POWER_MODE, 0);
        ContentObserver observer = new ContentObserver(mHandler) {
            @Override
            public void onChange(boolean selfChange, Uri uri) {
                int enabled = Settings.Global.getInt(getContext().getContentResolver(),
                        Settings.Global.LOW_POWER_MODE, 0);
                if (enabled == 1 && mLastBatterySaver == 0) {
                    showBatterySaverBanner();
                }
                if (enabled == 0) {
                    mBatterySaverBannerShown = false;
                }
                mLastBatterySaver = enabled;
            }
        };
        getContext().getContentResolver().registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.LOW_POWER_MODE),
                false, observer);
    }

    private void registerOtaObserver() {
        UpdateEngine updateEngine = new UpdateEngine();
        updateEngine.bind(new UpdateEngineCallback() {
            @Override
            public void onStatusUpdate(int status, float percent) {
                if (status == UpdateEngine.UpdateStatusConstants.UPDATED_NEED_REBOOT) {
                    mHandler.post(BmobileSystemAlerterService.this::showOtaRebootBanner);
                }
            }

            @Override
            public void onPayloadApplicationComplete(int errorCode) {
            }
        });
    }

    private void maybeShowPendingOtaBanner() {
        UpdateEngine updateEngine = new UpdateEngine();
        updateEngine.bind(new UpdateEngineCallback() {
            @Override
            public void onStatusUpdate(int status, float percent) {
                if (status == UpdateEngine.UpdateStatusConstants.UPDATED_NEED_REBOOT) {
                    showOtaRebootBanner();
                }
                updateEngine.unbind();
            }

            @Override
            public void onPayloadApplicationComplete(int errorCode) {
                updateEngine.unbind();
            }
        });
    }

    private void showOtaRebootBanner() {
        if (mOtaBannerShown || mNotificationInternal == null) {
            return;
        }
        Context context = getContext();
        BmobileAlerterRequest request = new BmobileAlerterRequest();
        request.packageName = "android";
        request.token = TOKEN_OTA_REBOOT;
        request.title = context.getString(com.android.internal.R.string.bmobile_alerter_ota_title);
        request.text = context.getString(com.android.internal.R.string.bmobile_alerter_ota_text);
        request.style = BmobileAlerterRequest.STYLE_INFO;
        request.persistent = true;
        request.durationMs = BmobileAlerterRequest.MAX_SYSTEM_DURATION_MS;
        request.actions = buildOtaActions(context);
        mNotificationInternal.showBmobileAlerterFromSystem(request);
        mOtaBannerShown = true;
        Slog.i(TAG, "OTA reboot banner shown");
    }

    private void showBatterySaverBanner() {
        if (mBatterySaverBannerShown || mNotificationInternal == null) {
            return;
        }
        Context context = getContext();
        BmobileAlerterRequest request = new BmobileAlerterRequest();
        request.packageName = "android";
        request.token = TOKEN_BATTERY_SAVER + ":" + UUID.randomUUID();
        request.title = context.getString(
                com.android.internal.R.string.bmobile_alerter_battery_saver_title);
        request.text = context.getString(
                com.android.internal.R.string.bmobile_alerter_battery_saver_text);
        request.style = BmobileAlerterRequest.STYLE_WARNING;
        request.durationMs = 8_000L;
        mNotificationInternal.showBmobileAlerterFromSystem(request);
        mBatterySaverBannerShown = true;
        Slog.i(TAG, "Battery saver banner shown");
    }

    private static BmobileAlerterAction[] buildOtaActions(Context context) {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        Intent reboot = new Intent(ACTION_REBOOT_NOW).setPackage(context.getPackageName());
        PendingIntent rebootPi = PendingIntent.getBroadcast(context, 0, reboot, flags);
        BmobileAlerterAction rebootAction = new BmobileAlerterAction(
                context.getString(com.android.internal.R.string.bmobile_alerter_ota_reboot),
                rebootPi);
        BmobileAlerterAction laterAction = new BmobileAlerterAction(
                context.getString(com.android.internal.R.string.bmobile_alerter_ota_later),
                null);
        return new BmobileAlerterAction[]{rebootAction, laterAction};
    }
}
