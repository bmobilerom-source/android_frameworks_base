/*
 * Copyright (C) 2026 BMobile
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package com.android.systemui.qs.panels.ui.compose

import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/** Blocks parent shade scroll from stealing slider drags (matches [IosVerticalVolumeSlider]). */
private fun Modifier.qsSliderTouchIsolation(view: View): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            view.parent?.requestDisallowInterceptTouchEvent(true)
            waitForUpOrCancellation()
            view.parent?.requestDisallowInterceptTouchEvent(false)
        }
    }

fun Modifier.qsVerticalBrightnessGestures(
    view: View,
    enabled: Boolean,
    onTap: (y: Float, height: Float) -> Unit,
    onDragStart: () -> Unit,
    onDrag: (y: Float, height: Float) -> Unit,
    onDragEnd: () -> Unit,
): Modifier =
    this
        .qsSliderTouchIsolation(view)
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectVerticalDragGestures(
                onDragStart = { onDragStart() },
                onDragEnd = { onDragEnd() },
                onDragCancel = { onDragEnd() },
                onVerticalDrag = { change, _ ->
                    change.consume()
                    onDrag(change.position.y, size.height.toFloat())
                },
            )
        }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectTapGestures { offset -> onTap(offset.y, size.height.toFloat()) }
        }

fun Modifier.qsHorizontalBrightnessGestures(
    view: View,
    enabled: Boolean,
    onTap: (x: Float, width: Float) -> Unit,
    onDragStart: () -> Unit,
    onDrag: (x: Float, width: Float) -> Unit,
    onDragEnd: () -> Unit,
): Modifier =
    this
        .qsSliderTouchIsolation(view)
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectHorizontalDragGestures(
                onDragStart = { onDragStart() },
                onDragEnd = { onDragEnd() },
                onDragCancel = { onDragEnd() },
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    onDrag(change.position.x, size.width.toFloat())
                },
            )
        }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectTapGestures { offset -> onTap(offset.x, size.width.toFloat()) }
        }
