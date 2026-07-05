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

package android.app.applock;

import android.annotation.SystemService;
import android.annotation.UserIdInt;
import android.compat.annotation.UnsupportedAppUsage;
import android.content.Context;
import android.os.RemoteException;

/**
 * Client API for the private page lock system service.
 * @hide
 */
@SystemService(Context.APP_LOCK_SERVICE)
public class AppLockManager {
    /** Intent action for the SystemUI password gate activity. */
    public static final String ACTION_APP_LOCK_CHALLENGE =
            "com.android.systemui.action.APP_LOCK_CHALLENGE";
    /** Locked page class name extra. */
    public static final String EXTRA_PAGE_ID = "android.app.applock.extra.PAGE_ID";
    /** Original launch intent extra. */
    public static final String EXTRA_ORIGINAL_INTENT = "android.app.applock.extra.ORIGINAL_INTENT";
    /**
     * When true, the gate only verifies the password and finishes so the caller
     * activity underneath can resume (Settings fragment flow).
     */
    public static final String EXTRA_RETURN_TO_CALLER =
            "android.app.applock.extra.RETURN_TO_CALLER";

    /** Persisted PIN UI style: {@link #PIN_UI_STYLE_PIN_LOCK_VIEW}. */
    public static final String PIN_UI_STYLE_PIN_LOCK_VIEW = "pin_lock_view";
    /** Persisted PIN UI style: {@link #PIN_UI_STYLE_PASSCODE_VIEW}. */
    public static final String PIN_UI_STYLE_PASSCODE_VIEW = "passcode_view";

    private final Context mContext;
    private final IAppLockService mService;

    /** @hide */
    @UnsupportedAppUsage
    public AppLockManager(Context context, IAppLockService service) {
        mContext = context;
        mService = service;
    }

    public boolean isEnabled() {
        try {
            return mService.isEnabled();
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void setEnabled(boolean enabled) {
        try {
            mService.setEnabled(enabled);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public boolean isPageLocked(String pageId, @UserIdInt int userId) {
        try {
            return mService.isPageLocked(pageId, userId);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public boolean isPageLocked(String pageId) {
        return isPageLocked(pageId, mContext.getUserId());
    }

    /** Returns whether the page is listed for protection (independent of session/unlock state). */
    public boolean isPageProtected(String pageId, @UserIdInt int userId) {
        try {
            return mService.isPageProtected(pageId, userId);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public boolean isPageProtected(String pageId) {
        return isPageProtected(pageId, mContext.getUserId());
    }

    public boolean verifyPassword(String input) {
        try {
            return mService.verifyPassword(input);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public boolean verifyPasswordForPage(String input, String pageId, @UserIdInt int userId) {
        try {
            return mService.verifyPasswordForPage(input, pageId, userId);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void setPassword(String password) {
        try {
            mService.setPassword(password);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void addLockedPage(String pageId) {
        try {
            mService.addLockedPage(pageId);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void removeLockedPage(String pageId) {
        try {
            mService.removeLockedPage(pageId);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public AppLockCustomApp[] getCustomLockedApps() {
        try {
            return mService.getCustomLockedApps();
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void addCustomLockedApp(AppLockCustomApp app) {
        try {
            mService.addCustomLockedApp(app);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void removeCustomLockedApp(String pageId) {
        try {
            mService.removeCustomLockedApp(pageId);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public String[] getLockedPages() {
        try {
            return mService.getLockedPages();
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void revokeSession(String pageId, @UserIdInt int userId) {
        try {
            mService.revokeSession(pageId, userId);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void revokeSession(String pageId) {
        revokeSession(pageId, mContext.getUserId());
    }

    public void grantSession(String pageId, @UserIdInt int userId) {
        try {
            mService.grantSession(pageId, userId);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public boolean isPasswordSet() {
        try {
            return mService.isPasswordSet();
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public String getPinUiStyle() {
        try {
            return mService.getPinUiStyle();
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }

    public void setPinUiStyle(String style) {
        try {
            mService.setPinUiStyle(style);
        } catch (RemoteException e) {
            throw e.rethrowFromSystemServer();
        }
    }
}
