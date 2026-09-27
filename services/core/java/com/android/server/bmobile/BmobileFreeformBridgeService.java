/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package com.android.server.bmobile;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.UserHandle;

import com.android.internal.util.bmobile.BmobileFreeformLaunchHelper;
import com.android.internal.util.bmobile.BmobilePopUpConstants;
import com.android.server.SystemService;

/**
 * Avium {@code START_MINI_WINDOW} compatibility → LMO {@code START_FREEFORM}.
 *
 * @hide
 */
public final class BmobileFreeformBridgeService extends SystemService {

    private final BroadcastReceiver mMiniWindowReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            BmobileFreeformLaunchHelper.handleStartMiniWindowIntent(context, intent);
        }
    };

    public BmobileFreeformBridgeService(Context context) {
        super(context);
    }

    @Override
    public void onStart() {
        // noop
    }

    @Override
    public void onBootPhase(int phase) {
        if (phase != PHASE_SYSTEM_SERVICES_READY) {
            return;
        }
        final IntentFilter filter = new IntentFilter(BmobilePopUpConstants.ACTION_START_MINI_WINDOW);
        getContext().registerReceiverAsUser(
                mMiniWindowReceiver, UserHandle.ALL, filter, null, null);
    }
}
