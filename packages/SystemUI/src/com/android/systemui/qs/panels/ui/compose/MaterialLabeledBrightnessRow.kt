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

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.app.tracing.coroutines.launchTraced as launch
import com.android.systemui.brightness.shared.model.GammaBrightness
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.brightness.ui.viewmodel.Drag
import com.android.systemui.qs.panels.ui.compose.infinitegrid.verticalSquish
import com.android.systemui.res.R
import com.android.systemui.utils.PolicyRestriction

/** Top brightness capsule: primary fill tracks level, sun icon on the left, accessory on the right. */
@Composable
fun MaterialLabeledBrightnessRow(
    brightnessViewModel: BrightnessSliderViewModel,
    modifier: Modifier = Modifier,
    squishiness: () -> Float = { 1f },
    design: MaterialLabeledDesign = rememberMaterialLabeledDesign(),
) {
    val sliderTokens = rememberQsSliderTokens()
    val activeFill = design.activeFill()
    val activeIcon = design.activeIconOnFill()
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(design.brightnessBarHeight)
                .verticalSquish(squishiness),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MaterialLabeledBrightnessTrack(
            viewModel = brightnessViewModel,
            design = design,
            sliderTokens = sliderTokens,
            activeFill = activeFill,
            activeIcon = activeIcon,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        Box(
            modifier = Modifier.fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            MaterialLabeledAccessoryButton(
                design = design,
                modifier =
                    Modifier.padding(start = design.brightnessAccessorySpacing)
                        .size(design.accessoryButtonSize),
            )
        }
    }
}

@Composable
private fun MaterialLabeledBrightnessTrack(
    viewModel: BrightnessSliderViewModel,
    design: MaterialLabeledDesign,
    sliderTokens: QsSliderTokens,
    activeFill: Color,
    activeIcon: Color,
    modifier: Modifier = Modifier,
) {
    val sliderUi = rememberBrightnessSliderUiState(viewModel)
    val haptics = rememberQsSliderHaptics()
    val gamma = sliderUi.gamma
    val min = viewModel.minBrightness.value
    val max = viewModel.maxBrightness.value
    val fraction =
        if (max <= min) {
            0.5f
        } else {
            ((gamma - min).toFloat() / (max - min).toFloat()).coerceIn(0.08f, 1f)
        }
    val coroutineScope = rememberCoroutineScope()
    val view = LocalView.current
    val restriction by
        viewModel.policyRestriction.collectAsStateWithLifecycle(
            initialValue = PolicyRestriction.NoRestriction
        )
    val isRestricted = restriction is PolicyRestriction.Restricted

    fun gammaForX(x: Float, width: Float): Int {
        val clamped = (x / width).coerceIn(0f, 1f)
        return (min + clamped * (max - min)).toInt().coerceIn(min, max)
    }

    Box(
        modifier =
            modifier
                .clip(design.barShape)
                .background(sliderTokens.track)
                .qsHorizontalBrightnessGestures(
                    view = view,
                    enabled = !isRestricted,
                    onTap = { x, width ->
                        if (isRestricted) {
                            (restriction as? PolicyRestriction.Restricted)?.let {
                                viewModel.showPolicyRestrictionDialog(it)
                            }
                            return@qsHorizontalBrightnessGestures
                        }
                        val value = gammaForX(x, width)
                        sliderUi.onDragGamma(value)
                        haptics.onTap()
                        coroutineScope.launch {
                            viewModel.onDrag(Drag.Stopped(GammaBrightness(value)))
                        }
                        viewModel.emitBrightnessTouchForFalsing()
                    },
                    onDragStart = {
                        if (!isRestricted) {
                            sliderUi.onDragStart()
                            viewModel.setIsDragging(true)
                            haptics.onDragStart()
                        }
                    },
                    onDrag = { x, width ->
                        if (isRestricted) return@qsHorizontalBrightnessGestures
                        val value = gammaForX(x, width)
                        sliderUi.onDragGamma(value)
                        haptics.maybeTickOnDrag()
                        coroutineScope.launch {
                            viewModel.onDrag(Drag.Dragging(GammaBrightness(value)))
                        }
                    },
                    onDragEnd = {
                        sliderUi.onDragEnd()
                        viewModel.setIsDragging(false)
                        haptics.onDragEnd()
                        viewModel.emitBrightnessTouchForFalsing()
                    },
                ),
    ) {
        Box(
            modifier =
                Modifier.align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .clip(design.barShape)
                    .background(activeFill),
        )
        Box(
            modifier = Modifier.padding(start = 14.dp).size(28.dp).align(Alignment.CenterStart),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_brightness_medium),
                contentDescription = null,
                tint = activeIcon,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun MaterialLabeledAccessoryButton(
    design: MaterialLabeledDesign,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Box(
        modifier =
            modifier
                .clip(CircleShape)
                .background(design.settingsButtonSurface)
                .clickable {
                    context.startActivity(
                        Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK
                        )
                    )
                }
                .semantics { role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_settings),
            contentDescription = null,
            tint = design.settingsButtonIcon,
            modifier = Modifier.size(22.dp),
        )
    }
}
