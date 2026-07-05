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

import android.app.applock.AppLockCustomApp;

/**
 * Binder interface for the private page lock service.
 * @hide
 */
interface IAppLockService {
    @EnforcePermission("QUERY_APP_LOCK")
    boolean isEnabled();

    @EnforcePermission("MANAGE_APP_LOCK")
    void setEnabled(boolean enabled);

    @EnforcePermission("QUERY_APP_LOCK")
    boolean isPageLocked(String pageId, int userId);

    /** Returns whether {@code pageId} is in the user's protected-page list (ignores session state). */
    @EnforcePermission("QUERY_APP_LOCK")
    boolean isPageProtected(String pageId, int userId);

    @EnforcePermission("VERIFY_APP_LOCK")
    boolean verifyPassword(String input);

    @EnforcePermission("VERIFY_APP_LOCK")
    boolean verifyPasswordForPage(String input, String pageId, int userId);

    @EnforcePermission("MANAGE_APP_LOCK")
    void setPassword(String password);

    @EnforcePermission("MANAGE_APP_LOCK")
    void addLockedPage(String pageId);

    @EnforcePermission("MANAGE_APP_LOCK")
    void removeLockedPage(String pageId);

    /** User-picked installed apps (metadata for UI; {@code pageId} is also in locked pages). */
    @EnforcePermission("QUERY_APP_LOCK")
    AppLockCustomApp[] getCustomLockedApps();

    @EnforcePermission("MANAGE_APP_LOCK")
    void addCustomLockedApp(in AppLockCustomApp app);

    @EnforcePermission("MANAGE_APP_LOCK")
    void removeCustomLockedApp(String pageId);

    /** All protected page ids (catalog + user-picked). */
    @EnforcePermission("QUERY_APP_LOCK")
    String[] getLockedPages();

    /** Clears a short unlock session so the page requires a password again. */
    @EnforcePermission("QUERY_APP_LOCK")
    void revokeSession(String pageId, int userId);

    @EnforcePermission("VERIFY_APP_LOCK")
    void grantSession(String pageId, int userId);

    @EnforcePermission("QUERY_APP_LOCK")
    boolean isPasswordSet();

    @EnforcePermission("QUERY_APP_LOCK")
    String getPinUiStyle();

    @EnforcePermission("MANAGE_APP_LOCK")
    void setPinUiStyle(String style);
}
