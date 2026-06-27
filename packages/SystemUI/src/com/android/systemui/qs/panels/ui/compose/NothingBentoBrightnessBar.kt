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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.android.systemui.brightness.ui.compose.BrightnessSliderContainer
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.res.R

/** Bottom brightness bar with a pill-shaped sun handle on the left (Nothing bento screenshot). */
@Composable
fun NothingBentoBottomBar(
    brightnessViewModel: BrightnessSliderViewModel,
    modifier: Modifier = Modifier,
    design: NothingBentoDesign = rememberNothingBentoDesign(),
) {
    val sliderTokens = rememberQsSliderTokens()
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(design.brightnessBarHeight)
                .clip(design.barShape)
                .background(design.trackSurface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier.padding(start = 4.dp)
                    .width(design.brightnessPillWidth)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp)
                    .clip(design.brightnessPillShape)
                    .background(design.trackFill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_brightness_medium),
                contentDescription = null,
                tint = sliderTokens.iconOnFill,
                modifier = Modifier.size(22.dp),
            )
        }
        BrightnessSliderContainer(
            viewModel = brightnessViewModel,
            modifier = Modifier.weight(1f).fillMaxHeight().padding(end = 6.dp),
            containerColor = design.trackSurface,
        )
    }
}
