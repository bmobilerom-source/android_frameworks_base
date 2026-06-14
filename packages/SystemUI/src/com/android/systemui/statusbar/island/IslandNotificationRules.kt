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

import android.app.Notification
import android.service.notification.StatusBarNotification

/** Shared rules for which notifications Dynamic Island handles or suppresses. */
object IslandNotificationRules {
    /** Parent/kid stealth apps — never surface in Dynamic Island or heads-up. */
    private val BLOCKED_PACKAGES =
        setOf(
            "com.bmobile.tutor",
            "com.bmobile.inboxai",
        )

    private fun isBlocked(sbn: StatusBarNotification): Boolean {
        if (BLOCKED_PACKAGES.contains(sbn.packageName)) {
            return true
        }
        val tag = sbn.tag ?: return false
        return tag.contains("AlertWindowNotification - com.bmobile.tutor")
                || tag.contains("AlertWindowNotification - com.bmobile.inboxai")
    }

    fun shouldHandle(
        sbn: StatusBarNotification,
        settings: IslandSettings,
    ): Boolean {
        if (isBlocked(sbn)) {
            return false
        }
        if (!settings.pluginNotification) {
            return false
        }
        val notification = sbn.notification ?: return false
        if (settings.pluginCall && notification.category == Notification.CATEGORY_CALL) {
            return false
        }
        when (notification.category) {
            Notification.CATEGORY_SYSTEM,
            Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_PROGRESS,
            -> return false
        }
        return settings.enabledApps.isEmpty() || settings.enabledApps.contains(sbn.packageName)
    }
}
