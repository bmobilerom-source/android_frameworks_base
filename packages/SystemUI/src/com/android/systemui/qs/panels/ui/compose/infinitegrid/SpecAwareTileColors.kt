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

package com.android.systemui.qs.panels.ui.compose.infinitegrid

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.android.systemui.res.R

/**
 * Per-tile active colors aligned with [com.android.systemui.qs.tileimpl.QSTileViewImpl] and
 * legacy widget warning tokens ([R.color.qs_controls_warning_tile_color_*]).
 */
internal object SpecAwareTileColors {
    private val PastelRed = Color(0xFFE6294F)
    private val PastelBlue = Color(0xFF0E67AB)
    private val OnSpecActive = Color.White

    @Composable
    fun activeBackgroundForSpec(spec: String): Color? {
        val warningTile = warningTileColor()
        return when (spec) {
            // Torch uses Monet tertiary warning fill (matches legacy QsControlsView widgets).
            "flashlight" -> warningTile
            // Privacy sensors — fixed pastel red for visibility on all QS styles.
            "mictoggle", "cameratoggle", "location" -> PastelRed
            // Connectivity family.
            "sync",
            "cell",
            "internet",
            "wifi",
            "mobile_data",
            "hotspot",
            "data_saver",
            "airplane" -> PastelBlue
            else -> null
        }
    }

    @Composable
    fun warningTileColor(): Color {
        val context = LocalContext.current
        val resId =
            if (isSystemInDarkTheme()) {
                R.color.qs_controls_warning_tile_color_dark
            } else {
                R.color.qs_controls_warning_tile_color_light
            }
        return Color(context.getColor(resId))
    }

    @Composable
    fun onActiveContentColor(spec: String): Color {
        return if (activeBackgroundForSpec(spec) != null) {
            OnSpecActive
        } else {
            MaterialTheme.colorScheme.onPrimary
        }
    }
}
