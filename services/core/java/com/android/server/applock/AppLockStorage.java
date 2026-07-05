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

import android.os.Environment;
import android.util.ArrayMap;
import android.util.ArraySet;
import android.util.AtomicFile;
import android.util.Slog;
import android.util.Xml;

import com.android.modules.utils.TypedXmlPullParser;
import com.android.modules.utils.TypedXmlSerializer;

import org.xmlpull.v1.XmlPullParser;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Persistent storage for app lock state at /data/system/users/{userId}/applock.xml */
final class AppLockStorage {
    private static final String TAG = "AppLockStorage";
    private static final String FILE_NAME = "applock.xml";

    private static final String TAG_APPLOCK = "applock";
    private static final String TAG_LOCKED_PAGE = "page";
    private static final String TAG_CUSTOM_APP = "custom_app";
    private static final String ATTR_ID = "id";
    private static final String ATTR_PKG = "pkg";
    /** @deprecated Legacy attribute name; kept for read compatibility only. */
    private static final String ATTR_PACKAGE_LEGACY = "package";
    private static final String ATTR_LABEL = "label";
    private static final String ATTR_VERSION = "version";
    private static final String ATTR_ENABLED = "enabled";
    private static final String ATTR_PIN_UI_STYLE = "pin_ui_style";
    private static final String TAG_PASSWORD_HASH = "password_hash";
    private static final String TAG_SALT = "salt";
    private static final String ATTR_ALGORITHM = "algorithm";
    private static final String ATTR_ITERATIONS = "iterations";
    private static final int CURRENT_VERSION = 1;

    static final class CustomAppEntry {
        String pageId;
        String packageName;
        String label;
    }

    static final class UserState {
        boolean enabled;
        String pinUiStyle = "passcode_view";
        byte[] passwordHash;
        byte[] salt;
        final ArraySet<String> lockedPages = new ArraySet<>();
        /** pageId -> metadata for user-picked apps. */
        final ArrayMap<String, CustomAppEntry> customApps = new ArrayMap<>();

        boolean isPasswordSet() {
            return passwordHash != null && passwordHash.length > 0
                    && salt != null && salt.length > 0;
        }

        UserState copy() {
            UserState copy = new UserState();
            copy.enabled = enabled;
            copy.pinUiStyle = pinUiStyle;
            copy.passwordHash = passwordHash != null ? passwordHash.clone() : null;
            copy.salt = salt != null ? salt.clone() : null;
            copy.lockedPages.addAll(lockedPages);
            for (int i = 0; i < customApps.size(); i++) {
                CustomAppEntry entry = customApps.valueAt(i);
                CustomAppEntry copyEntry = new CustomAppEntry();
                copyEntry.pageId = entry.pageId;
                copyEntry.packageName = entry.packageName;
                copyEntry.label = entry.label;
                copy.customApps.put(customApps.keyAt(i), copyEntry);
            }
            return copy;
        }
    }

    private final AtomicFile mAtomicFile;

    AppLockStorage(int userId) {
        File file = new File(Environment.getUserSystemDirectory(userId), FILE_NAME);
        mAtomicFile = new AtomicFile(file);
    }

