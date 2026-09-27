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

package com.android.systemui.qs

import android.content.Context
import android.os.SystemProperties
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View
import com.android.systemui.haptics.slider.SliderHaptics

object QsTileHaptics {
    private const val PRESS_HAPTIC_DURATION_MS = 140L
    private const val PRESS_HAPTIC_AMPLITUDE = 255
    private const val RELEASE_HAPTIC_DURATION_MS = 70L
    private const val RELEASE_HAPTIC_AMPLITUDE = 220
    private const val TICK_HAPTIC_DURATION_MS = 50L
    private const val TICK_HAPTIC_AMPLITUDE = 255
    private const val CLICK_HAPTIC_DURATION_MS = 90L
    private const val CLICK_HAPTIC_AMPLITUDE = 255

    fun isHapticEnabled(): Boolean =
        SystemProperties.getBoolean("sysui.qs.haptic", true)

    fun performPress(view: View, vibrator: Vibrator?) {
        if (!isHapticEnabled()) {
            return
        }
        val flags =
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING or
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
        val performed = view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS, flags)
        if (!performed) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK, flags)
        }
        vibrator?.vibrate(
            VibrationEffect.createOneShot(PRESS_HAPTIC_DURATION_MS, PRESS_HAPTIC_AMPLITUDE)
        )
    }

    fun performRelease(vibrator: Vibrator?) {
        if (!isHapticEnabled()) {
            return
        }
        vibrator?.vibrate(
            VibrationEffect.createOneShot(RELEASE_HAPTIC_DURATION_MS, RELEASE_HAPTIC_AMPLITUDE)
        )
    }

    /** Strong click used by ringer toggles and widget shortcuts. */
    fun performClick(view: View, vibrator: Vibrator?) {
        if (!isHapticEnabled()) {
            return
        }
        val flags =
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING or
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS, flags)
        vibrator?.vibrate(
            VibrationEffect.createOneShot(CLICK_HAPTIC_DURATION_MS, CLICK_HAPTIC_AMPLITUDE)
        )
    }

    /** Short tick while dragging brightness/volume sliders. */
    fun performTick(vibrator: Vibrator?) {
        performTick(null, vibrator)
    }

    /** Short tick while dragging brightness/volume sliders. */
    fun performTick(context: Context?, vibrator: Vibrator?) {
        if (!isHapticEnabled()) {
            return
        }
        val intensity = SliderHaptics.getIntensity(context)
        if (intensity == Vibrator.VIBRATION_INTENSITY_OFF) {
            return
        }
        val amplitude =
            when (intensity) {
                Vibrator.VIBRATION_INTENSITY_LOW -> 160
                Vibrator.VIBRATION_INTENSITY_HIGH -> 255
                else -> TICK_HAPTIC_AMPLITUDE
            }
        val durationMs =
            when (intensity) {
                Vibrator.VIBRATION_INTENSITY_LOW -> 35L
                Vibrator.VIBRATION_INTENSITY_HIGH -> 70L
                else -> TICK_HAPTIC_DURATION_MS
            }
        vibrator?.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
    }
}
