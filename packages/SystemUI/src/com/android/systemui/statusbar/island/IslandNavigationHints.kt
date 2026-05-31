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
import android.os.Bundle
import android.service.notification.StatusBarNotification

/** Heuristic extraction of turn-by-turn text from navigation apps. */
object IslandNavigationHints {
    private const val MAX_TURN_CHARS = 64

    private val NAV_PACKAGES =
        setOf(
            "com.google.android.apps.maps",
            "com.waze",
            "com.here.app.maps",
            "com.mapquest.android.ace",
        )

    fun turnLine(sbn: StatusBarNotification): String {
        if (sbn.packageName !in NAV_PACKAGES) {
            return ""
        }
        val notification = sbn.notification
        val category = notification.category
        if (category != null &&
            category != Notification.CATEGORY_NAVIGATION &&
            category != Notification.CATEGORY_TRANSPORT &&
            category != Notification.CATEGORY_PROGRESS
        ) {
            return ""
        }
        val extras = notification.extras ?: Bundle.EMPTY
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: ""
        val candidate =
            when {
                subText.isNotEmpty() -> subText
                text.isNotEmpty() && text != title -> text
                else -> ""
            }
        return candidate.take(MAX_TURN_CHARS)
    }
}
