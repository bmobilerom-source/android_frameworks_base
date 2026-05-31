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

/**
 * Shared dp sizing for the island pill so Compose layout and touch-region math stay aligned.
 * Values are in dp (float).
 */
object IslandLayoutSizes {
    const val COMPACT_DP = 34f
    const val IDLE_DP = 40f
    const val EXPANDED_MAX_DP = 300f

    fun openedHeightDp(
        content: IslandContent,
        additionalNotificationCount: Int,
        idle: Boolean,
    ): Float {
        if (idle) {
            return IDLE_DP
        }
        val twoLine = content.compactSubtitle.isNotEmpty()
        val badge = additionalNotificationCount > 0
        val mediaArt =
            content.type == IslandContentType.MEDIA && content.albumArtDrawable != null
        return when {
            mediaArt && twoLine -> 54f
            mediaArt -> 48f
            twoLine && badge -> 56f
            twoLine -> 50f
            badge -> 44f
            content.type == IslandContentType.CALL -> 46f
            else -> COMPACT_DP
        }.coerceAtLeast(COMPACT_DP)
    }

    fun expandedMinHeightDp(
        content: IslandContent,
        settingsHeightDp: Int,
        additionalNotificationCount: Int,
    ): Float {
        val userMin = settingsHeightDp.toFloat().coerceAtLeast(120f)
        // Header (art + title + close) + footer actions + vertical padding.
        var height = 168f
        when (content.type) {
            IslandContentType.NOTIFICATION -> {
                height += 52f
                if (content.subtitle.isNotEmpty()) {
                    height += 36f
                }
                if (content.detail.isNotEmpty()) {
                    height += 22f
                }
                if (content.actions.isNotEmpty()) {
                    height += 44f
                }
            }
            IslandContentType.MEDIA -> {
                height += if (content.albumArtDrawable != null) 72f else 56f
            }
            IslandContentType.CALL -> {
                height += 64f
            }
            IslandContentType.BATTERY -> {
                height += 48f
            }
            IslandContentType.NONE -> Unit
        }
        if (additionalNotificationCount > 0) {
            height += 10f
        }
        return height.coerceAtLeast(userMin).coerceAtMost(EXPANDED_MAX_DP)
    }

    fun openedWidthDp(settingsWidthDp: Int, content: IslandContent): Float {
        val base = settingsWidthDp.toFloat().coerceAtLeast(COMPACT_DP)
        val twoLine = content.compactSubtitle.isNotEmpty()
        return when {
            content.type == IslandContentType.MEDIA && content.albumArtDrawable != null ->
                base.coerceAtLeast(140f)
            twoLine -> base.coerceAtLeast(128f)
            else -> base
        }
    }
}
