/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 */
package com.android.server.wm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.widget.Toast;

import com.android.server.UiThread;

class FocusPackageHandler {

    private final Context mContext;
    private final PackageManager mPackageManager;
    private final FocusListManager mFocusListManager;
    private final Handler mBgHandler;

    FocusPackageHandler(Context context, FocusListManager manager, Handler bgHandler) {
        mContext = context;
        mPackageManager = context.getPackageManager();
        mFocusListManager = manager;
        mBgHandler = bgHandler;
    }

    void registerPackageReceiver() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED);
        filter.addDataScheme("package");

        mContext.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                final String pkg = intent.getData() != null
                        ? intent.getData().getSchemeSpecificPart() : null;
                if (pkg == null) {
                    return;
                }

                mBgHandler.post(() -> {
                    String action = intent.getAction();
                    if (Intent.ACTION_PACKAGE_ADDED.equals(action)) {
                        if (isGame(pkg)) {
                            String label = getAppLabel(pkg);
                            mFocusListManager.addListedApp(pkg);
                            UiThread.getHandler().post(
                                    () -> showAddedToast(label));
                        }
                    } else if (Intent.ACTION_PACKAGE_FULLY_REMOVED.equals(action)) {
                        mFocusListManager.removeListedApp(pkg);
                    }
                });
            }
        }, filter);
    }

    private boolean isGame(String pkg) {
        try {
            ApplicationInfo info = mPackageManager.getApplicationInfo(
                    pkg, PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA));
            return info.category == ApplicationInfo.CATEGORY_GAME;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private String getAppLabel(String pkg) {
        try {
            return mPackageManager
                    .getApplicationLabel(mPackageManager.getApplicationInfo(
                            pkg, PackageManager.ApplicationInfoFlags.of(0)))
                    .toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private void showAddedToast(String appLabel) {
        Toast.makeText(mContext,
                "Added " + appLabel + " to Working Space", Toast.LENGTH_LONG).show();
    }
}
