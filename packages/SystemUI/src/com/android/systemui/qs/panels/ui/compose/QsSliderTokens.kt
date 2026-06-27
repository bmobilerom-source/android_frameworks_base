/*
 * Copyright (C) 2026 BMobile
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

package com.android.systemui.qs.panels.ui.compose

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Shared brightness/volume slider palette for every QS style: charcoal (dark) or gray (light)
 * tracks, Material primary level fill, and contrasting labels/icons.
 */
@Immutable
data class QsSliderTokens(
    val track: Color,
    val fill: Color,
    val fillMuted: Color,
    val labelOnTrack: Color,
    val iconOnFill: Color,
    val silentFill: Color,
    val iconOnSilent: Color,
    val vibrateFill: Color,
    val iconOnVibrate: Color,
)

@Composable
fun rememberQsSliderTokens(): QsSliderTokens {
    val isDark = isSystemInDarkTheme()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    return if (isDark) {
        QsSliderTokens(
            track = Color(0xFF3A3A3C),
            fill = primary,
            fillMuted = primary.copy(alpha = 0.72f),
            labelOnTrack = Color(0xFFF2F2F7),
            iconOnFill = onPrimary,
            silentFill = Color(0xFFFF453A),
            iconOnSilent = Color.White,
            vibrateFill = primary.copy(alpha = 0.55f),
            iconOnVibrate = onPrimary,
        )
    } else {
        QsSliderTokens(
            track = Color(0xFFD1D1D6),
            fill = primary,
            fillMuted = primary.copy(alpha = 0.82f),
            labelOnTrack = Color(0xFF1C1C1E),
            iconOnFill = onPrimary,
            silentFill = Color(0xFFFF3B30),
            iconOnSilent = Color.White,
            vibrateFill = primary.copy(alpha = 0.72f),
            iconOnVibrate = onPrimary,
        )
    }
}
