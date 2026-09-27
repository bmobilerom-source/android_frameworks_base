/*
 * Copyright (C) 2026 BMobile
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package com.android.systemui.qs.panels.ui.compose

import android.content.Context
import android.os.SystemClock
import android.os.Vibrator
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.android.systemui.qs.QsTileHaptics

/** Press / tick / release haptics for custom QS brightness and volume sliders. */
class QsSliderHaptics(
    private val view: View,
    private val vibrator: Vibrator?,
) {
    private var lastTickMs = 0L

    fun onDragStart() {
        QsTileHaptics.performPress(view, vibrator)
    }

    fun onDragEnd() {
        QsTileHaptics.performRelease(vibrator)
    }

    fun onTap() {
        QsTileHaptics.performClick(view, vibrator)
    }

    fun maybeTickOnDrag() {
        val now = SystemClock.uptimeMillis()
        if (now - lastTickMs >= TICK_INTERVAL_MS) {
            lastTickMs = now
            QsTileHaptics.performTick(view.context, vibrator)
        }
    }

    private companion object {
        const val TICK_INTERVAL_MS = 45L
    }
}

@Composable
fun rememberQsSliderHaptics(): QsSliderHaptics {
    val view = LocalView.current
    val context = LocalContext.current
    val vibrator = remember { context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator }
    return remember(view, vibrator) { QsSliderHaptics(view, vibrator) }
}
