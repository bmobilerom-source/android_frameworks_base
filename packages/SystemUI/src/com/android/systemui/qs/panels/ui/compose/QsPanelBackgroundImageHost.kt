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

import android.content.Context
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.os.UserHandle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.systemui.android.header.QsHeaderAnimatable
import com.bosphere.fadingedgelayout.FadingEdgeLayout
import java.lang.ref.WeakReference

/**
 * Holds the Compose-inflated [com.android.systemui.res.R.id.qs_panel_background_image] so
 * [com.android.systemui.shade.ShadeHeaderController] can bind the header drawable without a
 * fragile root-view search (Compose recreates this view after boot / recomposition).
 *
 * Milestone framing: header **band** + [ImageView.ScaleType.CENTER_CROP] for both static and
 * animated (GIF/WebP). Bottom fade lives on the parent [FadingEdgeLayout].
 */
object QsPanelBackgroundImageHost {
    private var imageViewRef: WeakReference<ImageView>? = null
    private var onViewRegisteredListener: (() -> Unit)? = null

    /** True when the bound drawable is [Animatable] (lifecycle / start-after-attach). */
    var isAnimatedHeader by mutableStateOf(false)
        private set

    fun setOnViewRegisteredListener(listener: (() -> Unit)?) {
        onViewRegisteredListener = listener
    }

    fun register(view: ImageView) {
        imageViewRef = WeakReference(view)
        onViewRegisteredListener?.invoke()
    }

    fun unregister(view: ImageView) {
        if (imageViewRef?.get() === view) {
            imageViewRef = null
        }
    }

    @JvmStatic
    fun get(): ImageView? = imageViewRef?.get()

    fun isCustomHeaderImageEnabled(context: Context): Boolean =
        Settings.System.getIntForUser(
            context.contentResolver,
            Settings.System.STATUS_BAR_CUSTOM_HEADER,
            /* defaultEnabled= */ 1,
            UserHandle.USER_CURRENT,
        ) == 1

    /** Legacy alpha: shadow 0 = full image; higher shadow values dim the header. */
    fun computeHeaderImageAlpha(context: Context): Float {
        val shadow =
            Settings.System.getIntForUser(
                context.contentResolver,
                Settings.System.STATUS_BAR_CUSTOM_HEADER_SHADOW,
                0,
                UserHandle.USER_CURRENT,
            )
        return when (shadow) {
            1 -> 0.85f
            2 -> 0.7f
            3 -> 0.55f
            else -> 1f
        }
    }

    private fun isAnimatedDrawable(drawable: Drawable?): Boolean = drawable is Animatable

    /** Header band: same height + CENTER_CROP for static and animated (milestone). */
    fun applyLayout(context: Context, view: ImageView, drawable: Drawable? = view.drawable) {
        isAnimatedHeader = isAnimatedDrawable(drawable)
        val heightPx = computeQsHeaderBackgroundHeightPx(context)
        // Inside FadingEdgeLayout the Compose Modifier sizes the parent; child fills it.
        // Standalone ImageView (legacy) still needs an explicit band height.
        if (view.parent is FadingEdgeLayout) {
            view.layoutParams =
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                )
        } else {
            val lp =
                view.layoutParams
                    ?: ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightPx)
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT
            lp.height = heightPx
            view.layoutParams = lp
        }
        view.scaleType = ImageView.ScaleType.CENTER_CROP
        view.adjustViewBounds = false
        view.setBackgroundColor(android.graphics.Color.TRANSPARENT)
    }

    fun applyDrawable(context: Context, drawable: Drawable?, visible: Boolean) {
        val view = get() ?: return
        isAnimatedHeader = isAnimatedDrawable(drawable)
        applyLayout(context, view, drawable)
        if (!visible) {
            QsHeaderAnimatable.setRunning(view.drawable, false)
            view.visibility = android.view.View.GONE
            return
        }
        if (drawable != null) {
            // crDroid: set Animatable directly (no TransitionDrawable crossfade).
            if (view.drawable !== drawable) {
                view.setImageDrawable(drawable)
            } else {
                drawable.callback = view
            }
            view.alpha = computeHeaderImageAlpha(context)
        }
        applyLayout(context, view, drawable ?: view.drawable)
        val show = drawable != null && isCustomHeaderImageEnabled(context)
        view.visibility = if (show) android.view.View.VISIBLE else android.view.View.GONE
        view.post { QsHeaderAnimatable.setRunning(view.drawable, show) }
    }
}
