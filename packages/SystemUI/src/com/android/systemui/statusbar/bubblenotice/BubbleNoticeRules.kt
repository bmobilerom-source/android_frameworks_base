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

import android.app.Notification
import android.service.notification.StatusBarNotification

/** Filters for Bubble Notice — keep in sync with Island blocked packages. */
object BubbleNoticeRules {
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

    fun shouldHandle(sbn: StatusBarNotification, settings: BubbleNoticeSettings): Boolean {
        if (!settings.enabled) {
            return false
        }
        if (isBlocked(sbn)) {
            return false
        }
        // Empty allowlist means "not configured" and should be seeded elsewhere; never
        // treat it as match-all (unlike Island) so kids stay on Messages/SafeAlert.
        if (settings.enabledApps.isEmpty() || !settings.enabledApps.contains(sbn.packageName)) {
            return false
        }
        if (sbn.isOngoing) {
            return false
        }
        val notification = sbn.notification ?: return false
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
            return false
        }
        if (notification.fullScreenIntent != null) {
            return false
        }
        // Do not skip bubbleMetadata — Messaging-style apps often set it and would
        // never appear in Bubble Notice if we filtered them out.
        when (notification.category) {
            Notification.CATEGORY_SYSTEM,
            Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_CALL,
            -> return false
        }
        return true
    }
}
