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

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import com.android.systemui.custom.SystemAnimationEffects
import com.android.systemui.qs.QsTileHaptics
import android.os.SystemProperties
import android.os.Vibrator

@Composable
fun QsTilePressHapticEffect(interactionSource: MutableInteractionSource) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val vibrator = remember(context) { context.getSystemService(Vibrator::class.java) }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press ->
                    performComposePressHaptic(view, haptic, vibrator)
                is PressInteraction.Release -> QsTileHaptics.performRelease(vibrator)
                is PressInteraction.Cancel -> Unit
            }
        }
    }
}

private fun performComposePressHaptic(
    view: android.view.View,
    haptic: HapticFeedback,
    vibrator: Vibrator?,
) {
    if (!QsTileHaptics.isHapticEnabled()) {
        return
    }
    QsTileHaptics.performPress(view, vibrator)
    // Compose layer + direct vibrator — stronger feedback than click alone.
    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
}

@Composable
fun Modifier.qsTilePressScale(interactionSource: InteractionSource): Modifier {
    val context = LocalContext.current
    val enabled =
        remember(context) {
            SystemProperties.getBoolean("sysui.qs.advanced_physics", true) &&
                SystemAnimationEffects.isQsTilePhysicsEnabled(context)
        }
    val pressScale =
        remember(context) { SystemAnimationEffects.getQsTilePressScale(context) }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by
        animateFloatAsState(
            targetValue = if (enabled && isPressed) pressScale else 1f,
            animationSpec = tween(durationMillis = if (isPressed) 80 else 380),
            label = "QsTilePressScale",
        )
    val alpha by
        animateFloatAsState(
            targetValue = if (enabled && isPressed) 0.72f else 1f,
            animationSpec = tween(durationMillis = if (isPressed) 80 else 380),
            label = "QsTilePressAlpha",
        )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.alpha = alpha
    }
}
