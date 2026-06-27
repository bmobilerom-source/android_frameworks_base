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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.qs.panels.ui.compose.infinitegrid.verticalSquish

/**
 * Nothing-styled iOS-like control row: wide media card + vertical brightness + volume pills using
 * monochrome Nothing tokens.
 */
@Composable
fun NothingIosControlPanel(
    brightnessViewModel: BrightnessSliderViewModel,
    modifier: Modifier = Modifier,
    squishiness: () -> Float = { 1f },
) {
    val design = rememberNothingIosDesign()
    val qsStyle = rememberQsIosStyle()
    val showWidgetsCard = qsStyle.showsQsWidgetsCardInControlPanel()
    val sliderWeight = if (showWidgetsCard) design.sliderWeight else 1f
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(design.panelHeight)
                .verticalSquish(squishiness),
        horizontalArrangement = Arrangement.spacedBy(design.rowSpacing),
    ) {
        if (showWidgetsCard) {
            Box(modifier = Modifier.weight(design.mediaWeight).fillMaxHeight()) {
                QsWidgetsCard(
                    modifier = Modifier.fillMaxWidth(),
                    squishiness = squishiness,
                )
            }
        }
        IosVerticalBrightnessSlider(
            brightnessViewModel = brightnessViewModel,
            modifier =
                Modifier.weight(sliderWeight)
                    .fillMaxHeight()
                    .widthIn(max = design.sliderMaxWidth),
            design = design,
        )
        IosVerticalVolumeSlider(
            modifier =
                Modifier.weight(sliderWeight)
                    .fillMaxHeight()
                    .widthIn(max = design.sliderMaxWidth),
            design = design,
        )
    }
}
