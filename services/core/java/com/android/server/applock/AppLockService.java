/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.server.applock;

import static android.content.Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS;
import static android.content.Intent.FLAG_ACTIVITY_NEW_TASK;

import android.Manifest;
import android.annotation.EnforcePermission;
import android.annotation.NonNull;
import android.annotation.UserIdInt;
import android.app.ActivityManager;
import android.app.TaskStackListener;
import android.app.ActivityOptions;
import android.app.applock.AppLockCustomApp;
import android.app.applock.AppLockManager;
import android.app.applock.IAppLockService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.UserInfo;
import android.os.PermissionEnforcer;
import android.os.SystemClock;
import android.os.UserHandle;
import android.text.TextUtils;
import android.util.ArrayMap;
import android.util.Slog;
import android.util.SparseArray;

import java.util.ArrayList;
import java.util.List;

import com.android.internal.annotations.GuardedBy;
import com.android.server.LocalServices;
import com.android.server.SystemService;
import com.android.server.pm.UserManagerInternal;
import com.android.server.wm.ActivityInterceptorCallback;
import com.android.server.wm.ActivityTaskManagerInternal;

/** System service for private page lock. */
public class AppLockService extends IAppLockService.Stub {
    private static final String TAG = "AppLockService";

    public static final String ACTION_APP_LOCK_CHALLENGE = AppLockManager.ACTION_APP_LOCK_CHALLENGE;
    public static final String EXTRA_PAGE_ID = AppLockManager.EXTRA_PAGE_ID;
    public static final String EXTRA_ORIGINAL_INTENT = AppLockManager.EXTRA_ORIGINAL_INTENT;

    private static final long DEFAULT_SESSION_DURATION_MS = 30_000L;
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long RATE_LIMIT_WINDOW_MS = 30_000L;

    private static final ComponentName GATE_ACTIVITY = new ComponentName("com.android.systemui",
            "com.android.systemui.applock.AppLockActivity");

    private final Context mContext;
    private final Object mLock = new Object();

    @GuardedBy("mLock")
    private final SparseArray<AppLockStorage.UserState> mUserStates = new SparseArray<>();
    @GuardedBy("mLock")
    private final SparseArray<ArrayMap<String, Long>> mSessionCache = new SparseArray<>();
    @GuardedBy("mLock")
    private final SparseArray<RateLimitState> mRateLimits = new SparseArray<>();
    /** Prevents duplicate gates when intercept and task-stack events race. */
    @GuardedBy("mLock")
    private final SparseArray<ArrayMap<String, Long>> mPendingGateLaunches = new SparseArray<>();

    private static final long GATE_DEDUP_WINDOW_MS = 1_000L;

    private final AppLockManagerInternal mInternal = new AppLockManagerInternal() {
        @Override
        public boolean needsChallenge(String pageId, int userId) {
            return AppLockService.this.needsChallenge(pageId, userId);
        }

        @Override
        public boolean isEnabledForUser(int userId) {
            return AppLockService.this.isEnabledForUser(userId);
        }
    };

    private final ActivityInterceptorCallback mLaunchInterceptor =
            new ActivityInterceptorCallback() {
                @Override
                public ActivityInterceptResult onInterceptActivityLaunch(
                        @NonNull ActivityInterceptorInfo info) {
                    ActivityInfo aInfo = info.getActivityInfo();
                    if (aInfo == null || aInfo.name == null) {
                        return null;
                    }
                    if (isGateOrBypassActivity(aInfo)) {
                        return null;
                    }
                    final int userId = info.getUserId();
                    final String pageId = aInfo.name;
                    if (!needsChallenge(pageId, userId)) {
                        return null;
                    }
                    notePendingGateLaunch(pageId, userId);

                    Intent gateIntent = new Intent(ACTION_APP_LOCK_CHALLENGE);
                    gateIntent.setComponent(GATE_ACTIVITY);
                    gateIntent.putExtra(EXTRA_PAGE_ID, pageId);
                    gateIntent.putExtra(Intent.EXTRA_USER_ID, userId);
                    gateIntent.putExtra(EXTRA_ORIGINAL_INTENT, new Intent(info.getIntent()));
                    if (aInfo.applicationInfo != null) {
                        gateIntent.putExtra(Intent.EXTRA_PACKAGE_NAME,
                                aInfo.applicationInfo.packageName);
                    }
                    gateIntent.addFlags(FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);

                    ActivityOptions options = info.getCheckedOptions() != null
                            ? info.getCheckedOptions()
                            : ActivityOptions.makeBasic();
                    return new ActivityInterceptResult(gateIntent, options);
                }
            };

