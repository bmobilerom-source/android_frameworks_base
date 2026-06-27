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

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.app.tracing.coroutines.launchTraced as launch
import com.android.systemui.brightness.shared.model.GammaBrightness
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.brightness.ui.viewmodel.Drag
import com.android.systemui.res.R
import com.android.systemui.utils.PolicyRestriction

@Composable
fun IosVerticalBrightnessSlider(
    brightnessViewModel: BrightnessSliderViewModel,
    modifier: Modifier = Modifier,
    design: QsControlCenterDesign = rememberQsControlCenterDesign(),
) {
    val view = LocalView.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sliderUi = rememberBrightnessSliderUiState(brightnessViewModel)
    val haptics = rememberQsSliderHaptics()
    val gamma = sliderUi.gamma
    val min = brightnessViewModel.minBrightness.value
    val max = brightnessViewModel.maxBrightness.value
    val restriction by
        brightnessViewModel.policyRestriction.collectAsStateWithLifecycle(
            initialValue = PolicyRestriction.NoRestriction
        )
    val isRestricted = restriction is PolicyRestriction.Restricted

    val fraction =
        if (max <= min) {
            0.5f
        } else {
            ((gamma - min).toFloat() / (max - min).toFloat()).coerceIn(0.08f, 1f)
        }
    val animFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(if (sliderUi.isDragging) 0 else 150),
        label = "BrightnessFraction",
    )
    val currentFraction = if (sliderUi.isDragging) fraction else animFraction

    fun gammaForY(y: Float, height: Float): Int {
        val clamped = (1f - y / height).coerceIn(0f, 1f)
        return (min + clamped * (max - min)).toInt().coerceIn(min, max)
    }

    val autoMode =
        try {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
            ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        } catch (_: Exception) {
            false
        }

    val trackBgColor = design.surfaceTrack
    val fillColor by animateColorAsState(
        if (autoMode) design.surfaceFillMuted else design.surfaceFill,
        label = "BrightnessFill",
    )
    val iconTint by animateColorAsState(design.iconOnFill, label = "BrightnessIconTint")
    val levelLabel = "${(currentFraction * 100f).toInt()}%"
    val iconRes =
        if (autoMode) R.drawable.ic_qs_brightness_auto_on else R.drawable.ic_qs_brightness_auto_off

    Box(
        modifier =
            modifier
                .fillMaxHeight()
                .clip(design.sliderShape)
                .background(trackBgColor)
                .qsVerticalBrightnessGestures(
                    view = view,
                    enabled = !isRestricted,
                    onTap = { y, height ->
                        if (isRestricted) {
                            (restriction as? PolicyRestriction.Restricted)?.let {
                                brightnessViewModel.showPolicyRestrictionDialog(it)
                            }
                            return@qsVerticalBrightnessGestures
                        }
                        val value = gammaForY(y, height)
                        sliderUi.onDragGamma(value)
                        haptics.onTap()
                        scope.launch {
                            brightnessViewModel.onDrag(Drag.Stopped(GammaBrightness(value)))
                        }
                        brightnessViewModel.emitBrightnessTouchForFalsing()
                    },
                    onDragStart = {
                        if (!isRestricted) {
                            sliderUi.onDragStart()
                            brightnessViewModel.setIsDragging(true)
                            haptics.onDragStart()
                        }
                    },
                    onDrag = { y, height ->
                        if (isRestricted) return@qsVerticalBrightnessGestures
                        val value = gammaForY(y, height)
                        sliderUi.onDragGamma(value)
                        haptics.maybeTickOnDrag()
                        scope.launch {
                            brightnessViewModel.onDrag(Drag.Dragging(GammaBrightness(value)))
                        }
                    },
                    onDragEnd = {
                        sliderUi.onDragEnd()
                        brightnessViewModel.setIsDragging(false)
                        haptics.onDragEnd()
                        brightnessViewModel.emitBrightnessTouchForFalsing()
                    },
                ),
    ) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .fillMaxHeight(currentFraction)
                    .align(Alignment.BottomCenter)
                    .background(fillColor, design.sliderShape)
        )

        BasicText(
            text = levelLabel,
            style =
                MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = design.labelOnTrack,
                ),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp),
        )

        Icon(
            painter = painterResource(iconRes),
            contentDescription = "Brightness",
            tint = iconTint,
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .size(22.dp),
        )
    }
}
