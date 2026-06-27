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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.qs.panels.ui.compose.infinitegrid.SmallTileContent
import com.android.systemui.qs.panels.ui.compose.infinitegrid.TileColors
import com.android.systemui.qs.panels.ui.viewmodel.TileUiState

@Composable
internal fun nothingBentoBluetoothColors(
    state: Int,
    design: NothingBentoDesign = rememberNothingBentoDesign(),
): TileColors {
    val isActive = state == STATE_ACTIVE
    val colorScheme = MaterialTheme.colorScheme
    return TileColors(
        background = design.inactiveSurface,
        iconBackground = if (isActive) colorScheme.primaryContainer else design.inactiveSurface,
        label = if (isActive) colorScheme.onPrimaryContainer else design.inactiveLabel,
        secondaryLabel = if (isActive) colorScheme.onPrimaryContainer else design.inactiveLabel,
        icon = if (isActive) colorScheme.onPrimaryContainer else design.inactiveIcon,
    )
}

@Composable
internal fun nothingBentoTileColors(
    state: Int,
    design: NothingBentoDesign = rememberNothingBentoDesign(),
): TileColors {
    val isActive = state == STATE_ACTIVE
    val colorScheme = MaterialTheme.colorScheme
    return TileColors(
        background = if (isActive) colorScheme.primaryContainer else design.inactiveSurface,
        iconBackground = if (isActive) colorScheme.primaryContainer else design.inactiveSurface,
        label = if (isActive) colorScheme.onPrimaryContainer else design.inactiveLabel,
        secondaryLabel = if (isActive) colorScheme.onPrimaryContainer else design.inactiveLabel,
        icon = if (isActive) colorScheme.onPrimaryContainer else design.inactiveIcon,
    )
}

/** Horizontal pill used for Wi‑Fi, mobile data, and similar wide connectivity tiles. */
@Composable
internal fun NothingBentoPillTileContent(
    uiState: TileUiState,
    icon: Icon,
    colors: TileColors,
    design: NothingBentoDesign = rememberNothingBentoDesign(),
) {
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SmallTileContent(icon = icon, color = colors.icon, size = { design.circleTileSize * 0.5f })
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            BasicText(
                text = uiState.label,
                style = MaterialTheme.typography.labelLarge,
                color = { colors.label },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!uiState.secondaryLabel.isNullOrEmpty()) {
                BasicText(
                    text = uiState.secondaryLabel ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = { colors.secondaryLabel },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Large rounded-square Bluetooth tile with a centered circular icon (Nothing bento layout). */
@Composable
internal fun NothingBentoBluetoothTileContent(
    uiState: TileUiState,
    icon: Icon,
    colors: TileColors,
    design: NothingBentoDesign = rememberNothingBentoDesign(),
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier =
                Modifier.size(design.innerCircleSize)
                    .clip(design.innerCircleShape)
                    .background(colors.iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            SmallTileContent(
                icon = icon,
                color = colors.icon,
                size = { 24.dp },
                modifier = Modifier.align(Alignment.Center),
            )
        }
        BasicText(
            text = uiState.label,
            style = MaterialTheme.typography.labelMedium,
            color = { colors.label },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (!uiState.secondaryLabel.isNullOrEmpty()) {
            BasicText(
                text = uiState.secondaryLabel ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = { colors.secondaryLabel },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
