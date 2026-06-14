/*
 * Copyright (C) 2025 The LineageOS Project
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

package com.android.systemui.statusbar.island

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.UserHandle
import android.provider.Settings as AndroidSettings
import android.view.DisplayCutout
import lineageos.providers.LineageSettings

class IslandSettingsRepository(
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
        ISLAND_SETTING_URIS.forEach { uri ->
            resolver.registerContentObserver(uri, false, observer, UserHandle.USER_ALL)
        }
        ISLAND_ANDROID_SETTING_KEYS.forEach { key ->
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

    fun readSettings(): IslandSettings {
        return IslandSettings(
            enabled = getToggleSetting(LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND),
            autoCutout = getToggleSetting(
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_AUTO_CUTOUT,
            ),
            enabledApps = parseEnabledApps(
                getString(LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_ENABLED_APPS, ""),
            ),
            pluginNotification = getToggleSetting(
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PLUGIN_NOTIFICATION,
                defaultOn = true,
            ),
            pluginCall = getToggleSetting(
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PLUGIN_CALL,
                defaultOn = true,
            ),
            pluginMedia = getToggleSetting(
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PLUGIN_MEDIA,
                defaultOn = true,
            ),
            pluginBattery = getToggleSetting(
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PLUGIN_BATTERY,
                defaultOn = true,
            ),
            suppressSystemNotifications = getToggleSetting(
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_SUPPRESS_SYSTEM_NOTIFICATIONS,
            ),
            // Temporarily disabled pending additional device soak validation.
            peekOnly = false,
            badgeOpensShade = getToggleSetting(
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_BADGE_OPENS_SHADE,
                defaultOn = true,
            ),
            priorityStyling = getToggleSetting(
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PRIORITY_STYLING,
                defaultOn = true,
            ),
            // Temporarily disabled pending additional device soak validation.
            navigationHints = false,
            monetTint = getToggleSetting(
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_MONET_TINT,
            ),
            hideOnKeyguard = getToggleSetting(
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_HIDE_ON_KEYGUARD,
                defaultOn = true,
            ),
            positionX = getInt(LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_POSITION_X, 0),
            positionY = getInt(LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_POSITION_Y, 0),
            width = getInt(LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_WIDTH, 120),
            height = getInt(LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_HEIGHT, 84),
            cornerRadius = getInt(
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_CORNER_RADIUS,
                28,
            ),
            theme = IslandThemeMode.fromInt(
                getInt(LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_THEME, 0),
            ),
            gravity = IslandGravity.fromInt(
                getInt(LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_GRAVITY, 0),
            ),
            autoHideMs = getInt(
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_AUTO_HIDE_MS,
                5000,
            ).toLong(),
        )
    }

    /**
     * Master toggle is the sole visibility gate. [IslandSettings.autoCutout] is cleared when the
     * user disables the master switch (mirrors LineageParts) and must not bypass it.
     */
    fun isFeatureEnabled(settings: IslandSettings): Boolean = settings.enabled

    /** When master is turned off, clear auto-cutout so it cannot bypass the master toggle. */
    fun clearAutoCutoutSetting() {
        setToggleSetting(LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_AUTO_CUTOUT, false)
    }

    private fun setToggleSetting(key: String, on: Boolean) {
        val value = if (on) 1 else 0
        LineageSettings.System.putIntForUser(
            resolver,
            key,
            value,
            UserHandle.USER_CURRENT,
        )
        AndroidSettings.System.putIntForUser(
            resolver,
            key,
            value,
            UserHandle.USER_CURRENT,
        )
    }

    fun hasCenteredCutout(cutout: DisplayCutout?, displayWidth: Int): Boolean {
        if (cutout == null || displayWidth <= 0) {
            return false
        }
        val topBound = cutout.boundingRectTop
        if (topBound.isEmpty) {
            return false
        }
        val centerX = displayWidth / 2
        return topBound.left <= centerX && topBound.right >= centerX
    }

    fun isPackageAllowed(packageName: String, enabledApps: Set<String>): Boolean {
        return enabledApps.isEmpty() || enabledApps.contains(packageName)
    }

    private fun parseEnabledApps(raw: String): Set<String> {
        if (raw.isBlank()) {
            return emptySet()
        }
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    /**
     * LineageParts writes [LineageSettings]; device overlays seed [AndroidSettings.System].
     * Prefer Lineage when present so a user toggle off is not overridden by a stale System value.
     */
    private fun getToggleSetting(key: String, defaultOn: Boolean = false): Boolean {
        if (hasLineageSetting(key)) {
            return isLineageSettingOn(key)
        }
        if (hasAndroidSystemSetting(key)) {
            return isAndroidSystemSettingOn(key)
        }
        return defaultOn
    }

    private fun isLineageSettingOn(key: String): Boolean {
        return getLineageString(key) == "1"
    }

    private fun isAndroidSystemSettingOn(key: String): Boolean {
        return AndroidSettings.System.getIntForUser(
            resolver,
            key,
            0,
            UserHandle.USER_CURRENT,
        ) == 1
    }

    private fun hasLineageSetting(key: String): Boolean {
        return getLineageString(key) != null
    }

    private fun hasAndroidSystemSetting(key: String): Boolean {
        return AndroidSettings.System.getStringForUser(
            resolver,
            key,
            UserHandle.USER_CURRENT,
        ) != null
    }

    private fun getInt(key: String, defaultValue: Int): Int {
        val lineage = getLineageString(key)
        if (lineage != null) {
            return lineage.toIntOrNull() ?: defaultValue
        }
        return AndroidSettings.System.getIntForUser(
            resolver,
            key,
            defaultValue,
            UserHandle.USER_CURRENT,
        )
    }

    private fun getString(key: String, defaultValue: String): String {
        val lineage = getLineageString(key)
        if (lineage != null) {
            return lineage
        }
        return AndroidSettings.System.getStringForUser(
            resolver,
            key,
            UserHandle.USER_CURRENT,
        ) ?: defaultValue
    }

    private fun getLineageString(key: String): String? {
        return LineageSettings.System.getStringForUser(
            resolver,
            key,
            UserHandle.USER_CURRENT,
        )
    }

    companion object {
        private val ISLAND_ANDROID_SETTING_KEYS =
            listOf(
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND,
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_AUTO_CUTOUT,
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_ENABLED_APPS,
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PLUGIN_NOTIFICATION,
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PLUGIN_CALL,
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PLUGIN_MEDIA,
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PLUGIN_BATTERY,
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_SUPPRESS_SYSTEM_NOTIFICATIONS,
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PEEK_ONLY,
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_BADGE_OPENS_SHADE,
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PRIORITY_STYLING,
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_NAVIGATION_HINTS,
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_MONET_TINT,
                LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_HIDE_ON_KEYGUARD,
            )

        private val ISLAND_SETTING_URIS =
            listOf(
                LineageSettings.System.getUriFor(LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_AUTO_CUTOUT,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_ENABLED_APPS,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PLUGIN_NOTIFICATION,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PLUGIN_CALL,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PLUGIN_MEDIA,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PLUGIN_BATTERY,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_SUPPRESS_SYSTEM_NOTIFICATIONS,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PEEK_ONLY,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_BADGE_OPENS_SHADE,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_PRIORITY_STYLING,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_NAVIGATION_HINTS,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_MONET_TINT,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_HIDE_ON_KEYGUARD,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_POSITION_X,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_POSITION_Y,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_WIDTH,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_HEIGHT,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_CORNER_RADIUS,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_THEME,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_GRAVITY,
                ),
                LineageSettings.System.getUriFor(
                    LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_AUTO_HIDE_MS,
                ),
            )
    }
}
