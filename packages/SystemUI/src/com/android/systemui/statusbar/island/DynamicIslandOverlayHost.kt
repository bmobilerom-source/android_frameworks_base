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

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Region
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.findViewTreeLifecycleOwner
import com.android.systemui.compose.ComposeInitializer
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.res.R
import javax.inject.Inject

/**
 * Full-screen SystemUI overlay window for Dynamic Island. Lives outside the notification shade so
 * the pill stays visible on the home screen and receives touches independently of QS expansion.
 */
@SysUISingleton
class DynamicIslandOverlayHost
@Inject
constructor(
    @Application private val context: Context,
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)!!
    private val overlayRoot: FrameLayout =
        LayoutInflater.from(context).inflate(R.layout.dynamic_island_host, null) as FrameLayout
    val composeView: ComposeView = overlayRoot.requireViewById(R.id.dynamic_island_compose_view)

    private var attached = false

    fun attachIfNeeded(): Boolean {
        if (attached) {
            ensureComposeLifecycle()
            return true
        }
        composeView.layoutParams =
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        val params =
            WindowManager.LayoutParams().apply {
                width = WindowManager.LayoutParams.MATCH_PARENT
                height = WindowManager.LayoutParams.MATCH_PARENT
                type = WindowManager.LayoutParams.TYPE_STATUS_BAR_SUB_PANEL
                format = PixelFormat.TRANSLUCENT
                title = "DynamicIsland"
                packageName = context.packageName
                gravity = Gravity.TOP
                flags =
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                setFitInsetsTypes(0)
                setTrustedOverlay()
            }
        return try {
            overlayRoot.visibility = View.VISIBLE
            windowManager.addView(overlayRoot, params)
            attached = true
            ensureComposeLifecycle()
            updateTouchableRegion(null)
            Log.i(TAG, "Dynamic Island overlay attached")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach Dynamic Island overlay window", e)
            attached = false
            false
        }
    }

    /** ComposeView in a WindowManager overlay requires a lifecycle owner on the root view. */
    private fun ensureComposeLifecycle() {
        if (overlayRoot.findViewTreeLifecycleOwner() == null) {
            ComposeInitializer.onAttachedToWindow(overlayRoot)
            Log.d(TAG, "Compose lifecycle owner attached to island overlay")
        }
    }

    fun detach() {
        if (!attached) {
            return
        }
        if (overlayRoot.findViewTreeLifecycleOwner() != null) {
            ComposeInitializer.onDetachedFromWindow(overlayRoot)
        }
        windowManager.removeViewImmediate(overlayRoot)
        attached = false
    }

    fun setOverlayVisible(visible: Boolean) {
        if (!attached) {
            return
        }
        overlayRoot.visibility = if (visible) View.VISIBLE else View.GONE
    }

    /**
     * Restricts touch delivery to [pillBounds] inside this full-screen overlay. Touches outside
     * the pill pass through to apps and SystemUI below.
     */
    fun updateTouchableRegion(pillBounds: Rect?) {
        if (!attached) {
            return
        }
        overlayRoot.post {
            if (!attached) {
                return@post
            }
            val passthrough = pillBounds == null || pillBounds.isEmpty
            updateWindowTouchability(passthrough)
            val surface = overlayRoot.rootSurfaceControl
            if (surface == null) {
                Log.w(TAG, "Root surface not ready; retrying touch region update")
                overlayRoot.post { updateTouchableRegion(pillBounds) }
                return@post
            }
            if (passthrough) {
                surface.setTouchableRegion(Region())
                Log.d(TAG, "Touchable region cleared (passthrough)")
                return@post
            }
            val touchSlopPx =
                (12 * overlayRoot.resources.displayMetrics.density).toInt().coerceAtLeast(8)
            val padded =
                Rect(pillBounds).apply { inset(-touchSlopPx, -touchSlopPx) }
            surface.setTouchableRegion(Region(padded))
            Log.d(TAG, "Touchable region set to $padded (pill=$pillBounds)")
        }
    }

    /** Full passthrough when hidden; pill area only when [passthrough] is false. */
    private fun updateWindowTouchability(passthrough: Boolean) {
        val params = overlayRoot.layoutParams as? WindowManager.LayoutParams ?: return
        val hasNotTouchable =
            (params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) != 0
        if (passthrough == hasNotTouchable) {
            return
        }
        params.flags =
            if (passthrough) {
                params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            } else {
                params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            }
        try {
            windowManager.updateViewLayout(overlayRoot, params)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update window touchability passthrough=$passthrough", e)
        }
    }

    fun isAttached(): Boolean = attached

    companion object {
        private const val TAG = "DynamicIslandOverlay"
    }
}
