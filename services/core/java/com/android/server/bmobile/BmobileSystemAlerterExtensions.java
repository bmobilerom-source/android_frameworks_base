/*
 * SPDX-FileCopyrightText: 2026 BMobile / LineageOS contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.server.bmobile;

import android.app.BmobileAlerterRequest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.hardware.usb.UsbManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.TetheringManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.telephony.ServiceState;
import android.telephony.SmsCbMessage;
import android.text.TextUtils;
import android.util.Slog;

/**
 * Tier-B system alert banners: VPN, hotspot, DND, USB debugging, CMAS, thermal, no service.
 *
 * @hide
 */
public final class BmobileSystemAlerterExtensions {

    private static final String TAG = "BmobileSystemAlerter";
    /** 50.0 °C — show thermal warning. */
    private static final int THERMAL_WARNING_TENTHS_C = 500;
    /** 45.0 °C — clear thermal warning. */
    private static final int THERMAL_CLEAR_TENTHS_C = 450;

    private final Context mContext;
    private final Handler mHandler;

    private boolean mVpnShown;
    private boolean mHotspotShown;
    private boolean mDndShown;
    private boolean mUsbDebugShown;
    private boolean mThermalShown;
    private boolean mNoServiceShown;
    private int mLastZenMode = Settings.Global.ZEN_MODE_OFF;
    private int mLastThermalTenthsC;
    private ConnectivityManager.NetworkCallback mVpnNetworkCallback;

    public BmobileSystemAlerterExtensions(Context context, Handler handler) {
        mContext = context;
        mHandler = handler;
    }

    public void start() {
        registerObservers();
        registerReceivers();
        registerVpnNetworkCallback();
        mLastZenMode = Settings.Global.getInt(mContext.getContentResolver(),
                Settings.Global.ZEN_MODE, Settings.Global.ZEN_MODE_OFF);
        evaluateVpnState();
        evaluateUsbDebugging();
    }

