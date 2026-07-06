/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 */
package com.android.server.wm;

import static android.app.WindowConfiguration.WINDOWING_MODE_FREEFORM;

import android.app.ActivityManager;
import android.app.ActivityTaskManager;
import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Slog;

import com.android.internal.app.IWorkingSpaceCallback;
import com.android.internal.app.IWorkingSpaceService;
import com.android.server.UiThread;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class WorkingSpaceService extends IWorkingSpaceService.Stub {

    private static final String TAG = "WorkingSpaceService";
    private static final boolean DEBUG = false;

    private static WorkingSpaceService sInstance;

    private final Context mContext;
    private final CopyOnWriteArrayList<IWorkingSpaceCallback> mCallbacks = new CopyOnWriteArrayList<>();
    private final FocusListManager mFocusListManager;
    private final SessionStateDispatcher mSessionStateDispatcher;
    private final FocusPackageHandler mFocusPackageHandler;

    private final HandlerThread mBgThread = new HandlerThread("WorkingSpaceBg");
    private final Handler mBgHandler;

    private String mCurrentPackage;
    private boolean mSessionActive;
    private Runnable mPendingBoost;
    private final ContentObserver mFocusModeObserver;

    private WorkingSpaceService(Context context) {
        mContext = context;
        mFocusListManager = FocusListManager.getInstance(context);
        mSessionStateDispatcher = new SessionStateDispatcher(context, mCallbacks);

        mBgThread.start();
        mBgHandler = new Handler(mBgThread.getLooper());

        mFocusModeObserver = new ContentObserver(mBgHandler) {
            @Override
            public void onChange(boolean selfChange) {
                onFocusModeSettingChanged();
            }
        };
        mContext.getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor("workingspace_focus_mode_active"),
                false, mFocusModeObserver, UserHandle.USER_ALL);

        mFocusPackageHandler = new FocusPackageHandler(context, mFocusListManager, mBgHandler);
        mFocusPackageHandler.registerPackageReceiver();

        mFocusListManager.registerFocusListObserver(mBgHandler);
        mFocusListManager.addListener(() -> mBgHandler.post(() -> {
            if (mCurrentPackage != null && mFocusListManager.isListed(mCurrentPackage)) {
                boolean inPerfMode = mFocusListManager.isListedInPerfMode(mCurrentPackage);
                mSessionStateDispatcher.boostPerf(inPerfMode);
            }
        }));
    }

    public static void systemReady(Context context) {
        if (sInstance == null) {
            sInstance = new WorkingSpaceService(context);
            ServiceManager.addService("working_space", sInstance);
            Slog.i(TAG, "WorkingSpaceService initialized");
        }
    }

    public static WorkingSpaceService get() {
        return sInstance;
    }

    private void startSession(String packageName) {
        if (packageName == null) {
            return;
        }

        mBgHandler.post(() -> {
            if (mPendingBoost != null) {
                mBgHandler.removeCallbacks(mPendingBoost);
            }

            if (mFocusListManager.isListedInPerfMode(packageName)) {
                mPendingBoost = () -> mSessionStateDispatcher.boostPerf(true);
                mBgHandler.postDelayed(mPendingBoost, 500);
            }

            UiThread.getHandler().post(
                    () -> mSessionStateDispatcher.dispatchSessionState(true, packageName));
        });
    }

    private void stopSession() {
        mBgHandler.post(() -> {
            if (mPendingBoost != null) {
                mBgHandler.removeCallbacks(mPendingBoost);
                mPendingBoost = null;
            }
            UiThread.getHandler().post(
                    () -> mSessionStateDispatcher.dispatchSessionState(false, null));
            mSessionStateDispatcher.boostPerf(false);
        });
    }

    public void onAppFocusChanged(ActivityRecord record, Task task) {
        if (record == null || record.packageName == null) {
            return;
        }

        String packageName = record.packageName;

        mBgHandler.post(() -> {
            if (task != null && task.getWindowingMode() == WINDOWING_MODE_FREEFORM
                    && mCurrentPackage != null && mCurrentPackage.equals(packageName)) {
                if (DEBUG) {
                    Slog.d(TAG, "Freeform focus on active session app, ignoring.");
                }
                return;
            }

            boolean focusMode = mSessionStateDispatcher.isFocusModeActive();
            boolean isListed = mFocusListManager.isListed(packageName);
            boolean shouldBeActive = focusMode || isListed;

            if (shouldBeActive) {
                if (!mSessionActive || !packageName.equals(mCurrentPackage)) {
                    if (mSessionActive) {
                        stopSession();
                    }
                    mCurrentPackage = packageName;
                    mSessionActive = true;
                    startSession(packageName);
                }
            } else if (mSessionActive && !focusMode) {
                mCurrentPackage = null;
                mSessionActive = false;
                stopSession();
            }
        });
    }

    public void removeTask(Task task, String reason) {
        if (task == null) {
            return;
        }

        mBgHandler.post(() -> {
            ActivityRecord top = task.getTopMostActivity();

            if (mCurrentPackage != null && top != null
                    && mCurrentPackage.equals(top.packageName)) {
                if (DEBUG) {
                    Slog.d(TAG, "removeTask: clearing active session " + mCurrentPackage);
                }
                mCurrentPackage = null;
                mSessionActive = false;
                stopSession();
            }
        });
    }

    public void onKeyguardChanged(boolean showing) {
        mBgHandler.post(() -> {
            if (!mSessionActive && !mSessionStateDispatcher.isFocusModeActive()) {
                return;
            }

            if (showing) {
                stopSession();
            } else if (mCurrentPackage != null) {
                startSession(mCurrentPackage);
            } else if (mSessionStateDispatcher.isFocusModeActive()) {
                onFocusModeSettingChanged();
            }
        });
    }

    private void onFocusModeSettingChanged() {
        boolean focusMode = mSessionStateDispatcher.isFocusModeActive();
        if (focusMode) {
            String topPackage = getTopPackageName();
            String sessionPackage = topPackage != null ? topPackage : "focus";
            if (!mSessionActive || !sessionPackage.equals(mCurrentPackage)) {
                if (mSessionActive) {
                    stopSession();
                }
                mCurrentPackage = sessionPackage;
                mSessionActive = true;
                startSession(sessionPackage);
            }
            return;
        }
        if (mSessionActive && (mCurrentPackage == null
                || "focus".equals(mCurrentPackage)
                || !mFocusListManager.isListed(mCurrentPackage))) {
            mCurrentPackage = null;
            mSessionActive = false;
            stopSession();
        }
    }

    private String getTopPackageName() {
        try {
            List<ActivityManager.RunningTaskInfo> tasks = ActivityTaskManager.getService()
                    .getTasks(1, false, false, 0);
            if (tasks != null && !tasks.isEmpty()
                    && tasks.get(0).topActivity != null) {
                return tasks.get(0).topActivity.getPackageName();
            }
        } catch (RemoteException e) {
            Slog.w(TAG, "Failed to read top task", e);
        }
        return null;
    }

    @Override
    public void registerCallback(IWorkingSpaceCallback callback) {
        if (callback == null || mCallbacks.contains(callback)) {
            return;
        }

        mCallbacks.add(callback);

        try {
            IBinder binder = callback.asBinder();
            binder.linkToDeath(() -> {
                mCallbacks.remove(callback);
                if (DEBUG) {
                    Slog.d(TAG, "Callback died, removed");
                }
            }, 0);
        } catch (RemoteException e) {
            mCallbacks.remove(callback);
        }
    }

    @Override
    public void unregisterCallback(IWorkingSpaceCallback callback) {
        mCallbacks.remove(callback);
    }
}
