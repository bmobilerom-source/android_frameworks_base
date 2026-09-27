/*
 * Copyright (C) 2026 BMobile
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 */

package com.android.systemui.haptics.slider

import android.app.ActivityThread
import android.content.Context
import android.os.UserHandle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings

/** User-facing slider haptic intensity (Settings.System.SLIDER_HAPTICS_INTENSITY). */
object SliderHaptics {
    const val DEFAULT_INTENSITY: Int = Vibrator.VIBRATION_INTENSITY_MEDIUM

    fun getIntensity(context: Context?): Int {
        val resolver = context?.contentResolver ?: ActivityThread.currentApplication()?.contentResolver
        if (resolver == null) {
            return DEFAULT_INTENSITY
        }
        return Settings.System.getIntForUser(
                resolver,
                Settings.System.SLIDER_HAPTICS_INTENSITY,
                DEFAULT_INTENSITY,
                UserHandle.USER_CURRENT)
            .coerceIn(Vibrator.VIBRATION_INTENSITY_OFF, Vibrator.VIBRATION_INTENSITY_HIGH)
    }

    fun isEnabled(context: Context?): Boolean = getIntensity(context) > Vibrator.VIBRATION_INTENSITY_OFF

    fun dragEffect(intensity: Int): VibrationEffect? {
        return when (intensity) {
            Vibrator.VIBRATION_INTENSITY_LOW ->
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
            Vibrator.VIBRATION_INTENSITY_MEDIUM ->
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
            Vibrator.VIBRATION_INTENSITY_HIGH ->
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
            else -> null
        }
    }

    fun edgeEffect(intensity: Int): VibrationEffect? {
        return when (intensity) {
            Vibrator.VIBRATION_INTENSITY_LOW ->
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
            Vibrator.VIBRATION_INTENSITY_MEDIUM,
            Vibrator.VIBRATION_INTENSITY_HIGH ->
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
            else -> null
        }
    }
}
