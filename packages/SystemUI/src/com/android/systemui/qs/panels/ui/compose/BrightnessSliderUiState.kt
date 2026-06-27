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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel

/** Local slider state while the user drags (temporary brightness does not emit on [BrightnessSliderViewModel.currentBrightness]). */
data class BrightnessSliderUiState(
    val gamma: Int,
    val isDragging: Boolean,
    val onDragStart: () -> Unit,
    val onDragGamma: (Int) -> Unit,
    val onDragEnd: () -> Unit,
)

@Composable
fun rememberBrightnessSliderUiState(viewModel: BrightnessSliderViewModel): BrightnessSliderUiState {
    val modelGamma = viewModel.currentBrightness.value
    var displayGamma by remember { mutableIntStateOf(modelGamma) }
    var dragging by remember { mutableStateOf(false) }

    LaunchedEffect(modelGamma) {
        if (!dragging) {
            displayGamma = modelGamma
        }
    }

    return BrightnessSliderUiState(
        gamma = displayGamma,
        isDragging = dragging,
        onDragStart = { dragging = true },
        onDragGamma = { displayGamma = it },
        onDragEnd = { dragging = false },
    )
}