    private final TaskStackListener mTaskStackListener = new TaskStackListener() {
        @Override
        public void onTaskMovedToBack(ActivityManager.RunningTaskInfo taskInfo) {
            if (taskInfo == null || taskInfo.topActivity == null) {
                return;
            }
            final String pageId = taskInfo.topActivity.getClassName();
            if (isGateOrBypassActivityName(pageId)) {
                return;
            }
            revokeSessionInternal(pageId, taskInfo.userId);
        }

        @Override
        public void onTaskMovedToFront(ActivityManager.RunningTaskInfo taskInfo) {
            if (taskInfo == null || taskInfo.topActivity == null) {
                return;
            }
            final String pageId = taskInfo.topActivity.getClassName();
            final int userId = taskInfo.userId;
            if (isGateOrBypassActivityName(pageId)) {
                return;
            }
            if (isGatePending(pageId, userId)) {
                return;
            }
            if (!needsChallenge(pageId, userId)) {
                return;
            }
            notePendingGateLaunch(pageId, userId);
            Intent original = new Intent(Intent.ACTION_MAIN);
            original.setComponent(taskInfo.topActivity);
            original.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            launchGateActivity(pageId, userId, original);
        }
    };

    private AppLockService(@NonNull Context context) {
        super(PermissionEnforcer.fromContext(context));
        mContext = context;
        LocalServices.getService(UserManagerInternal.class)
                .addUserLifecycleListener(new UserLifecycleListener());
    }

    private static boolean isGateOrBypassActivity(@NonNull ActivityInfo aInfo) {
        return aInfo.name != null && isGateOrBypassActivityName(aInfo.name);
    }

    private static boolean isGateOrBypassActivityName(@NonNull String activityName) {
        if (GATE_ACTIVITY.getClassName().equals(activityName)) {
            return true;
        }
        if ("com.android.settings.password.ConfirmDeviceCredentialActivity".equals(activityName)
                || activityName.startsWith(
                        "com.android.settings.password.ConfirmDeviceCredentialActivity")) {
            return true;
        }
        if ("com.android.internal.app.BlockedAppActivity".equals(activityName)) {
            return true;
        }
        if ("com.bmobile.fragments.AppLockSetPasswordActivity".equals(activityName)) {
            return true;
        }
        if ("com.bmobile.fragments.AppLockPickAppActivity".equals(activityName)) {
            return true;
        }
        return false;
    }

