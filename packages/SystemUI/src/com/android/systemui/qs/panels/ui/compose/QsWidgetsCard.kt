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

import android.view.ContextThemeWrapper
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.systemui.qs.QsWidgetsCardView
import com.android.systemui.qs.panels.ui.compose.infinitegrid.verticalSquish
import com.android.systemui.res.R

/** Swipable legacy widgets card (media + torch/timer/calculator/camera) for Compose QS. */
@Composable
fun QsWidgetsCard(
    modifier: Modifier = Modifier,
    squishiness: () -> Float = { 1f },
    height: Dp? = null,
) {
    val context = LocalContext.current
    val cardHeight = height ?: dimensionResource(R.dimen.qs_controls_tile_height)
    AndroidView(
        modifier =
            modifier
                .fillMaxWidth()
                .height(cardHeight)
                .verticalSquish(squishiness),
        factory = {
            QsWidgetsCardView(
                ContextThemeWrapper(context, R.style.Theme_SystemUI_QuickSettings)
            )
        },
        update = { view -> view.updateColors() },
    )
}
