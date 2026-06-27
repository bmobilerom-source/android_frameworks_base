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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Visual tokens for the Nothing OS 3-inspired control center:
 * compact circular 1×1 tiles, rounded 2×-span tiles, thick bottom brightness bar, and a
 * horizontal ringer strip (silent / vibrate / ring).
 *
 * Reference: [Nothing OS 3 QS sizing discussion](https://nothing.community/d/22719-sizing-of-quick-settings-panel)
 */
@Immutable
data class NothingOsDesign(
    val tileHeight: Dp = 58.dp,
    val tileSpacing: Dp = 8.dp,
    val iconTileSize: Dp = 56.dp,
    val wideTileCornerRadius: Dp = 24.dp,
    val bottomBarSpacing: Dp = 10.dp,
    val brightnessBarHeight: Dp = 52.dp,
    val ringerStripHeight: Dp = 44.dp,
    val barCornerRadius: Dp = 26.dp,
    val adaptiveButtonSize: Dp = 44.dp,
    val surfaceTrack: Color = Color.White.copy(alpha = 0.12f),
    val surfaceFill: Color = Color.White.copy(alpha = 0.90f),
    val surfaceFillActive: Color = Color.White.copy(alpha = 1f),
    val onSurfaceMuted: Color = Color.White.copy(alpha = 0.55f),
    val onSurfaceIcon: Color = Color(0xFF1C1C1E),
    val segmentActive: Color = Color.White.copy(alpha = 0.22f),
) {
    val wideTileShape = RoundedCornerShape(wideTileCornerRadius)
    val barShape = RoundedCornerShape(barCornerRadius)
    val adaptiveButtonShape = RoundedCornerShape(adaptiveButtonSize / 2)
}

@Composable
fun rememberNothingOsDesign(): NothingOsDesign {
    val tokens = rememberQsSliderTokens()
    return NothingOsDesign(
        surfaceTrack = tokens.track,
        surfaceFill = tokens.fill,
        surfaceFillActive = tokens.fill,
        onSurfaceMuted = tokens.labelOnTrack.copy(alpha = 0.65f),
        onSurfaceIcon = tokens.iconOnFill,
        segmentActive = tokens.fill.copy(alpha = 0.35f),
    )
}
