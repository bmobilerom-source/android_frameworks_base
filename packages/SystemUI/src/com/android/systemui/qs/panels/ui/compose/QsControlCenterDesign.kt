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
 * Visual tokens for the BMobile control-center row, aligned with the community
 * [Quick Settings UI design](https://www.figma.com/community/file/1533364475575417862):
 * frosted surfaces, wide media card, paired vertical brightness/volume pills, circular tiles.
 */
@Immutable
data class QsControlCenterDesign(
    val panelHeight: Dp = 176.dp,
    val rowSpacing: Dp = 12.dp,
    val mediaWeight: Float = 2.35f,
    val sliderWeight: Float = 0.72f,
    val sliderMaxWidth: Dp = 68.dp,
    val cardCornerRadius: Dp = 22.dp,
    val sliderCornerRadius: Dp = 30.dp,
    val surfaceTrack: Color = Color(0xFF3A3A3C),
    val surfaceFill: Color = Color(0xFF34C759),
    val surfaceFillMuted: Color = Color(0xFF34C759).copy(alpha = 0.72f),
    val labelOnTrack: Color = Color(0xFFF2F2F7),
    val iconOnFill: Color = Color.White,
    val onSurfaceIcon: Color = Color(0xFF1C1C1E),
    val mediaScrimTop: Color = Color.Black.copy(alpha = 0.08f),
    val mediaScrimBottom: Color = Color.Black.copy(alpha = 0.55f),
    val albumArtCornerRadius: Dp = 12.dp,
    val silentFill: Color = Color(0xFFFF453A),
    val vibrateFill: Color = Color(0xFF34C759).copy(alpha = 0.55f),
    val iconOnSilent: Color = Color.White,
    val iconOnVibrate: Color = Color.White,
) {
    val cardShape = RoundedCornerShape(cardCornerRadius)
    val sliderShape = RoundedCornerShape(sliderCornerRadius)
    val albumArtShape = RoundedCornerShape(albumArtCornerRadius)

    /** Stadium/capsule tile shape used in style 2 for wide labeled tiles. */
    val capsuleTileShape: RoundedCornerShape =
        RoundedCornerShape(CornerSize(percent = 50))
}

@Composable
fun rememberQsControlCenterDesign(): QsControlCenterDesign {
    val tokens = rememberQsSliderTokens()
    return QsControlCenterDesign(
        surfaceTrack = tokens.track,
        surfaceFill = tokens.fill,
        surfaceFillMuted = tokens.fillMuted,
        labelOnTrack = tokens.labelOnTrack,
        iconOnFill = tokens.iconOnFill,
        onSurfaceIcon = if (isSystemInDarkTheme()) Color(0xFF1C1C1E) else Color(0xFF2C2C2E),
        silentFill = tokens.silentFill,
        vibrateFill = tokens.vibrateFill,
        iconOnSilent = tokens.iconOnSilent,
        iconOnVibrate = tokens.iconOnVibrate,
    )
}
