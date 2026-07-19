/*
 * Copyright (C) 2026 BashaMobile
 *
 * Observes BMOBILE_AP_BLOCK_PROFILE_LOOPBACK and mirrors it to a Global flag
 * consumed by future netd/BPF hooks. Publishes boot-time state for debugging.
 */
package com.android.server.bmobile;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Handler;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Slog;

import com.android.server.SystemService;

/** @hide */
public class ProfileLoopbackIsolatorService extends SystemService {
    private static final String TAG = "ProfileLoopbackIsolator";
    private static final String ACTION =
            "com.bmobile.action.PROFILE_LOOPBACK_CHANGED";
    private static final String GLOBAL_FLAG = "bmobile_block_cross_user_loopback";

    private final Context mContext;

    public ProfileLoopbackIsolatorService(Context context) {
        super(context);
        mContext = context;
    }

    @Override
    public void onStart() {
        // Observer-driven; no published binder.
    }

    @Override
    public void onBootPhase(int phase) {
        if (phase != SystemService.PHASE_SYSTEM_SERVICES_READY) {
            return;
        }
        final Handler handler = new Handler(mContext.getMainLooper());
        final ContentObserver observer = new ContentObserver(handler) {
            @Override
            public void onChange(boolean selfChange, Uri uri) {
                applyCurrent();
            }
        };
        mContext.getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.BMOBILE_AP_BLOCK_PROFILE_LOOPBACK),
                false, observer, UserHandle.USER_ALL);

        final IntentFilter filter = new IntentFilter(ACTION);
        mContext.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                applyCurrent();
            }
        }, filter, Context.RECEIVER_EXPORTED);

        applyCurrent();
        Slog.i(TAG, "Started");
    }

    private void applyCurrent() {
        final boolean enabled = Settings.Secure.getInt(mContext.getContentResolver(),
                Settings.Secure.BMOBILE_AP_BLOCK_PROFILE_LOOPBACK, 0) == 1;
        Settings.Global.putInt(mContext.getContentResolver(), GLOBAL_FLAG, enabled ? 1 : 0);
        // Full cross-user lo owner-match isolation requires netd/BPF follow-up.
        // Flag is authoritative for that work and for dumpsys diagnostics.
        Slog.i(TAG, "Cross-user loopback isolation flag=" + enabled);
    }
}
