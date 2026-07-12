/*
 * Copyright (C) 2014 The NamelessRom Project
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

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.content.res.Resources;
import android.graphics.PixelFormat;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.os.Handler;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.view.TextureView;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;

import com.android.systemui.res.R;

import com.android.internal.util.epic.OnTheGoUtils;

import java.io.IOException;

/**
 * Camera underlay ("On-The-Go" / B-Mobile mode).
 *
 * Must run as a foreground service: without {@link #startForeground} Android 14+ kills the
 * {@code :onthego} process, leaving a dead notification whose Stop/Options actions never connect.
 */
public class OnTheGoService extends Service {

    private static final String TAG = "OnTheGoService";
    private static final boolean DEBUG = true;

    private static final int ONTHEGO_NOTIFICATION_ID = 81333378;
    private static final String ONTHEGO_CHANNEL_ID = "onthego_notif";

    public static final String ACTION_START = "start";
    public static final String ACTION_STOP = "stop";
    public static final String ACTION_TOGGLE_ALPHA = "toggle_alpha";
    public static final String ACTION_TOGGLE_CAMERA = "toggle_camera";
    public static final String ACTION_TOGGLE_OPTIONS = "toggle_options";
    public static final String ACTION_BROADCAST_START = "com.android.systemui.epic.onthego.START";
    public static final String ACTION_BROADCAST_STOP = "com.android.systemui.epic.onthego.STOP";
    public static final String EXTRA_ALPHA = "extra_alpha";

    private static final int CAMERA_BACK = 0;
    private static final int CAMERA_FRONT = 1;

    private static final int NOTIFICATION_STARTED = 0;
    private static final int NOTIFICATION_RESTART = 1;
    private static final int NOTIFICATION_ERROR = 2;

    private static final int PI_STOP = 1001;
    private static final int PI_OPTIONS = 1002;
    private static final int PI_RESTART = 1003;
    private static final int PI_CONTENT = 1004;

    private final Handler mHandler = new Handler();
    private final Object mRestartObject = new Object();

    private FrameLayout mOverlay;
    private Camera mCamera;
    private NotificationManager mNotificationManager;
    private boolean mReceiversRegistered;
    private boolean mOverlayActive;
    private boolean mForegroundStarted;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        logDebug("OnTheGoService onCreate");
        mNotificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        ensureNotificationChannel();
        // Promote immediately so the process is not killed before onStartCommand finishes setup.
        promoteToForeground(NOTIFICATION_STARTED);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        unregisterReceivers();
        resetViews();
        mForegroundStarted = false;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        logDebug("onStartCommand called");
        promoteToForeground(NOTIFICATION_STARTED);

        if (!OnTheGoUtils.hasCamera(this)) {
            logDebug("No camera — stopping");
            updateNotification(NOTIFICATION_ERROR);
            stopFully(/* clearEnabled= */ true);
            return START_NOT_STICKY;
        }

        final String action = intent != null ? intent.getAction() : null;
        if (action == null || action.isEmpty()) {
            // Restart after process death / sticky delivery — restore if still enabled.
            if (Settings.System.getInt(getContentResolver(),
                    Settings.System.ON_THE_GO_ENABLED, 0) == 1) {
                startOnTheGo();
            } else {
                stopFully(/* clearEnabled= */ false);
            }
            return START_STICKY;
        }

        logDebug("Action: " + action);
        if (ACTION_START.equals(action)) {
            startOnTheGo();
        } else if (ACTION_STOP.equals(action)) {
            stopFully(/* clearEnabled= */ true);
        } else if (ACTION_TOGGLE_OPTIONS.equals(action)) {
            if (!mOverlayActive) {
                startOnTheGo();
            }
            try {
                new OnTheGoDialog(this).show();
            } catch (RuntimeException e) {
                Log.e(TAG, "Failed to show OnTheGo options dialog", e);
            }
        } else {
            logDebug("Unknown action: " + action);
        }

