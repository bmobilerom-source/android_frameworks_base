/*
 * Copyright (C) 2025 The LineageOS Project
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

package com.android.systemui.statusbar.island

import android.graphics.Rect
import android.view.DisplayCutout

/** Where the pill is anchored inside the full-screen overlay. */
enum class IslandAnchor {
    /** Idle pill: geometric center of the display (legacy / bounds only). */
    SCREEN_CENTER,
    /** Active pill: horizontal center at the top edge. */
    TOP_CENTER,
}

/** Pixel offsets from [IslandAnchor]. */
data class IslandLayoutPosition(
    val anchor: IslandAnchor = IslandAnchor.TOP_CENTER,
    val offsetXPx: Int = 0,
    val offsetYPx: Int = 0,
)

/**
 * Cutout-aware layout for Dynamic Island.
 *
 * Crosshatch (Pixel 3 XL) reference: 1440x2960 px portrait, status bar 171 px tall, top cutout
 * roughly 516x171 px centered — screen center (~720, 1480) sits well below the notch.
 */
object IslandLayoutCalculator {
    private const val CUTOUT_CLEARANCE_PX = 8
    /** Extra drop below the cutout/status-bar lane so the pill sits visibly lower. */
    private const val ACTIVE_BELOW_CUTOUT_DP = 14f
    private const val COMPACT_PILL_DP = 40f

    fun compactPillSizePx(density: Float): Int {
        return (COMPACT_PILL_DP * density).toInt().coerceAtLeast(1)
    }

    fun compute(
        displayWidth: Int,
        displayHeight: Int,
        statusBarHeightPx: Int,
        cutout: DisplayCutout?,
        pillWidthPx: Int,
        pillHeightPx: Int,
        idle: Boolean,
        userOffsetXPx: Int,
        userOffsetYPx: Int,
        density: Float,
    ): IslandLayoutPosition {
        val baselineOffsetYPx = (ACTIVE_BELOW_CUTOUT_DP * density).toInt()
        val totalOffsetYPx = baselineOffsetYPx + userOffsetYPx
        if (displayWidth <= 0 || displayHeight <= 0) {
            return IslandLayoutPosition(
                anchor = if (idle) IslandAnchor.SCREEN_CENTER else IslandAnchor.TOP_CENTER,
                offsetXPx = userOffsetXPx,
                offsetYPx = totalOffsetYPx,
            )
        }

        return if (idle) {
            computeIdlePosition(
                displayWidth = displayWidth,
                statusBarHeightPx = statusBarHeightPx,
                cutout = cutout,
                pillWidthPx = pillWidthPx,
                pillHeightPx = pillHeightPx,
                userOffsetXPx = userOffsetXPx,
                userOffsetYPx = totalOffsetYPx,
            )
        } else {
            computeActivePosition(
                displayWidth = displayWidth,
                statusBarHeightPx = statusBarHeightPx,
                cutout = cutout,
                pillWidthPx = pillWidthPx,
                pillHeightPx = pillHeightPx,
                userOffsetXPx = userOffsetXPx,
                userOffsetYPx = totalOffsetYPx,
            )
        }
    }

    /** Idle pill sits in the cutout lane (top center), same as active — easier to spot than screen center. */
    private fun computeIdlePosition(
        displayWidth: Int,
        statusBarHeightPx: Int,
        cutout: DisplayCutout?,
        pillWidthPx: Int,
        pillHeightPx: Int,
        userOffsetXPx: Int,
        userOffsetYPx: Int,
    ): IslandLayoutPosition {
        return computeActivePosition(
            displayWidth = displayWidth,
            statusBarHeightPx = statusBarHeightPx,
            cutout = cutout,
            pillWidthPx = pillWidthPx,
            pillHeightPx = pillHeightPx,
            userOffsetXPx = userOffsetXPx,
            userOffsetYPx = userOffsetYPx,
        )
    }

