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
import android.content.Context
import android.media.MediaMetadata
import android.os.Bundle
import android.service.notification.StatusBarNotification
import com.android.systemui.res.R

/** Extracts human-readable primary/subtitle/detail lines for island popups. */
object IslandContentDetails {
    private const val MAX_BODY_CHARS = 280
    private const val MAX_COMPACT_CHARS = 42
    private const val MAX_DETAIL_CHARS = 120

    data class NotificationLines(
        val title: String,
        val subtitle: String,
        val detail: String,
        val compactSubtitle: String,
    )

    fun fromNotification(
        sbn: StatusBarNotification,
        fallbackTitle: String,
    ): NotificationLines {
        val notification = sbn.notification
        val extras = notification.extras ?: Bundle.EMPTY
        val title =
            extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
                ?: fallbackTitle
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: ""
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim() ?: ""
        val summary = extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()?.trim() ?: ""
        val infoText = extras.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()?.trim() ?: ""
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim() ?: ""

        val primaryBody =
            when {
                bigText.isNotEmpty() -> bigText
                text.isNotEmpty() -> text
                subText.isNotEmpty() -> subText
                else -> ""
            }.take(MAX_BODY_CHARS)

        val detail =
            buildList {
                if (summary.isNotEmpty() && summary != title && summary != primaryBody) {
                    add(summary)
                }
                if (infoText.isNotEmpty() && infoText != title && infoText != primaryBody) {
                    add(infoText)
                }
                categoryLabel(notification.category)?.let { add(it) }
            }
                .distinct()
                .joinToString(" · ")
                .take(MAX_DETAIL_CHARS)

        val compactSubtitle =
            when {
                primaryBody.isEmpty() -> ""
                primaryBody == title -> ""
                else -> primaryBody.take(MAX_COMPACT_CHARS)
            }

        return NotificationLines(
            title = title,
            subtitle = primaryBody,
            detail = detail,
            compactSubtitle = compactSubtitle,
        )
    }

    fun mediaAlbum(metadata: MediaMetadata?): String {
        if (metadata == null) {
            return ""
        }
        return metadata.getString(MediaMetadata.METADATA_KEY_ALBUM)?.trim()?.take(MAX_DETAIL_CHARS)
            ?: ""
    }

    fun mediaCompactSubtitle(artist: String, album: String): String {
        return when {
            artist.isNotEmpty() -> artist.take(MAX_COMPACT_CHARS)
            album.isNotEmpty() -> album.take(MAX_COMPACT_CHARS)
            else -> ""
        }
    }

    fun batteryDetail(context: Context, level: Int): String {
        return if (level in 0..100) {
            context.getString(R.string.dynamic_island_battery_detail_level, level)
        } else {
            context.getString(R.string.dynamic_island_battery_detail_plugged)
        }
    }

    private fun categoryLabel(category: String?): String? {
        return when (category) {
            Notification.CATEGORY_MESSAGE -> "Message"
            Notification.CATEGORY_EMAIL -> "Email"
            Notification.CATEGORY_EVENT -> "Event"
            Notification.CATEGORY_PROMO -> "Promotion"
            Notification.CATEGORY_ALARM -> "Alarm"
            Notification.CATEGORY_ERROR -> "Error"
            Notification.CATEGORY_PROGRESS -> "Progress"
            Notification.CATEGORY_SOCIAL -> "Social"
            Notification.CATEGORY_RECOMMENDATION -> "Suggestion"
            Notification.CATEGORY_REMINDER -> "Reminder"
            Notification.CATEGORY_MISSED_CALL -> "Missed call"
            else -> null
        }
    }
}
