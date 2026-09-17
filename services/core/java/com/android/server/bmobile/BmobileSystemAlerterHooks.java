/*
 * SPDX-FileCopyrightText: 2026 BMobile / LineageOS contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.server.bmobile;

import android.app.BmobileAlerterAction;
import android.app.BmobileAlerterRequest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.text.TextUtils;

import com.android.server.LocalServices;
import com.android.server.notification.NotificationManagerInternal;

/**
 * Entry points for trusted system_server components to show BMobile alert banners.
 *
 * @hide
 */
public final class BmobileSystemAlerterHooks {

    static final String PKG_ANDROID = "android";

    static final String TOKEN_OTA_AVAILABLE = "system:ota-available";
    static final String TOKEN_OTA_DOWNLOADING = "system:ota-downloading";
    static final String TOKEN_OTA_FINALIZING = "system:ota-finalizing";
    static final String TOKEN_OTA_REBOOT = "system:ota-reboot";
    static final String TOKEN_BATTERY_LOW = "system:battery-low";
    static final String TOKEN_CHARGING = "system:charging";
    static final String TOKEN_FULLY_CHARGED = "system:fully-charged";
    static final String TOKEN_USB = "system:usb-connected";
    static final String TOKEN_STORAGE_LOW = "system:storage-low";
    static final String TOKEN_DATA_USAGE = "system:data-usage-warning";
    static final String TOKEN_CAST = "system:screen-cast";
    static final String TOKEN_VPN = "system:vpn";
    static final String TOKEN_HOTSPOT = "system:hotspot";
    static final String TOKEN_DND = "system:dnd";
    static final String TOKEN_USB_DEBUG = "system:usb-debug";
    static final String TOKEN_CMAS = "system:cmas";
    static final String TOKEN_THERMAL = "system:thermal";
    static final String TOKEN_NO_SERVICE = "system:no-service";

    /** Explicit broadcast from CellBroadcastHandler for emergency alerts. */
    public static final String ACTION_SYSTEM_EMERGENCY_ALERT =
            "com.bmobile.action.SYSTEM_EMERGENCY_ALERT";
    public static final String EXTRA_EMERGENCY_MESSAGE = "message";

    private BmobileSystemAlerterHooks() {
    }

    public static void show(BmobileAlerterRequest request) {
        if (request == null || !request.hasVisibleContent()) {
            return;
        }
        NotificationManagerInternal notificationInternal =
                LocalServices.getService(NotificationManagerInternal.class);
        if (notificationInternal != null) {
            notificationInternal.showBmobileAlerterFromSystem(request);
        }
    }

    public static void hide(String token) {
        if (TextUtils.isEmpty(token)) {
            return;
        }
        NotificationManagerInternal notificationInternal =
                LocalServices.getService(NotificationManagerInternal.class);
        if (notificationInternal != null) {
            notificationInternal.hideBmobileAlerterFromSystem(PKG_ANDROID, token);
        }
    }

    public static void showDataUsageWarning(Context context, CharSequence title,
            CharSequence body, PendingIntent viewIntent) {
        BmobileAlerterRequest request = baseRequest(context, TOKEN_DATA_USAGE);
        request.title = title;
        request.text = body;
        request.style = BmobileAlerterRequest.STYLE_WARNING;
        request.durationMs = 10_000L;
        if (viewIntent != null) {
            request.actions = new BmobileAlerterAction[]{
                    new BmobileAlerterAction(
                            context.getString(
                                    com.android.internal.R.string.bmobile_alerter_view_details),
                            viewIntent),
            };
        }
        show(request);
    }

    public static void showScreenCasting(Context context) {
        BmobileAlerterRequest request = baseRequest(context, TOKEN_CAST);
        request.title = context.getString(com.android.internal.R.string.bmobile_alerter_cast_title);
        request.text = context.getString(com.android.internal.R.string.bmobile_alerter_cast_text);
        request.style = BmobileAlerterRequest.STYLE_INFO;
        request.persistent = true;
        request.durationMs = BmobileAlerterRequest.MAX_SYSTEM_DURATION_MS;
        show(request);
    }

    public static void hideScreenCasting(Context context) {
        hide(TOKEN_CAST);
    }

    static BmobileAlerterRequest baseRequest(Context context, String token) {
        BmobileAlerterRequest request = new BmobileAlerterRequest();
        request.packageName = PKG_ANDROID;
        request.token = token;
        return request;
    }

    static BmobileAlerterAction settingsAction(Context context, String action) {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        Intent intent = new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pendingIntent = PendingIntent.getActivity(context, action.hashCode(),
                intent, flags);
        return new BmobileAlerterAction(
                context.getString(com.android.internal.R.string.bmobile_alerter_open_settings),
                pendingIntent);
    }
}
