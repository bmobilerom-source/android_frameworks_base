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

import android.service.quicksettings.Tile.STATE_ACTIVE
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.android.systemui.qs.panels.ui.compose.infinitegrid.TileColors

/** Active = full primary fill; inactive = charcoal tile with primary-tinted icons. */
@Composable
internal fun materialLabeledTileColors(
    state: Int,
    design: MaterialLabeledDesign = rememberMaterialLabeledDesign(),
): TileColors {
    val colorScheme = MaterialTheme.colorScheme
    return if (state == STATE_ACTIVE) {
        TileColors(
            background = colorScheme.primary,
            iconBackground = colorScheme.primary,
            label = colorScheme.onPrimary,
            secondaryLabel = colorScheme.onPrimary,
            icon = colorScheme.onPrimary,
        )
    } else {
        TileColors(
            background = design.inactiveSurface,
            iconBackground = design.inactiveSurface,
            label = design.inactiveLabel,
            secondaryLabel = design.inactiveSecondary,
            icon = design.inactiveIconTint(),
        )
    }
}