    private void launchGateActivity(String pageId, int userId, Intent originalIntent) {
        Intent gateIntent = new Intent(ACTION_APP_LOCK_CHALLENGE);
        gateIntent.setComponent(GATE_ACTIVITY);
        gateIntent.putExtra(EXTRA_PAGE_ID, pageId);
        gateIntent.putExtra(Intent.EXTRA_USER_ID, userId);
        gateIntent.putExtra(EXTRA_ORIGINAL_INTENT, new Intent(originalIntent));
        gateIntent.addFlags(FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        mContext.startActivityAsUser(gateIntent, UserHandle.of(userId));
    }

    private void notePendingGateLaunch(String pageId, int userId) {
        synchronized (mLock) {
            ArrayMap<String, Long> pending = mPendingGateLaunches.get(userId);
            if (pending == null) {
                pending = new ArrayMap<>();
                mPendingGateLaunches.put(userId, pending);
            }
            pending.put(pageId, SystemClock.elapsedRealtime());
        }
    }

    private boolean isGatePending(String pageId, int userId) {
        synchronized (mLock) {
            ArrayMap<String, Long> pending = mPendingGateLaunches.get(userId);
            if (pending == null) {
                return false;
            }
            Long startedAt = pending.get(pageId);
            if (startedAt == null) {
                return false;
            }
            if (SystemClock.elapsedRealtime() - startedAt >= GATE_DEDUP_WINDOW_MS) {
                pending.remove(pageId);
                return false;
            }
            return true;
        }
    }

    private AppLockStorage.UserState getUserStateLocked(int userId) {
        AppLockStorage.UserState state = mUserStates.get(userId);
        if (state == null) {
            state = new AppLockStorage(userId).read();
            mUserStates.put(userId, state);
        }
        return state;
    }

    private void persistUserStateLocked(int userId) {
        AppLockStorage.UserState state = mUserStates.get(userId);
        if (state != null) {
            new AppLockStorage(userId).write(state);
        }
    }

    void loadUserState(int userId) {
        synchronized (mLock) {
            mUserStates.put(userId, new AppLockStorage(userId).read());
        }
    }

    void removeUserState(int userId) {
        synchronized (mLock) {
            mUserStates.remove(userId);
            mSessionCache.remove(userId);
            mRateLimits.remove(userId);
            new AppLockStorage(userId).delete();
        }
    }

    private boolean isEnabledForUser(int userId) {
        synchronized (mLock) {
            return getUserStateLocked(userId).enabled;
        }
    }

    private boolean hasActiveSessionLocked(String pageId, int userId) {
        ArrayMap<String, Long> sessions = mSessionCache.get(userId);
        if (sessions == null) {
            return false;
        }
        Long expiry = sessions.get(pageId);
        if (expiry == null) {
            return false;
        }
        if (SystemClock.elapsedRealtime() >= expiry) {
            sessions.remove(pageId);
            return false;
        }
        return true;
    }

    boolean needsChallenge(String pageId, int userId) {
        if (TextUtils.isEmpty(pageId)) {
            return false;
        }
        synchronized (mLock) {
            AppLockStorage.UserState state = getUserStateLocked(userId);
            if (!state.enabled || !state.isPasswordSet() || state.lockedPages.isEmpty()) {
                return false;
            }
            if (!state.lockedPages.contains(pageId)) {
                return false;
            }
            return !hasActiveSessionLocked(pageId, userId);
        }
    }

    private boolean verifyPasswordInternal(String input, int userId) {
        if (input == null) {
            return false;
        }
        if (isRateLimitedLocked(userId)) {
            return false;
        }
        synchronized (mLock) {
            AppLockStorage.UserState state = getUserStateLocked(userId);
            if (!state.isPasswordSet()) {
                return false;
            }
            byte[] candidate = AppLockPasswordUtils.hashPassword(input, state.salt);
            boolean ok = AppLockPasswordUtils.constantTimeEquals(candidate, state.passwordHash);
            recordAttemptLocked(userId, ok);
            return ok;
        }
    }

    @Override
    @EnforcePermission(Manifest.permission.VERIFY_APP_LOCK)
    public boolean verifyPassword(String input) {
        verifyPassword_enforcePermission();
        return verifyPasswordInternal(input, UserHandle.getCallingUserId());
    }

    @Override
    @EnforcePermission(Manifest.permission.VERIFY_APP_LOCK)
    public boolean verifyPasswordForPage(String input, String pageId, int userId) {
        verifyPasswordForPage_enforcePermission();
        if (!verifyPasswordInternal(input, userId)) {
            return false;
        }
        grantSessionInternal(pageId, userId);
        return true;
    }

    private boolean isRateLimitedLocked(int userId) {
        RateLimitState limit = mRateLimits.get(userId);
        if (limit == null) {
            return false;
        }
        long now = SystemClock.elapsedRealtime();
        if (now - limit.windowStartMs > RATE_LIMIT_WINDOW_MS) {
            mRateLimits.remove(userId);
            return false;
        }
        return limit.failures >= MAX_FAILED_ATTEMPTS;
    }

    private void recordAttemptLocked(int userId, boolean success) {
        if (success) {
            mRateLimits.remove(userId);
            return;
        }
        RateLimitState limit = mRateLimits.get(userId);
        long now = SystemClock.elapsedRealtime();
        if (limit == null || now - limit.windowStartMs > RATE_LIMIT_WINDOW_MS) {
            limit = new RateLimitState();
            limit.windowStartMs = now;
            limit.failures = 0;
            mRateLimits.put(userId, limit);
        }
        limit.failures++;
    }

    @Override
    @EnforcePermission(Manifest.permission.QUERY_APP_LOCK)
    public boolean isEnabled() {
        isEnabled_enforcePermission();
        return isEnabledForUser(UserHandle.getCallingUserId());
    }

    @Override
    @EnforcePermission(Manifest.permission.MANAGE_APP_LOCK)
    public void setEnabled(boolean enabled) {
        setEnabled_enforcePermission();
        final int userId = UserHandle.getCallingUserId();
        synchronized (mLock) {
            AppLockStorage.UserState state = getUserStateLocked(userId);
            if (!state.isPasswordSet() && enabled) {
                throw new IllegalStateException("Cannot enable app lock without a password");
            }
            state.enabled = enabled;
            persistUserStateLocked(userId);
        }
    }

    @Override
    @EnforcePermission(Manifest.permission.QUERY_APP_LOCK)
    public boolean isPageLocked(String pageId, int userId) {
        isPageLocked_enforcePermission();
        return needsChallenge(pageId, userId);
    }

    @Override
    @EnforcePermission(Manifest.permission.QUERY_APP_LOCK)
    public boolean isPageProtected(String pageId, int userId) {
        isPageProtected_enforcePermission();
        if (TextUtils.isEmpty(pageId)) {
            return false;
        }
        synchronized (mLock) {
            return getUserStateLocked(userId).lockedPages.contains(pageId);
        }
    }

    @Override
    @EnforcePermission(Manifest.permission.MANAGE_APP_LOCK)
    public void setPassword(String password) {
        setPassword_enforcePermission();
        if (TextUtils.isEmpty(password)) {
            throw new IllegalArgumentException("Password must not be empty");
        }
        final int userId = UserHandle.getCallingUserId();
        synchronized (mLock) {
            AppLockStorage.UserState state = getUserStateLocked(userId);
            state.salt = AppLockPasswordUtils.generateSalt();
            state.passwordHash = AppLockPasswordUtils.hashPassword(password, state.salt);
            persistUserStateLocked(userId);
        }
    }

    @Override
    @EnforcePermission(Manifest.permission.MANAGE_APP_LOCK)
    public void addLockedPage(String pageId) {
        addLockedPage_enforcePermission();
        if (TextUtils.isEmpty(pageId)) {
            return;
        }
        final int userId = UserHandle.getCallingUserId();
        synchronized (mLock) {
            AppLockStorage.UserState state = getUserStateLocked(userId);
            state.lockedPages.add(pageId);
            persistUserStateLocked(userId);
        }
    }

    @Override
    @EnforcePermission(Manifest.permission.MANAGE_APP_LOCK)
    public void removeLockedPage(String pageId) {
        removeLockedPage_enforcePermission();
        if (TextUtils.isEmpty(pageId)) {
            return;
        }
        final int userId = UserHandle.getCallingUserId();
        synchronized (mLock) {
            AppLockStorage.UserState state = getUserStateLocked(userId);
            state.lockedPages.remove(pageId);
            persistUserStateLocked(userId);
        }
    }

    @Override
    @EnforcePermission(Manifest.permission.QUERY_APP_LOCK)
    public AppLockCustomApp[] getCustomLockedApps() {
        getCustomLockedApps_enforcePermission();
        final int userId = UserHandle.getCallingUserId();
        synchronized (mLock) {
            AppLockStorage.UserState state = getUserStateLocked(userId);
            List<AppLockCustomApp> apps = new ArrayList<>(state.customApps.size());
            for (int i = 0; i < state.customApps.size(); i++) {
                AppLockStorage.CustomAppEntry entry = state.customApps.valueAt(i);
                apps.add(new AppLockCustomApp(entry.pageId, entry.packageName, entry.label));
            }
            return apps.toArray(new AppLockCustomApp[0]);
        }
    }

    @Override
    @EnforcePermission(Manifest.permission.MANAGE_APP_LOCK)
    public void addCustomLockedApp(AppLockCustomApp app) {
        addCustomLockedApp_enforcePermission();
        if (app == null || TextUtils.isEmpty(app.pageId)
                || TextUtils.isEmpty(app.packageName)) {
            return;
        }
        final int userId = UserHandle.getCallingUserId();
        synchronized (mLock) {
            AppLockStorage.UserState state = getUserStateLocked(userId);
            state.lockedPages.add(app.pageId);
            AppLockStorage.CustomAppEntry entry = new AppLockStorage.CustomAppEntry();
            entry.pageId = app.pageId;
            entry.packageName = app.packageName;
            entry.label = TextUtils.isEmpty(app.label) ? app.packageName : app.label;
            state.customApps.put(app.pageId, entry);
            persistUserStateLocked(userId);
        }
    }

    @Override
    @EnforcePermission(Manifest.permission.VERIFY_APP_LOCK)
    public void grantSession(String pageId, int userId) {
        grantSession_enforcePermission();
        grantSessionInternal(pageId, userId);
    }

    private void grantSessionInternal(String pageId, int userId) {
        if (TextUtils.isEmpty(pageId)) {
            return;
        }
        synchronized (mLock) {
            ArrayMap<String, Long> sessions = mSessionCache.get(userId);
            if (sessions == null) {
                sessions = new ArrayMap<>();
                mSessionCache.put(userId, sessions);
            }
            sessions.put(pageId,
                    SystemClock.elapsedRealtime() + DEFAULT_SESSION_DURATION_MS);
        }
    }

    private void revokeSessionInternal(String pageId, int userId) {
        if (TextUtils.isEmpty(pageId)) {
            return;
        }
        synchronized (mLock) {
            ArrayMap<String, Long> sessions = mSessionCache.get(userId);
            if (sessions != null) {
                sessions.remove(pageId);
            }
        }
    }

    @Override
    @EnforcePermission(Manifest.permission.QUERY_APP_LOCK)
    public void revokeSession(String pageId, int userId) {
        revokeSession_enforcePermission();
        revokeSessionInternal(pageId, userId);
    }

    @Override
    @EnforcePermission(Manifest.permission.QUERY_APP_LOCK)
    public String[] getLockedPages() {
        getLockedPages_enforcePermission();
        final int userId = UserHandle.getCallingUserId();
        synchronized (mLock) {
            List<String> pages = new ArrayList<>(getUserStateLocked(userId).lockedPages);
            pages.sort(String::compareTo);
            return pages.toArray(new String[0]);
        }
    }

    @Override
    @EnforcePermission(Manifest.permission.MANAGE_APP_LOCK)
    public void removeCustomLockedApp(String pageId) {
        removeCustomLockedApp_enforcePermission();
        if (TextUtils.isEmpty(pageId)) {
            return;
        }
        final int userId = UserHandle.getCallingUserId();
        synchronized (mLock) {
            AppLockStorage.UserState state = getUserStateLocked(userId);
            state.lockedPages.remove(pageId);
            state.customApps.remove(pageId);
            persistUserStateLocked(userId);
        }
    }

    @Override
    @EnforcePermission(Manifest.permission.QUERY_APP_LOCK)
    public boolean isPasswordSet() {
        isPasswordSet_enforcePermission();
        synchronized (mLock) {
            return getUserStateLocked(UserHandle.getCallingUserId()).isPasswordSet();
        }
    }

    @Override
    @EnforcePermission(Manifest.permission.QUERY_APP_LOCK)
    public String getPinUiStyle() {
        getPinUiStyle_enforcePermission();
        synchronized (mLock) {
            return getUserStateLocked(UserHandle.getCallingUserId()).pinUiStyle;
        }
    }

    @Override
    @EnforcePermission(Manifest.permission.MANAGE_APP_LOCK)
    public void setPinUiStyle(String style) {
        setPinUiStyle_enforcePermission();
        if (TextUtils.isEmpty(style)) {
            return;
        }
        if (!AppLockManager.PIN_UI_STYLE_PIN_LOCK_VIEW.equals(style)
                && !AppLockManager.PIN_UI_STYLE_PASSCODE_VIEW.equals(style)) {
            throw new IllegalArgumentException("Unknown pin UI style: " + style);
        }
        final int userId = UserHandle.getCallingUserId();
        synchronized (mLock) {
            AppLockStorage.UserState state = getUserStateLocked(userId);
            state.pinUiStyle = style;
            persistUserStateLocked(userId);
        }
    }

    private void registerLaunchInterceptor() {
        ActivityTaskManagerInternal atm =
                LocalServices.getService(ActivityTaskManagerInternal.class);
        atm.registerActivityStartInterceptor(
                ActivityInterceptorCallback.PRODUCT_ORDERED_ID, mLaunchInterceptor);
        atm.registerTaskStackListener(mTaskStackListener);
    }

    private static final class RateLimitState {
        long windowStartMs;
        int failures;
    }

    public static final class Lifecycle extends SystemService {
        private AppLockService mService;

        public Lifecycle(@NonNull Context context) {
            super(context);
        }

        @Override
        public void onStart() {
            mService = new AppLockService(getContext());
            publishBinderService(Context.APP_LOCK_SERVICE, mService);
            publishLocalService(AppLockManagerInternal.class, mService.mInternal);
        }

        @Override
        public void onBootPhase(@BootPhase int phase) {
            if (phase == PHASE_ACTIVITY_MANAGER_READY) {
                mService.registerLaunchInterceptor();
            }
        }

        @Override
        public void onUserUnlocking(@NonNull TargetUser user) {
            mService.loadUserState(user.getUserIdentifier());
        }

        @Override
        public void onUserStopping(@NonNull TargetUser user) {
            // Keep in-memory cache; storage already persisted.
        }
    }

    private final class UserLifecycleListener implements UserManagerInternal.UserLifecycleListener {
        @Override
        public void onUserRemoved(UserInfo user) {
            removeUserState(user.id);
        }
    }
}
