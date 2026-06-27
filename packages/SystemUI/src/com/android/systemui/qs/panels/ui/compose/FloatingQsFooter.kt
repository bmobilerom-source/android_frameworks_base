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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.android.compose.animation.Expandable
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.qs.footer.ui.viewmodel.FooterActionsButtonViewModel
import com.android.systemui.qs.footer.ui.viewmodel.FooterActionsViewModel
import com.android.systemui.qs.panels.ui.compose.toolbar.EditModeButton
import com.android.systemui.qs.panels.ui.viewmodel.toolbar.EditModeButtonViewModel
import com.android.systemui.qs.ui.compose.borderOnFocus

/** Floating edit + settings + power buttons at the bottom-right of expanded QS. */
@Composable
fun FloatingQsFooter(
    viewModel: FooterActionsViewModel,
    modifier: Modifier = Modifier,
    design: MaterialLabeledDesign = rememberMaterialLabeledDesign(),
    editModeButtonViewModelFactory: EditModeButtonViewModel.Factory? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    Row(
        modifier = modifier.padding(end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(design.floatingButtonSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        editModeButtonViewModelFactory?.let { factory ->
            Box(
                modifier =
                    Modifier.size(design.floatingButtonSize)
                        .clip(CircleShape)
                        .background(design.settingsButtonSurface),
                contentAlignment = Alignment.Center,
            ) {
                EditModeButton(
                    viewModelFactory = factory,
                    iconTint = design.settingsButtonIcon,
                    modifier = Modifier.size(design.floatingButtonSize),
                )
            }
        }
        MaterialLabeledFooterButton(
            model = viewModel.settings,
            backgroundColor = design.settingsButtonSurface,
            iconTint = design.settingsButtonIcon,
            modifier = Modifier.size(design.floatingButtonSize),
        )
        viewModel.power?.let { power ->
            MaterialLabeledFooterButton(
                model = power,
                backgroundColor = primary,
                iconTint = onPrimary,
                modifier = Modifier.size(design.floatingButtonSize),
            )
        }
    }
}

@Composable
private fun MaterialLabeledFooterButton(
    model: FooterActionsButtonViewModel,
    backgroundColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
) {
    Expandable(
        color = backgroundColor,
        shape = CircleShape,
        onClick = model.onClick,
        onLongClick = model.onLongClick,
        modifier =
            modifier.borderOnFocus(
                color = MaterialTheme.colorScheme.secondary,
                CornerSize(percent = 50),
            ),
    ) {
        Icon(model.icon, tint = iconTint, modifier = Modifier.size(22.dp))
    }
}