    UserState read() {
        UserState state = new UserState();
        if (!mAtomicFile.getBaseFile().exists()) {
            return state;
        }
        try (FileInputStream in = mAtomicFile.openRead()) {
            TypedXmlPullParser parser = Xml.resolvePullParser(in);
            int eventType = parser.getEventType();
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG) {
                    String tag = parser.getName();
                    if (TAG_APPLOCK.equals(tag)) {
                        state.enabled = parser.getAttributeBoolean(null, ATTR_ENABLED, false);
                        state.pinUiStyle = parser.getAttributeValue(null, ATTR_PIN_UI_STYLE);
                        if (state.pinUiStyle == null || state.pinUiStyle.isEmpty()) {
                            state.pinUiStyle = "passcode_view";
                        }
                    } else if (TAG_PASSWORD_HASH.equals(tag)) {
                        state.passwordHash = AppLockPasswordUtils.decodeHex(
                                parser.nextText().trim());
                    } else if (TAG_SALT.equals(tag)) {
                        state.salt = AppLockPasswordUtils.decodeHex(parser.nextText().trim());
                    } else if (TAG_LOCKED_PAGE.equals(tag)) {
                        String pageId = parser.getAttributeValue(null, ATTR_ID);
                        if (pageId != null && !pageId.isEmpty()) {
                            state.lockedPages.add(pageId);
                        }
                    } else if (TAG_CUSTOM_APP.equals(tag)) {
                        String pageId = parser.getAttributeValue(null, ATTR_ID);
                        String pkg = parser.getAttributeValue(null, ATTR_PKG);
                        if (pkg == null) {
                            pkg = parser.getAttributeValue(null, ATTR_PACKAGE_LEGACY);
                        }
                        String label = parser.getAttributeValue(null, ATTR_LABEL);
                        if (pageId != null && !pageId.isEmpty()
                                && pkg != null && !pkg.isEmpty()) {
                            CustomAppEntry entry = new CustomAppEntry();
                            entry.pageId = pageId;
                            entry.packageName = pkg;
                            entry.label = label != null ? label : pkg;
                            state.customApps.put(pageId, entry);
                            state.lockedPages.add(pageId);
                        }
                    }
                }
                eventType = parser.next();
            }
        } catch (Exception e) {
            Slog.e(TAG, "Failed reading " + mAtomicFile.getBaseFile(), e);
        }
        return state;
    }

    void write(UserState state) {
        FileOutputStream out = null;
        try {
            out = mAtomicFile.startWrite();
            TypedXmlSerializer serializer = Xml.resolveSerializer(out);
            serializer.startDocument(StandardCharsets.UTF_8.name(), true);
            serializer.startTag(null, TAG_APPLOCK);
            serializer.attributeInt(null, ATTR_VERSION, CURRENT_VERSION);
            serializer.attributeBoolean(null, ATTR_ENABLED, state.enabled);
            if (state.pinUiStyle != null && !state.pinUiStyle.isEmpty()) {
                serializer.attribute(null, ATTR_PIN_UI_STYLE, state.pinUiStyle);
            }

            if (state.isPasswordSet()) {
                serializer.startTag(null, TAG_PASSWORD_HASH);
                serializer.attribute(null, ATTR_ALGORITHM, AppLockPasswordUtils.ALGORITHM);
                serializer.attributeInt(null, ATTR_ITERATIONS, AppLockPasswordUtils.PBKDF2_ITERATIONS);
                serializer.text(AppLockPasswordUtils.encodeHex(state.passwordHash));
                serializer.endTag(null, TAG_PASSWORD_HASH);

                serializer.startTag(null, TAG_SALT);
                serializer.text(AppLockPasswordUtils.encodeHex(state.salt));
                serializer.endTag(null, TAG_SALT);
            }

            List<String> pages = new ArrayList<>(state.lockedPages);
            pages.sort(String::compareTo);
            for (String pageId : pages) {
                serializer.startTag(null, TAG_LOCKED_PAGE);
                serializer.attribute(null, ATTR_ID, pageId);
                serializer.endTag(null, TAG_LOCKED_PAGE);
            }

            List<String> customPageIds = new ArrayList<>(state.customApps.keySet());
            customPageIds.sort(String::compareTo);
            for (String pageId : customPageIds) {
                CustomAppEntry entry = state.customApps.get(pageId);
                if (entry == null) {
                    continue;
                }
                serializer.startTag(null, TAG_CUSTOM_APP);
                serializer.attribute(null, ATTR_ID, entry.pageId);
                serializer.attribute(null, ATTR_PKG, entry.packageName);
                serializer.attribute(null, ATTR_LABEL, entry.label);
                serializer.endTag(null, TAG_CUSTOM_APP);
            }

            serializer.endTag(null, TAG_APPLOCK);
            serializer.endDocument();
            mAtomicFile.finishWrite(out);
        } catch (IOException e) {
            Slog.e(TAG, "Failed writing " + mAtomicFile.getBaseFile(), e);
            mAtomicFile.failWrite(out);
        }
    }

    void delete() {
        mAtomicFile.delete();
    }
}
