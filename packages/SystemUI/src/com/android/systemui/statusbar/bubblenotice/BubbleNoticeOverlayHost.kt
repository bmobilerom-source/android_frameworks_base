/*
 * Copyright (C) 2026 The LineageOS Project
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

package com.android.systemui.statusbar.bubblenotice

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Region
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.findViewTreeLifecycleOwner
import com.android.systemui.compose.ComposeInitializer
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.res.R
import javax.inject.Inject

@SysUISingleton
class BubbleNoticeOverlayHost
@Inject
constructor(
    @Application private val context: Context,
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)!!
    private val overlayRoot: FrameLayout =
        LayoutInflater.from(context).inflate(R.layout.bubble_notice_host, null) as FrameLayout
    val composeView: ComposeView = overlayRoot.requireViewById(R.id.bubble_notice_compose_view)

    private var attached = false
    private var imeFocusEnabled = false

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
                title = "BubbleNotice"
                packageName = context.packageName
                gravity = Gravity.TOP
                flags =
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                setFitInsetsTypes(0)
                setTrustedOverlay()
            }
        return try {
            overlayRoot.visibility = View.VISIBLE
            windowManager.addView(overlayRoot, params)
            attached = true
            imeFocusEnabled = false
            ensureComposeLifecycle()
            updateTouchableRegion(null)
            Log.i(TAG, "Bubble Notice overlay attached")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach Bubble Notice overlay", e)
            attached = false
            false
        }
    }

    private fun ensureComposeLifecycle() {
        if (overlayRoot.findViewTreeLifecycleOwner() == null) {
            ComposeInitializer.onAttachedToWindow(overlayRoot)
        }
    }

    fun detach() {
        if (!attached) {
            return
        }
        setImeFocusEnabled(false)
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
        if (!visible) {
            setImeFocusEnabled(false)
        }
        overlayRoot.visibility = if (visible) View.VISIBLE else View.GONE
    }

    /**
     * When composing an inline reply the overlay must accept focus so the IME can attach.
     * Keep NOT_FOCUSABLE the rest of the time so we never steal keys from apps.
     */
    fun setImeFocusEnabled(enabled: Boolean) {
        if (!attached) {
            imeFocusEnabled = enabled
            return
        }
        if (imeFocusEnabled == enabled) {
            if (!enabled) {
                hideIme()
            }
            return
        }
        imeFocusEnabled = enabled
        val params = overlayRoot.layoutParams as? WindowManager.LayoutParams ?: return
        if (enabled) {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            params.softInputMode =
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            composeView.isFocusable = true
            composeView.isFocusableInTouchMode = true
        } else {
            hideIme()
            composeView.clearFocus()
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            params.softInputMode =
                WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN or
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        }
        try {
            windowManager.updateViewLayout(overlayRoot, params)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update IME focusability", e)
        }
    }

    private fun hideIme() {
        try {
            val imm = context.getSystemService(InputMethodManager::class.java) ?: return
            imm.hideSoftInputFromWindow(overlayRoot.windowToken, 0)
        } catch (_: Exception) {
        }
    }

    fun updateTouchableRegion(bounds: Rect?) {
        if (!attached) {
            return
        }
        overlayRoot.post {
            if (!attached) {
                return@post
            }
            val passthrough = bounds == null || bounds.isEmpty
            updateWindowTouchability(passthrough)
            val surface = overlayRoot.rootSurfaceControl
            if (surface == null) {
                overlayRoot.post { updateTouchableRegion(bounds) }
                return@post
            }
            if (passthrough) {
                surface.setTouchableRegion(Region())
                return@post
            }
            val touchSlopPx =
                (12 * overlayRoot.resources.displayMetrics.density).toInt().coerceAtLeast(8)
            val padded = Rect(bounds).apply { inset(-touchSlopPx, -touchSlopPx) }
            surface.setTouchableRegion(Region(padded))
        }
    }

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
            Log.w(TAG, "Failed to update touchability", e)
        }
    }

    fun isAttached(): Boolean = attached

    companion object {
        private const val TAG = "BubbleNoticeOverlay"
    }
}