        return START_STICKY;
    }

    private void registerReceivers() {
        if (mReceiversRegistered) {
            return;
        }
        registerReceiver(mAlphaReceiver, new IntentFilter(ACTION_TOGGLE_ALPHA),
                Context.RECEIVER_EXPORTED);
        registerReceiver(mCameraReceiver, new IntentFilter(ACTION_TOGGLE_CAMERA),
                Context.RECEIVER_EXPORTED);
        mReceiversRegistered = true;
    }

    private void unregisterReceivers() {
        if (!mReceiversRegistered) {
            return;
        }
        try {
            unregisterReceiver(mAlphaReceiver);
        } catch (Exception ignored) {
        }
        try {
            unregisterReceiver(mCameraReceiver);
        } catch (Exception ignored) {
        }
        mReceiversRegistered = false;
    }

    private final BroadcastReceiver mAlphaReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            final float intentAlpha = intent.getFloatExtra(EXTRA_ALPHA, 0.5f);
            toggleOnTheGoAlpha(intentAlpha);
        }
    };

    private final BroadcastReceiver mCameraReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            synchronized (mRestartObject) {
                final boolean restartService = Settings.System.getInt(getContentResolver(),
                        Settings.System.ON_THE_GO_SERVICE_RESTART, 0) == 1;
                if (restartService) {
                    restartOnTheGo();
                } else {
                    // Camera flip without auto-restart: tear down overlay but keep FGS + restart UI.
                    resetViews();
                    mOverlayActive = false;
                    updateNotification(NOTIFICATION_RESTART);
                }
            }
        }
    };

    private void startOnTheGo() {
        if (mOverlayActive) {
            logDebug("OnTheGo already active, refreshing notification");
            Settings.System.putInt(getContentResolver(), Settings.System.ON_THE_GO_ENABLED, 1);
            updateNotification(NOTIFICATION_STARTED);
            return;
        }

        registerReceivers();
        if (!setupViews(false)) {
            updateNotification(NOTIFICATION_ERROR);
            // Keep FGS briefly so user can tap Restart; do not clear enabled so Retry can work.
            return;
        }

        mOverlayActive = true;
        Settings.System.putInt(getContentResolver(), Settings.System.ON_THE_GO_ENABLED, 1);
        updateNotification(NOTIFICATION_STARTED);
    }

    private void stopFully(boolean clearEnabled) {
        unregisterReceivers();
        resetViews();
        mOverlayActive = false;

        if (clearEnabled) {
            Settings.System.putInt(getContentResolver(), Settings.System.ON_THE_GO_ENABLED, 0);
        }

        if (mNotificationManager != null) {
            try {
                stopForeground(Service.STOP_FOREGROUND_REMOVE);
            } catch (Exception ignored) {
            }
            mNotificationManager.cancel(ONTHEGO_NOTIFICATION_ID);
        }
        mForegroundStarted = false;
        stopSelf();
    }

    private void restartOnTheGo() {
        resetViews();
        mOverlayActive = false;
        mHandler.removeCallbacks(mRestartRunnable);
        mHandler.postDelayed(mRestartRunnable, 750);
    }

    private final Runnable mRestartRunnable = new Runnable() {
        @Override
        public void run() {
            synchronized (mRestartObject) {
                if (setupViews(true)) {
                    mOverlayActive = true;
                    updateNotification(NOTIFICATION_STARTED);
                } else {
                    updateNotification(NOTIFICATION_ERROR);
                }
            }
        }
    };

    private void toggleOnTheGoAlpha() {
        final float alpha = Settings.System.getFloat(getContentResolver(),
                Settings.System.ON_THE_GO_ALPHA, 0.5f);
        toggleOnTheGoAlpha(alpha);
    }

    private void toggleOnTheGoAlpha(float alpha) {
        Settings.System.putFloat(getContentResolver(), Settings.System.ON_THE_GO_ALPHA, alpha);
        if (mOverlay != null) {
            mOverlay.setAlpha(alpha);
        }
    }

    private void getCameraInstance(int type) throws RuntimeException, IOException {
        releaseCamera();

        if (!OnTheGoUtils.hasFrontCamera(this)) {
            mCamera = Camera.open();
            return;
        }

        switch (type) {
            default:
            case CAMERA_BACK:
                mCamera = Camera.open(0);
                break;
            case CAMERA_FRONT:
                final Camera.CameraInfo cameraInfo = new Camera.CameraInfo();
                final int cameraCount = Camera.getNumberOfCameras();
                for (int camIdx = 0; camIdx < cameraCount; camIdx++) {
                    Camera.getCameraInfo(camIdx, cameraInfo);
                    if (cameraInfo.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
                        mCamera = Camera.open(camIdx);
                        break;
                    }
                }
                if (mCamera == null) {
                    mCamera = Camera.open(0);
                }
                break;
        }
    }

    /** @return true if overlay is showing */
    private boolean setupViews(final boolean isRestarting) {
        logDebug("Setup Views, restarting: " + isRestarting);

        final int cameraType = Settings.System.getInt(getContentResolver(),
                Settings.System.ON_THE_GO_CAMERA, 0);

        try {
            getCameraInstance(cameraType);
        } catch (Exception exc) {
            logDebug("Camera open failed: " + exc.getMessage());
            releaseCamera();
            return false;
        }

        final TextureView textureView = new TextureView(this);
        textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture surfaceTexture, int i, int i2) {
                try {
                    if (mCamera != null) {
                        mCamera.setDisplayOrientation(90);
                        mCamera.setPreviewTexture(surfaceTexture);
                        mCamera.startPreview();
                    }
                } catch (IOException | RuntimeException io) {
                    logDebug("Preview failed: " + io.getMessage());
                }
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture surfaceTexture, int i, int i2) {
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture surfaceTexture) {
                releaseCamera();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture surfaceTexture) {
            }
        });

        mOverlay = new FrameLayout(this);
        mOverlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        mOverlay.addView(textureView);

        try {
            final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            final WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            params.privateFlags |= WindowManager.LayoutParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS;
            wm.addView(mOverlay, params);
        } catch (RuntimeException e) {
            logDebug("addView failed: " + e.getMessage());
            releaseCamera();
            mOverlay = null;
            return false;
        }

        toggleOnTheGoAlpha();
        return true;
    }

    private void resetViews() {
        releaseCamera();
        final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (mOverlay != null) {
            try {
                wm.removeView(mOverlay);
            } catch (RuntimeException ignored) {
            }
            mOverlay = null;
        }
    }

    private void releaseCamera() {
        if (mCamera != null) {
            try {
                mCamera.stopPreview();
            } catch (RuntimeException ignored) {
            }
            try {
                mCamera.release();
            } catch (RuntimeException ignored) {
            }
            mCamera = null;
        }
    }

    private void ensureNotificationChannel() {
        if (mNotificationManager == null) {
            return;
        }
        final NotificationChannel channel = new NotificationChannel(
                ONTHEGO_CHANNEL_ID,
                getResources().getString(R.string.onthego_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setShowBadge(false);
        channel.setSound(null, null);
        mNotificationManager.createNotificationChannel(channel);
    }

    private void promoteToForeground(int type) {
        final Notification notification = buildNotification(type);
        try {
            startForeground(ONTHEGO_NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED);
        } catch (Throwable t) {
            // Older / alternate builds may not accept the type argument.
            logDebug("startForeground(typed) failed, falling back: " + t.getMessage());
            startForeground(ONTHEGO_NOTIFICATION_ID, notification);
        }
        mForegroundStarted = true;
    }

    private void updateNotification(int type) {
        if (!mForegroundStarted) {
            promoteToForeground(type);
            return;
        }
        if (mNotificationManager != null) {
            mNotificationManager.notify(ONTHEGO_NOTIFICATION_ID, buildNotification(type));
        }
    }

    private Notification buildNotification(final int type) {
        final Resources r = getResources();
        final boolean restartUi = type == NOTIFICATION_RESTART || type == NOTIFICATION_ERROR;

        final Notification.Builder builder = new Notification.Builder(this, ONTHEGO_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_lock_onthego)
                .setContentTitle(r.getString(
                        type == NOTIFICATION_RESTART ? R.string.onthego_notif_camera_changed
                                : type == NOTIFICATION_ERROR ? R.string.onthego_notif_error
                                        : R.string.onthego_notif_title))
                .setContentText(r.getString(
                        type == NOTIFICATION_RESTART ? R.string.onthego_notif_camera_changed
                                : type == NOTIFICATION_ERROR ? R.string.onthego_notif_error
                                        : R.string.onthego_notif_ticker))
                .setOngoing(!restartUi)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);

        final ComponentName cn = new ComponentName(this, OnTheGoService.class);

        if (restartUi) {
            final Intent startIntent = new Intent().setComponent(cn).setAction(ACTION_START);
            final PendingIntent startPendIntent = PendingIntent.getService(this, PI_RESTART,
                    startIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            builder.addAction(0, r.getString(R.string.onthego_notif_restart), startPendIntent);
            builder.setContentIntent(startPendIntent);
        } else {
            final Intent stopIntent = new Intent().setComponent(cn).setAction(ACTION_STOP);
            final PendingIntent stopPendIntent = PendingIntent.getService(this, PI_STOP, stopIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            final Intent optionsIntent = new Intent().setComponent(cn)
                    .setAction(ACTION_TOGGLE_OPTIONS);
            final PendingIntent optionsPendIntent = PendingIntent.getService(this, PI_OPTIONS,
                    optionsIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            final Intent settingsIntent = new Intent(Intent.ACTION_MAIN)
                    .setClassName("com.android.settings",
                            "com.android.settings.Settings$OnTheGoModeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            final PendingIntent contentIntent = PendingIntent.getActivity(this, PI_CONTENT,
                    settingsIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            builder.setContentIntent(contentIntent)
                    .addAction(0, r.getString(R.string.onthego_notif_stop), stopPendIntent)
                    .addAction(0, r.getString(R.string.onthego_notif_options), optionsPendIntent);
        }

        return builder.build();
    }

    private void logDebug(String msg) {
        if (DEBUG) {
            Log.e(TAG, msg);
        }
    }
}
