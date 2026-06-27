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

/** Visual tokens for the Material labeled QS layout (reference green-on-black grid). */
@Immutable
data class MaterialLabeledDesign(
    val tileHeight: Dp = 76.dp,
    val tileCornerRadius: Dp = 16.dp,
    val tileSpacing: Dp = 10.dp,
    val brightnessBarHeight: Dp = 48.dp,
    val brightnessBarCornerRadius: Dp = 24.dp,
    val brightnessAccessorySpacing: Dp = 10.dp,
    val accessoryButtonSize: Dp = 44.dp,
    val floatingButtonSize: Dp = 48.dp,
    val floatingButtonSpacing: Dp = 12.dp,
    val inactiveSurface: Color = Color(0xFF3A3A3C),
    val inactiveLabel: Color = Color(0xFFF2F2F7),
    val inactiveSecondary: Color = Color(0xFF8E8E93),
    val trackSurface: Color = Color(0xFF3A3A3C),
    val settingsButtonSurface: Color = Color(0xFF3A3A3C),
    val settingsButtonIcon: Color = Color(0xFFF2F2F7),
) {
    val tileShape = RoundedCornerShape(tileCornerRadius)
    val barShape = RoundedCornerShape(brightnessBarCornerRadius)
}

@Composable
fun rememberMaterialLabeledDesign(): MaterialLabeledDesign {
    val tokens = rememberQsSliderTokens()
    if (!isSystemInDarkTheme()) {
        return MaterialLabeledDesign(
            inactiveSurface = tokens.track,
            inactiveLabel = tokens.labelOnTrack,
            inactiveSecondary = Color(0xFF48484A),
            trackSurface = tokens.track,
            settingsButtonSurface = tokens.track,
            settingsButtonIcon = tokens.labelOnTrack,
        )
    }
    return MaterialLabeledDesign(
        inactiveSurface = tokens.track,
        trackSurface = tokens.track,
        settingsButtonSurface = tokens.track,
    )
}

@Composable
fun MaterialLabeledDesign.activeFill(): Color = MaterialTheme.colorScheme.primary

@Composable
fun MaterialLabeledDesign.activeIconOnFill(): Color = MaterialTheme.colorScheme.onPrimary

@Composable
fun MaterialLabeledDesign.inactiveIconTint(): Color =
    if (isSystemInDarkTheme()) {
        MaterialTheme.colorScheme.primary
    } else {
        // Dark green on light gray — primary can be too pale for WCAG on inactive tiles.
        Color(0xFF248A3D)
    }