    private void registerObservers() {
        ContentObserver zenObserver = new ContentObserver(mHandler) {
            @Override
            public void onChange(boolean selfChange, Uri uri) {
                handleZenModeChanged();
            }
        };
        mContext.getContentResolver().registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ZEN_MODE), false, zenObserver);

        ContentObserver adbObserver = new ContentObserver(mHandler) {
            @Override
            public void onChange(boolean selfChange, Uri uri) {
                evaluateUsbDebugging();
            }
        };
        mContext.getContentResolver().registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ADB_ENABLED), false, adbObserver);

        ContentObserver vpnObserver = new ContentObserver(mHandler) {
            @Override
            public void onChange(boolean selfChange, Uri uri) {
                evaluateVpnState();
            }
        };
        mContext.getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.ALWAYS_ON_VPN_APP),
                false, vpnObserver);
    }

    private void registerVpnNetworkCallback() {
        ConnectivityManager cm = mContext.getSystemService(ConnectivityManager.class);
        if (cm == null) {
            return;
        }
        NetworkRequest request = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                .build();
        mVpnNetworkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                mHandler.post(BmobileSystemAlerterExtensions.this::evaluateVpnState);
            }

            @Override
            public void onLost(Network network) {
                mHandler.post(BmobileSystemAlerterExtensions.this::evaluateVpnState);
            }
        };
        try {
            cm.registerNetworkCallback(request, mVpnNetworkCallback, mHandler);
        } catch (RuntimeException e) {
            Slog.w(TAG, "VPN network callback registration failed", e);
        }
    }

    private void registerReceivers() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(TetheringManager.ACTION_TETHER_STATE_CHANGED);
        filter.addAction(BmobileSystemAlerterHooks.ACTION_SYSTEM_EMERGENCY_ALERT);
        filter.addAction(Intent.ACTION_SERVICE_STATE);
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(UsbManager.ACTION_USB_STATE);
        mContext.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                handleBroadcast(intent);
            }
        }, filter, null, mHandler);
    }

    private void handleBroadcast(Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        switch (intent.getAction()) {
            case TetheringManager.ACTION_TETHER_STATE_CHANGED:
                handleTetherState(intent);
                break;
            case BmobileSystemAlerterHooks.ACTION_SYSTEM_EMERGENCY_ALERT:
                handleEmergencyAlert(intent);
                break;
            case Intent.ACTION_SERVICE_STATE:
                handleServiceState(intent);
                break;
            case Intent.ACTION_BATTERY_CHANGED:
                handleThermal(intent);
                break;
            case UsbManager.ACTION_USB_STATE:
                evaluateUsbDebugging();
                break;
            default:
                break;
        }
    }

    private void handleZenModeChanged() {
        int zen = Settings.Global.getInt(mContext.getContentResolver(),
                Settings.Global.ZEN_MODE, Settings.Global.ZEN_MODE_OFF);
        if (zen != Settings.Global.ZEN_MODE_OFF && mLastZenMode == Settings.Global.ZEN_MODE_OFF) {
            showDndBanner();
        }
        if (zen == Settings.Global.ZEN_MODE_OFF) {
            mDndShown = false;
            BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_DND);
        }
        mLastZenMode = zen;
    }

    private void handleTetherState(Intent intent) {
        String[] active = intent.getStringArrayExtra(TetheringManager.EXTRA_ACTIVE_TETHER);
        boolean activeHotspot = active != null && active.length > 0;
        if (activeHotspot) {
            showHotspotBanner();
        } else if (mHotspotShown) {
            mHotspotShown = false;
            BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_HOTSPOT);
        }
    }

    private void handleEmergencyAlert(Intent intent) {
        SmsCbMessage message = intent.getParcelableExtra(
                BmobileSystemAlerterHooks.EXTRA_EMERGENCY_MESSAGE, SmsCbMessage.class);
        if (message == null) {
            return;
        }
        showCmasBanner(message);
    }

    private void evaluateVpnState() {
        if (isVpnNetworkActive()) {
            showVpnBanner();
        } else if (mVpnShown) {
            mVpnShown = false;
            BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_VPN);
        }
    }

    private boolean isVpnNetworkActive() {
        ConnectivityManager cm = mContext.getSystemService(ConnectivityManager.class);
        if (cm == null) {
            return false;
        }
        Network[] networks = cm.getAllNetworks();
        for (Network network : networks) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                return true;
            }
        }
        return false;
    }

    private void evaluateUsbDebugging() {
        boolean adb = Settings.Global.getInt(mContext.getContentResolver(),
                Settings.Global.ADB_ENABLED, 0) == 1;
        boolean usb = isUsbConnected();
        if (adb && usb) {
            showUsbDebugBanner();
        } else if (mUsbDebugShown) {
            mUsbDebugShown = false;
            BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_USB_DEBUG);
        }
    }

    private boolean isUsbConnected() {
        Intent sticky = mContext.registerReceiver(null,
                new IntentFilter(UsbManager.ACTION_USB_STATE), Context.RECEIVER_NOT_EXPORTED);
        return sticky != null && sticky.getBooleanExtra(UsbManager.USB_CONNECTED, false);
    }

    private void handleThermal(Intent intent) {
        int temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        mLastThermalTenthsC = temp;
        if (temp >= THERMAL_WARNING_TENTHS_C) {
            showThermalBanner();
        } else if (temp <= THERMAL_CLEAR_TENTHS_C && mThermalShown) {
            mThermalShown = false;
            BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_THERMAL);
        }
    }

    private void handleServiceState(Intent intent) {
        if (isAirplaneModeOn()) {
            if (mNoServiceShown) {
                mNoServiceShown = false;
                BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_NO_SERVICE);
            }
            return;
        }
        Bundle extras = intent.getExtras();
        if (extras == null) {
            return;
        }
        ServiceState state = ServiceState.newFromBundle(extras);
        if (state == null) {
            return;
        }
        int voice = state.getVoiceRegState();
        if (voice == ServiceState.STATE_OUT_OF_SERVICE
                || voice == ServiceState.STATE_POWER_OFF) {
            showNoServiceBanner();
        } else if (mNoServiceShown) {
            mNoServiceShown = false;
            BmobileSystemAlerterHooks.hide(BmobileSystemAlerterHooks.TOKEN_NO_SERVICE);
        }
    }

    private boolean isAirplaneModeOn() {
        return Settings.Global.getInt(mContext.getContentResolver(),
                Settings.Global.AIRPLANE_MODE_ON, 0) == 1;
    }

    private void showVpnBanner() {
        if (mVpnShown) {
            return;
        }
        showSystemBanner(BmobileSystemAlerterHooks.TOKEN_VPN,
                com.android.internal.R.string.bmobile_alerter_vpn_title,
                com.android.internal.R.string.bmobile_alerter_vpn_text,
                BmobileAlerterRequest.STYLE_INFO, 8_000L, false,
                Settings.ACTION_VPN_SETTINGS);
        mVpnShown = true;
        Slog.i(TAG, "VPN banner shown");
    }

    private void showHotspotBanner() {
        if (mHotspotShown) {
            return;
        }
        showSystemBanner(BmobileSystemAlerterHooks.TOKEN_HOTSPOT,
                com.android.internal.R.string.bmobile_alerter_hotspot_title,
                com.android.internal.R.string.bmobile_alerter_hotspot_text,
                BmobileAlerterRequest.STYLE_INFO, 8_000L, true,
                Settings.ACTION_TETHER_SETTINGS);
        mHotspotShown = true;
        Slog.i(TAG, "Hotspot banner shown");
    }

    private void showDndBanner() {
        if (mDndShown) {
            return;
        }
        showSystemBanner(BmobileSystemAlerterHooks.TOKEN_DND,
                com.android.internal.R.string.bmobile_alerter_dnd_title,
                com.android.internal.R.string.bmobile_alerter_dnd_text,
                BmobileAlerterRequest.STYLE_INFO, 8_000L, false,
                Settings.ACTION_ZEN_MODE_SETTINGS);
        mDndShown = true;
        Slog.i(TAG, "DND banner shown");
    }

    private void showUsbDebugBanner() {
        if (mUsbDebugShown) {
            return;
        }
        showSystemBanner(BmobileSystemAlerterHooks.TOKEN_USB_DEBUG,
                com.android.internal.R.string.bmobile_alerter_usb_debug_title,
                com.android.internal.R.string.bmobile_alerter_usb_debug_text,
                BmobileAlerterRequest.STYLE_WARNING, 10_000L, true,
                Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
        mUsbDebugShown = true;
        Slog.i(TAG, "USB debugging banner shown");
    }

    private void showCmasBanner(SmsCbMessage message) {
        BmobileAlerterRequest request = BmobileSystemAlerterHooks.baseRequest(mContext,
                BmobileSystemAlerterHooks.TOKEN_CMAS);
        request.title = mContext.getString(
                com.android.internal.R.string.bmobile_alerter_cmas_title);
        CharSequence body = message.getMessageBody();
        if (!TextUtils.isEmpty(body)) {
            request.text = body;
        } else {
            request.text = mContext.getString(
                    com.android.internal.R.string.bmobile_alerter_cmas_text);
        }
        request.style = BmobileAlerterRequest.STYLE_ERROR;
        request.durationMs = 15_000L;
        BmobileSystemAlerterHooks.show(request);
        Slog.i(TAG, "Emergency alert banner shown");
    }

    private void showThermalBanner() {
        if (mThermalShown) {
            return;
        }
        showSystemBanner(BmobileSystemAlerterHooks.TOKEN_THERMAL,
                com.android.internal.R.string.bmobile_alerter_thermal_title,
                com.android.internal.R.string.bmobile_alerter_thermal_text,
                BmobileAlerterRequest.STYLE_ERROR, 12_000L, true, null);
        mThermalShown = true;
        Slog.i(TAG, "Thermal banner shown temp=" + mLastThermalTenthsC);
    }

    private void showNoServiceBanner() {
        if (mNoServiceShown) {
            return;
        }
        showSystemBanner(BmobileSystemAlerterHooks.TOKEN_NO_SERVICE,
                com.android.internal.R.string.bmobile_alerter_no_service_title,
                com.android.internal.R.string.bmobile_alerter_no_service_text,
                BmobileAlerterRequest.STYLE_WARNING, 10_000L, true,
                Settings.ACTION_NETWORK_OPERATOR_SETTINGS);
        mNoServiceShown = true;
        Slog.i(TAG, "No service banner shown");
    }

    private void showSystemBanner(String token, int titleRes, int textRes, int style,
            long durationMs, boolean persistent, String settingsAction) {
        BmobileAlerterRequest request = BmobileSystemAlerterHooks.baseRequest(mContext, token);
        request.title = mContext.getString(titleRes);
        request.text = mContext.getString(textRes);
        request.style = style;
        request.durationMs = durationMs;
        request.persistent = persistent;
        if (settingsAction != null) {
            request.actions = new android.app.BmobileAlerterAction[]{
                    BmobileSystemAlerterHooks.settingsAction(mContext, settingsAction),
            };
        }
        BmobileSystemAlerterHooks.show(request);
    }
}
