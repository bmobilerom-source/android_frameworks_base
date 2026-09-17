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
import android.hardware.display.DisplayManager;
import android.hardware.display.WifiDisplayStatus;
import android.hardware.usb.UsbManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.PowerManager;
import android.os.UpdateEngine;
import android.os.UpdateEngineCallback;
import android.os.storage.StorageManager;
import android.provider.Settings;
import android.util.Slog;

import com.android.server.SystemService;

/**
 * Shows trusted system-wide BMobile alert banners for core system events (OTA, battery, USB,
 * storage, casting, etc.).
 *
 * @hide
 */
public final class BmobileSystemAlerterService extends SystemService {

    private static final String TAG = "BmobileSystemAlerter";
    private static final String ACTION_REBOOT_NOW = "com.bmobile.action.SYSTEM_ALERTER_REBOOT_NOW";
    private static final String TOKEN_BATTERY_SAVER = "system:battery-saver";
    private static final long SYSTEMUI_READY_DELAY_MS = 8_000L;

    private final Handler mHandler;
    private UpdateEngine mUpdateEngine;
    private UpdateEngineCallback mUpdateEngineCallback;

    private int mLastOtaStatus = UpdateEngine.UpdateStatusConstants.IDLE;
    private boolean mOtaAvailableShown;
    private boolean mOtaDownloadingShown;
    private boolean mOtaFinalizingShown;
    private boolean mOtaRebootShown;
    private boolean mBatterySaverShown;
    private boolean mBatteryLowShown;
    private boolean mChargingShown;
    private boolean mFullyChargedShown;
    private boolean mUsbShown;
    private boolean mStorageLowShown;
    private boolean mCastShown;
    private int mLastBatterySaver;
    private int mLastBatteryStatus = BatteryManager.BATTERY_STATUS_UNKNOWN;
    private int mLastBatteryPlugged = 0;
    private BmobileSystemAlerterExtensions mExtensions;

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
            registerRebootReceiver();
            registerBatterySaverObserver();
            registerSystemBroadcasts();
            registerOtaObserver();
            mExtensions = new BmobileSystemAlerterExtensions(getContext(), mHandler);
            mExtensions.start();
            mHandler.postDelayed(this::refreshOtaStatus, SYSTEMUI_READY_DELAY_MS);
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
                    mBatterySaverShown = false;
                }
                mLastBatterySaver = enabled;
            }
        };
        getContext().getContentResolver().registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.LOW_POWER_MODE),
                false, observer);
    }

    private void registerSystemBroadcasts() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_BATTERY_LOW);
        filter.addAction(Intent.ACTION_BATTERY_OKAY);
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(UsbManager.ACTION_USB_STATE);
        filter.addAction(Intent.ACTION_DEVICE_STORAGE_LOW);
        filter.addAction(Intent.ACTION_DEVICE_STORAGE_OK);
        filter.addAction(DisplayManager.ACTION_WIFI_DISPLAY_STATUS_CHANGED);
        getContext().registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                handleSystemBroadcast(intent);
            }
        }, filter, null, mHandler);
    }

    private void handleSystemBroadcast(Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        switch (intent.getAction()) {
            case Intent.ACTION_BATTERY_LOW:
                showBatteryLowBanner();
                break;
            case Intent.ACTION_BATTERY_OKAY:
                mBatteryLowShown = false;
                BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_BATTERY_LOW);
                break;
            case Intent.ACTION_POWER_CONNECTED:
                showChargingBanner();
                mFullyChargedShown = false;
                break;
            case Intent.ACTION_POWER_DISCONNECTED:
                mChargingShown = false;
                mFullyChargedShown = false;
                BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_CHARGING);
                BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_FULLY_CHARGED);
                break;
            case Intent.ACTION_BATTERY_CHANGED:
                handleBatteryChanged(intent);
                break;
            case UsbManager.ACTION_USB_STATE:
                handleUsbState(intent);
                break;
            case Intent.ACTION_DEVICE_STORAGE_LOW:
                showStorageLowBanner();
                break;
            case Intent.ACTION_DEVICE_STORAGE_OK:
                mStorageLowShown = false;
                BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_STORAGE_LOW);
                break;
            case DisplayManager.ACTION_WIFI_DISPLAY_STATUS_CHANGED:
                handleWifiDisplayStatus(intent);
                break;
            default:
                break;
        }
    }

    private void handleBatteryChanged(Intent intent) {
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS,
                BatteryManager.BATTERY_STATUS_UNKNOWN);
        int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
        mLastBatteryStatus = status;
        mLastBatteryPlugged = plugged;
        if (plugged != 0 && status == BatteryManager.BATTERY_STATUS_FULL && level >= 100) {
            showFullyChargedBanner();
        }
    }

    private void handleUsbState(Intent intent) {
        boolean connected = intent.getBooleanExtra(UsbManager.USB_CONNECTED, false);
        if (connected) {
            showUsbConnectedBanner();
        } else {
            mUsbShown = false;
            BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_USB);
        }
    }

    private void handleWifiDisplayStatus(Intent intent) {
        WifiDisplayStatus status = intent.getParcelableExtra(
                DisplayManager.EXTRA_WIFI_DISPLAY_STATUS, WifiDisplayStatus.class);
        if (status == null) {
            return;
        }
        if (status.getActiveDisplayState() == WifiDisplayStatus.DISPLAY_STATE_CONNECTED) {
            showCastBanner();
        } else if (mCastShown) {
            mCastShown = false;
            BmobileSystemAlerterHooks.hideScreenCasting(getContext());
        }
    }

    private void registerOtaObserver() {
        mUpdateEngine = new UpdateEngine();
        mUpdateEngineCallback = new UpdateEngineCallback() {
            @Override
            public void onStatusUpdate(int status, float percent) {
                mHandler.post(() -> handleOtaStatusUpdate(status, percent));
            }

            @Override
            public void onPayloadApplicationComplete(int errorCode) {
            }
        };
        mUpdateEngine.bind(mUpdateEngineCallback, mHandler);
    }

    private void refreshOtaStatus() {
        if (mUpdateEngine == null) {
            return;
        }
        UpdateEngine engine = new UpdateEngine();
        engine.bind(new UpdateEngineCallback() {
            @Override
            public void onStatusUpdate(int status, float percent) {
                mHandler.post(() -> handleOtaStatusUpdate(status, percent));
                engine.unbind();
            }

            @Override
            public void onPayloadApplicationComplete(int errorCode) {
                engine.unbind();
            }
        }, mHandler);
    }

    private void handleOtaStatusUpdate(int status, float percent) {
        if (status == UpdateEngine.UpdateStatusConstants.IDLE) {
            resetOtaState();
            return;
        }
        if (status != mLastOtaStatus) {
            mLastOtaStatus = status;
            switch (status) {
                case UpdateEngine.UpdateStatusConstants.UPDATE_AVAILABLE:
                    showOtaAvailableBanner();
                    break;
                case UpdateEngine.UpdateStatusConstants.DOWNLOADING:
                    showOtaDownloadingBanner(percent);
                    break;
                case UpdateEngine.UpdateStatusConstants.VERIFYING:
                case UpdateEngine.UpdateStatusConstants.FINALIZING:
                    showOtaFinalizingBanner();
                    break;
                case UpdateEngine.UpdateStatusConstants.UPDATED_NEED_REBOOT:
                    showOtaRebootBanner();
                    break;
                default:
                    break;
            }
        }
    }

    private void resetOtaState() {
        mLastOtaStatus = UpdateEngine.UpdateStatusConstants.IDLE;
        mOtaAvailableShown = false;
        mOtaDownloadingShown = false;
        mOtaFinalizingShown = false;
        mOtaRebootShown = false;
        BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_OTA_AVAILABLE);
        BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_OTA_DOWNLOADING);
        BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_OTA_FINALIZING);
        BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_OTA_REBOOT);
    }

    private void showOtaAvailableBanner() {
        if (mOtaAvailableShown) {
            return;
        }
        Context context = getContext();
        BmobileAlerterRequest request = BmobileSystemAlerterHooks.baseRequest(context,
                BmobileSystemAlerterHooks.TOKEN_OTA_AVAILABLE);
        request.title = context.getString(
                com.android.internal.R.string.bmobile_alerter_ota_available_title);
        request.text = context.getString(
                com.android.internal.R.string.bmobile_alerter_ota_available_text);
        request.style = BmobileAlerterRequest.STYLE_INFO;
        request.durationMs = 10_000L;
        request.actions = new BmobileAlerterAction[]{
                BmobileSystemAlerterHooks.settingsAction(context,
                        Settings.ACTION_SYSTEM_UPDATE_SETTINGS),
        };
        BmobileSystemAlerterHooks.show(request);
        mOtaAvailableShown = true;
        Slog.i(TAG, "OTA available banner shown");
    }

    private void showOtaDownloadingBanner(float percent) {
        if (mOtaDownloadingShown) {
            return;
        }
        Context context = getContext();
        BmobileAlerterRequest request = BmobileSystemAlerterHooks.baseRequest(context,
                BmobileSystemAlerterHooks.TOKEN_OTA_DOWNLOADING);
        request.title = context.getString(
                com.android.internal.R.string.bmobile_alerter_ota_downloading_title);
        request.text = context.getString(
                com.android.internal.R.string.bmobile_alerter_ota_downloading_text,
                Math.round(percent * 100f));
        request.style = BmobileAlerterRequest.STYLE_INFO;
        request.persistent = true;
        request.durationMs = BmobileAlerterRequest.MAX_SYSTEM_DURATION_MS;
        BmobileSystemAlerterHooks.show(request);
        mOtaDownloadingShown = true;
        Slog.i(TAG, "OTA downloading banner shown");
    }

    private void showOtaFinalizingBanner() {
        if (mOtaFinalizingShown) {
            return;
        }
        Context context = getContext();
        BmobileAlerterRequest request = BmobileSystemAlerterHooks.baseRequest(context,
                BmobileSystemAlerterHooks.TOKEN_OTA_FINALIZING);
        request.title = context.getString(
                com.android.internal.R.string.bmobile_alerter_ota_finalizing_title);
        request.text = context.getString(
                com.android.internal.R.string.bmobile_alerter_ota_finalizing_text);
        request.style = BmobileAlerterRequest.STYLE_INFO;
        request.persistent = true;
        request.durationMs = BmobileAlerterRequest.MAX_SYSTEM_DURATION_MS;
        BmobileSystemAlerterHooks.show(request);
        mOtaFinalizingShown = true;
        Slog.i(TAG, "OTA finalizing banner shown");
    }

    private void showOtaRebootBanner() {
        if (mOtaRebootShown) {
            return;
        }
        Context context = getContext();
        BmobileAlerterRequest request = BmobileSystemAlerterHooks.baseRequest(context,
                BmobileSystemAlerterHooks.TOKEN_OTA_REBOOT);
        request.title = context.getString(com.android.internal.R.string.bmobile_alerter_ota_title);
        request.text = context.getString(com.android.internal.R.string.bmobile_alerter_ota_text);
        request.style = BmobileAlerterRequest.STYLE_INFO;
        request.persistent = true;
        request.durationMs = BmobileAlerterRequest.MAX_SYSTEM_DURATION_MS;
        request.actions = buildOtaRebootActions(context);
        BmobileSystemAlerterHooks.show(request);
        mOtaRebootShown = true;
        Slog.i(TAG, "OTA reboot banner shown");
    }

    private void showBatterySaverBanner() {
        if (mBatterySaverShown) {
            return;
        }
        Context context = getContext();
        BmobileAlerterRequest request = BmobileSystemAlerterHooks.baseRequest(context,
                TOKEN_BATTERY_SAVER);
        request.title = context.getString(
                com.android.internal.R.string.bmobile_alerter_battery_saver_title);
        request.text = context.getString(
                com.android.internal.R.string.bmobile_alerter_battery_saver_text);
        request.style = BmobileAlerterRequest.STYLE_WARNING;
        request.durationMs = 8_000L;
        BmobileSystemAlerterHooks.show(request);
        mBatterySaverShown = true;
        Slog.i(TAG, "Battery saver banner shown");
    }

    private void showBatteryLowBanner() {
        if (mBatteryLowShown) {
            return;
        }
        Context context = getContext();
        BmobileAlerterRequest request = BmobileSystemAlerterHooks.baseRequest(context,
                BmobileSystemAlerterHooks.TOKEN_BATTERY_LOW);
        request.title = context.getString(
                com.android.internal.R.string.bmobile_alerter_battery_low_title);
        request.text = context.getString(
                com.android.internal.R.string.bmobile_alerter_battery_low_text);
        request.style = BmobileAlerterRequest.STYLE_WARNING;
        request.persistent = true;
        request.durationMs = BmobileAlerterRequest.MAX_SYSTEM_DURATION_MS;
        BmobileSystemAlerterHooks.show(request);
        mBatteryLowShown = true;
        Slog.i(TAG, "Battery low banner shown");
    }

    private void showChargingBanner() {
        if (mChargingShown) {
            return;
        }
        Context context = getContext();
        BmobileAlerterRequest request = BmobileSystemAlerterHooks.baseRequest(context,
                BmobileSystemAlerterHooks.TOKEN_CHARGING);
        request.title = context.getString(
                com.android.internal.R.string.bmobile_alerter_charging_title);
        request.text = context.getString(
                com.android.internal.R.string.bmobile_alerter_charging_text);
        request.style = BmobileAlerterRequest.STYLE_SUCCESS;
        request.durationMs = 5_000L;
        BmobileSystemAlerterHooks.show(request);
        mChargingShown = true;
        Slog.i(TAG, "Charging banner shown");
    }

    private void showFullyChargedBanner() {
        if (mFullyChargedShown || mLastBatteryPlugged == 0) {
            return;
        }
        Context context = getContext();
        BmobileAlerterRequest request = BmobileSystemAlerterHooks.baseRequest(context,
                BmobileSystemAlerterHooks.TOKEN_FULLY_CHARGED);
        request.title = context.getString(
                com.android.internal.R.string.bmobile_alerter_fully_charged_title);
        request.text = context.getString(
                com.android.internal.R.string.bmobile_alerter_fully_charged_text);
        request.style = BmobileAlerterRequest.STYLE_SUCCESS;
        request.durationMs = 6_000L;
        BmobileSystemAlerterHooks.show(request);
        mFullyChargedShown = true;
        Slog.i(TAG, "Fully charged banner shown");
    }

    private void showUsbConnectedBanner() {
        if (mUsbShown) {
            return;
        }
        Context context = getContext();
        BmobileAlerterRequest request = BmobileSystemAlerterHooks.baseRequest(context,
                BmobileSystemAlerterHooks.TOKEN_USB);
        request.title = context.getString(com.android.internal.R.string.bmobile_alerter_usb_title);
        request.text = context.getString(com.android.internal.R.string.bmobile_alerter_usb_text);
        request.style = BmobileAlerterRequest.STYLE_INFO;
        request.durationMs = 6_000L;
        BmobileSystemAlerterHooks.show(request);
        mUsbShown = true;
        Slog.i(TAG, "USB connected banner shown");
    }

    private void showStorageLowBanner() {
        if (mStorageLowShown) {
            return;
        }
        Context context = getContext();
        BmobileAlerterRequest request = BmobileSystemAlerterHooks.baseRequest(context,
                BmobileSystemAlerterHooks.TOKEN_STORAGE_LOW);
        request.title = context.getString(
                com.android.internal.R.string.bmobile_alerter_storage_low_title);
        request.text = context.getString(
                com.android.internal.R.string.bmobile_alerter_storage_low_text);
        request.style = BmobileAlerterRequest.STYLE_WARNING;
        request.persistent = true;
        request.durationMs = BmobileAlerterRequest.MAX_SYSTEM_DURATION_MS;
        request.actions = new BmobileAlerterAction[]{
                BmobileSystemAlerterHooks.settingsAction(context,
                        StorageManager.ACTION_MANAGE_STORAGE),
        };
        BmobileSystemAlerterHooks.show(request);
        mStorageLowShown = true;
        Slog.i(TAG, "Storage low banner shown");
    }

    private void showCastBanner() {
        if (mCastShown) {
            return;
        }
        BmobileSystemAlerterHooks.showScreenCasting(getContext());
        mCastShown = true;
        Slog.i(TAG, "Screen cast banner shown");
    }

    private static BmobileAlerterAction[] buildOtaRebootActions(Context context) {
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