    private fun computeActivePosition(
        displayWidth: Int,
        statusBarHeightPx: Int,
        cutout: DisplayCutout?,
        pillWidthPx: Int,
        pillHeightPx: Int,
        userOffsetXPx: Int,
        userOffsetYPx: Int,
    ): IslandLayoutPosition {
        val cutoutBottom = cutoutBottomPx(cutout, statusBarHeightPx)
        // Allow the pill to sit partly below the status bar after clearing the cutout.
        val belowBarSlackPx = pillHeightPx.coerceAtLeast(CUTOUT_CLEARANCE_PX * 2)
        val maxTop = (statusBarHeightPx + belowBarSlackPx - pillHeightPx).coerceAtLeast(0)
        var topY =
            (cutoutBottom + CUTOUT_CLEARANCE_PX)
                .coerceAtLeast(cutoutBottom)
                .coerceIn(0, maxTop)

        // If a wide expanded pill still intersects the cutout horizontally, drop below it.
        val centerX = displayWidth / 2
        val centerY = topY + pillHeightPx / 2
        val adjustedCenterY =
            resolveCenterClearOfCutout(
                centerX = centerX,
                centerY = centerY,
                pillWidthPx = pillWidthPx,
                pillHeightPx = pillHeightPx,
                cutout = cutout,
                displayHeight = Int.MAX_VALUE,
            )
        topY = (adjustedCenterY - pillHeightPx / 2).coerceAtLeast(cutoutBottom)

        return IslandLayoutPosition(
            anchor = IslandAnchor.TOP_CENTER,
            offsetXPx = userOffsetXPx,
            offsetYPx = topY.coerceAtLeast(0) + userOffsetYPx,
        )
    }

    private fun resolveCenterClearOfCutout(
        centerX: Int,
        centerY: Int,
        pillWidthPx: Int,
        pillHeightPx: Int,
        cutout: DisplayCutout?,
        displayHeight: Int,
    ): Int {
        val halfH = pillHeightPx / 2
        val minY = halfH
        val maxY =
            if (displayHeight == Int.MAX_VALUE) {
                centerY + pillHeightPx * 4
            } else {
                (displayHeight - halfH).coerceAtLeast(halfH)
            }

        val cutoutRects = collectCutoutRects(cutout)
        if (cutoutRects.isEmpty()) {
            return centerY.coerceIn(minY, maxY)
        }

        var y = centerY
        val pillRect = rectForCenter(centerX, y, pillWidthPx, pillHeightPx)
        if (!intersectsAny(pillRect, cutoutRects)) {
            return y.coerceIn(minY, maxY)
        }

        val cutoutBottom = cutoutRects.maxOf { it.bottom }
        y = cutoutBottom + halfH + CUTOUT_CLEARANCE_PX
        return y.coerceIn(minY, maxY)
    }

    private fun cutoutBottomPx(cutout: DisplayCutout?, statusBarHeightPx: Int): Int {
        if (cutout == null) {
            return 0
        }
        val top = cutout.boundingRectTop
        if (!top.isEmpty) {
            return top.bottom
        }
        if (cutout.safeInsetTop > 0) {
            return cutout.safeInsetTop.coerceAtMost(statusBarHeightPx)
        }
        return 0
    }

    private fun collectCutoutRects(cutout: DisplayCutout?): List<Rect> {
        if (cutout == null) {
            return emptyList()
        }
        return cutout.boundingRects.map { bounds -> Rect(bounds) }
    }

    private fun rectForCenter(cx: Int, cy: Int, widthPx: Int, heightPx: Int): Rect {
        val halfW = widthPx / 2
        val halfH = heightPx / 2
        return Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
    }

    private fun intersectsAny(pill: Rect, cutouts: List<Rect>): Boolean {
        return cutouts.any { Rect.intersects(pill, it) }
    }

    /** Screen-space bounds of the pill for WM touchable-region clipping. */
    fun computePillBounds(
        displayWidth: Int,
        displayHeight: Int,
        layout: IslandLayoutPosition,
        pillWidthPx: Int,
        pillHeightPx: Int,
    ): Rect {
        if (displayWidth <= 0 || displayHeight <= 0) {
            return Rect()
        }
        val halfW = pillWidthPx / 2
        val halfH = pillHeightPx / 2
        return when (layout.anchor) {
            IslandAnchor.SCREEN_CENTER -> {
                val cx = displayWidth / 2 + layout.offsetXPx
                val cy = displayHeight / 2 + layout.offsetYPx
                Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
            }
            IslandAnchor.TOP_CENTER -> {
                val cx = displayWidth / 2 + layout.offsetXPx
                val top = layout.offsetYPx
                Rect(cx - halfW, top, cx + halfW, top + pillHeightPx)
            }
        }
    }
}
