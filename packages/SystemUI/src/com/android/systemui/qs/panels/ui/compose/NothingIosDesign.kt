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
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Monochrome Nothing palette applied to the iOS-like control-center row (media card + vertical
 * brightness/volume pills). Inspired by community concepts such as
 * [r/NothingTech iOS-like control center](https://www.reddit.com/r/NothingTech/comments/1ch0enl/).
 */
@Composable
fun rememberNothingIosDesign(): QsControlCenterDesign {
    val tokens = rememberQsSliderTokens()
    return QsControlCenterDesign(
        panelHeight = 168.dp,
        rowSpacing = 10.dp,
        cardCornerRadius = 20.dp,
        sliderCornerRadius = 28.dp,
        surfaceTrack = tokens.track,
        surfaceFill = tokens.fill,
        surfaceFillMuted = tokens.fillMuted,
        labelOnTrack = tokens.labelOnTrack,
        iconOnFill = tokens.iconOnFill,
        onSurfaceIcon = if (isSystemInDarkTheme()) Color(0xFF1C1C1E) else Color(0xFF2C2C2E),
        mediaScrimTop = Color.Black.copy(alpha = 0.06f),
        mediaScrimBottom = Color.Black.copy(alpha = 0.5f),
        silentFill = tokens.silentFill,
        vibrateFill = tokens.vibrateFill,
        iconOnSilent = tokens.iconOnSilent,
        iconOnVibrate = tokens.iconOnVibrate,
    )
}
