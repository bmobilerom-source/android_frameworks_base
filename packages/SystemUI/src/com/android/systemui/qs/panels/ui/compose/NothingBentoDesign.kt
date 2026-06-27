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
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Tokens for the Nothing OS bento quick-settings layout (Wi‑Fi / mobile pills, large Bluetooth
 * square, circular utility row, pill brightness bar at the bottom).
 */
@Immutable
data class NothingBentoDesign(
    val tileHeight: Dp = 63.dp,
    val tileSpacing: Dp = 10.dp,
    val circleTileSize: Dp = 50.dp,
    val pillCornerRadius: Dp = 35.dp,
    val squareCornerRadius: Dp = 28.dp,
    val innerCircleSize: Dp = 47.dp,
    val brightnessBarHeight: Dp = 43.dp,
    val brightnessPillWidth: Dp = 52.dp,
    val barCornerRadius: Dp = 24.dp,
    val inactiveSurface: Color = Color(0xFF3A3A3C),
    val inactiveIcon: Color = Color(0xFFAEAEB2),
    val inactiveLabel: Color = Color(0xFF8E8E93),
    val activeSurface: Color = Color(0xFFE5E5EA),
    val activeIcon: Color = Color(0xFF1C1C1E),
    val activeLabel: Color = Color(0xFF1C1C1E),
    val trackSurface: Color = Color(0xFF3A3A3C),
    val trackFill: Color = Color(0xFF636366),
) {
    val pillShape = RoundedCornerShape(pillCornerRadius)
    val squareShape = RoundedCornerShape(squareCornerRadius)
    val capsuleShape = RoundedCornerShape(CornerSize(percent = 50))
    val barShape = RoundedCornerShape(barCornerRadius)
    val innerCircleShape = RoundedCornerShape(innerCircleSize / 2)
    val brightnessPillShape = RoundedCornerShape(brightnessBarHeight / 2)
}

@Composable
fun rememberNothingBentoDesign(): NothingBentoDesign {
    val tokens = rememberQsSliderTokens()
    return if (isSystemInDarkTheme()) {
        NothingBentoDesign(
            trackSurface = tokens.track,
            trackFill = tokens.fill,
            activeIcon = tokens.iconOnFill,
        )
    } else {
        NothingBentoDesign(
            inactiveSurface = tokens.track,
            inactiveIcon = Color(0xFF636366),
            inactiveLabel = Color(0xFF8E8E93),
            activeSurface = Color(0xFF1C1C1E),
            activeIcon = Color(0xFFF2F2F7),
            activeLabel = Color(0xFFF2F2F7),
            trackSurface = tokens.track,
            trackFill = tokens.fill,
        )
    }
}

internal fun isNothingBentoPillTile(spec: String): Boolean =
    spec in BENTO_PILL_TILE_SPECS

internal fun isNothingBentoSquareTile(spec: String): Boolean = spec == "bt"

private val BENTO_PILL_TILE_SPECS =
    setOf("internet", "wifi", "cell", "mobile", "hotspot", "night", "notes")
