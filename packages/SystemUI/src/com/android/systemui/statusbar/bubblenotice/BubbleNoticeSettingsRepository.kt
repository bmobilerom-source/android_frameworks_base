/*
 * Copyright (C) 2026 The LineageOS Project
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

package com.android.systemui.statusbar.bubblenotice

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.UserHandle
import android.provider.Settings as AndroidSettings
import android.text.TextUtils
import lineageos.providers.LineageSettings

class BubbleNoticeSettingsRepository(
    private val context: Context,
    private val handler: Handler,
) {
    private val resolver: ContentResolver = context.contentResolver

    private val observer =
        object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                onSettingsChanged?.invoke()
            }
        }

    var onSettingsChanged: (() -> Unit)? = null

    fun register() {
        SETTING_URIS.forEach { uri ->
            resolver.registerContentObserver(uri, false, observer, UserHandle.USER_ALL)
        }
        ANDROID_KEYS.forEach { key ->
            resolver.registerContentObserver(
                AndroidSettings.System.getUriFor(key),
                false,
                observer,
                UserHandle.USER_ALL,
            )
        }
    }

    fun unregister() {
        resolver.unregisterContentObserver(observer)
    }

    fun readSettings(): BubbleNoticeSettings {
        return BubbleNoticeSettings(
            enabled = getToggle(LineageSettings.System.STATUS_BAR_BUBBLE_NOTICE),
            enabledApps = readOrSeedEnabledApps(),
            // Kid-simple defaults — not exposed as Settings toggles.
            suppressHun = true,
            takeOver = false,
            hideOnKeyguard = true,
        )
    }

    /**
     * Vendor defaults often store an empty string for the allowlist. Treat null **and** blank
     * as unset and seed Messages + SafeAlert when installed — otherwise the master toggle
     * appears on while no packages can ever show a bubble.
     */
    fun readOrSeedEnabledApps(): Set<String> {
        val raw = getStringOrNull(LineageSettings.System.STATUS_BAR_BUBBLE_NOTICE_ENABLED_APPS)
        if (raw == null || raw.isBlank()) {
            val seeded = BubbleNoticeDefaults.installedPreferredPackages(context)
            writeEnabledApps(seeded)
            return seeded
        }
        return parseApps(raw)
    }

    fun writeEnabledApps(apps: Set<String>) {
        val value = TextUtils.join(",", apps)
        BubbleNoticeMutex.putString(
            resolver,
            LineageSettings.System.STATUS_BAR_BUBBLE_NOTICE_ENABLED_APPS,
            value,
        )
    }

    private fun parseApps(raw: String): Set<String> {
        if (raw.isBlank()) {
            return emptySet()
        }
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    private fun getToggle(key: String, defaultOn: Boolean = false): Boolean {
        val lineage = getLineageString(key)
        if (lineage != null) {
            return lineage == "1"
        }
        val android = AndroidSettings.System.getStringForUser(
            resolver,
            key,
            UserHandle.USER_CURRENT,
        )
        if (android != null) {
            return android == "1" ||
                AndroidSettings.System.getIntForUser(
                    resolver,
                    key,
                    0,
                    UserHandle.USER_CURRENT,
                ) == 1
        }
        return defaultOn
    }

    private fun getStringOrNull(key: String): String? {
        return getLineageString(key)
            ?: AndroidSettings.System.getStringForUser(
                resolver,
                key,
                UserHandle.USER_CURRENT,
            )
    }

    private fun getLineageString(key: String): String? {
        return LineageSettings.System.getStringForUser(
            resolver,
            key,
            UserHandle.USER_CURRENT,
        )
    }

    companion object {
        private val ANDROID_KEYS =
            listOf(
                LineageSettings.System.STATUS_BAR_BUBBLE_NOTICE,
                LineageSettings.System.STATUS_BAR_BUBBLE_NOTICE_ENABLED_APPS,
            )

        private val SETTING_URIS =
            ANDROID_KEYS.map { LineageSettings.System.getUriFor(it) }
    }
}
