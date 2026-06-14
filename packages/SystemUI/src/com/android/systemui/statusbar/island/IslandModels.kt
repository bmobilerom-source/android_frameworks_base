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

import android.graphics.drawable.Drawable

enum class IslandContentType {
    NONE,
    CALL,
    NOTIFICATION,
    MEDIA,
    BATTERY,
}

enum class IslandDisplayState {
    CLOSED,
    OPENED,
    EXPANDED,
}

enum class IslandThemeMode(val value: Int) {
    SYSTEM(0),
    LIGHT(1),
    DARK(2),
    AMOLED(3);

    companion object {
        fun fromInt(value: Int): IslandThemeMode =
            entries.firstOrNull { it.value == value } ?: SYSTEM
    }
}

enum class IslandGravity(val value: Int) {
    CENTER(0),
    LEFT(1),
    RIGHT(2);

    companion object {
        fun fromInt(value: Int): IslandGravity =
            entries.firstOrNull { it.value == value } ?: CENTER
    }
}

data class IslandNotificationAction(
    val label: String,
    val index: Int,
)

data class IslandSettings(
    val enabled: Boolean = false,
    val autoCutout: Boolean = false,
    val enabledApps: Set<String> = emptySet(),
    val pluginNotification: Boolean = true,
    val pluginCall: Boolean = true,
    val pluginMedia: Boolean = true,
    val pluginBattery: Boolean = true,
    /** When true, suppress standard heads-up pop-ups for island-handled notifications. */
    val suppressSystemNotifications: Boolean = false,
    /** Compact peek only; tap to expand instead of auto-expanding on new alerts. */
    val peekOnly: Boolean = false,
    /** Tap +N badge opens the notification shade. */
    val badgeOpensShade: Boolean = true,
    /** Dim or accent the pill based on notification importance. */
    val priorityStyling: Boolean = true,
    /** Show maps/navigation turn text when detected. */
    val navigationHints: Boolean = true,
    /** Tint pill using wallpaper colors (System theme only). */
    val monetTint: Boolean = false,
    /** When true, hide the island while the lock screen is visible. */
    val hideOnKeyguard: Boolean = true,
    val positionX: Int = 0,
    val positionY: Int = 0,
    val width: Int = 120,
    val height: Int = 200,
    val cornerRadius: Int = 28,
    val theme: IslandThemeMode = IslandThemeMode.SYSTEM,
    val gravity: IslandGravity = IslandGravity.CENTER,
    val autoHideMs: Long = 5000L,
)

data class IslandContent(
    val type: IslandContentType,
    val title: String,
    val subtitle: String = "",
    val packageName: String = "",
    val appLabel: String = "",
    val iconDrawable: Drawable? = null,
    val notificationKey: String = "",
    val actions: List<IslandNotificationAction> = emptyList(),
    val isPlaying: Boolean = false,
    val batteryLevel: Int = -1,
    val isCharging: Boolean = false,
    /** Wall-clock start time from the ongoing call notification's `when` field. */
    val callStartTimeMs: Long = 0L,
    /** Extra context in expanded popups (summary, album, category). */
    val detail: String = "",
    /** Second line on the compact opened pill when space allows. */
    val compactSubtitle: String = "",
    /** Album or large media artwork when available. */
    val albumArtDrawable: Drawable? = null,
    /** Navigation turn line (maps) when [navigationHints] is enabled. */
    val navigationLine: String = "",
    /** Low-importance / silent notification styling. */
    val isLowPriority: Boolean = false,
    /** High-importance notification styling. */
    val isHighPriority: Boolean = false,
)

data class IslandUiState(
    val visible: Boolean = false,
    val idle: Boolean = false,
    val anchor: IslandAnchor = IslandAnchor.TOP_CENTER,
    val offsetXPx: Int = 0,
    val offsetYPx: Int = 0,
    val displayState: IslandDisplayState = IslandDisplayState.CLOSED,
    val settings: IslandSettings = IslandSettings(),
    val content: IslandContent = IslandContent(IslandContentType.NONE, ""),
    /** How many other island-eligible notifications are active (shows "+N" badge). */
    val additionalNotificationCount: Int = 0,
)
