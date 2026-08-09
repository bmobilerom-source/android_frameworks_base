/*
 * Copyright (C) 2025 The AxionAOSP Project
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
package com.android.systemui.util

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout

/**
 * Lockscreen full-bleed media art — **removed / inert** on this ROM.
 *
 * The previous always-on MediaSessionManagerHelper listener caused
 * "Too many Binders sent to SYSTEM" SystemUI kills. This stub keeps call sites
 * compiling without registering media sessions or drawing art.
 */
class MediaArtUtils private constructor(context: Context) {

    private val mediaScrim = FrameLayout(context.applicationContext).apply {
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        visibility = View.GONE
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun getMediaArtScrim(): View = mediaScrim

    fun setSubjectAlpha(alpha: Float) {}

    fun setQsExpansion(expanded: Boolean) {}

    fun setOnKeyguard(showing: Boolean) {}

    fun onDozingChanged(dozing: Boolean) {}

    fun updateMediaVisibility() {}

    companion object {
        @Volatile private var instance: MediaArtUtils? = null

        fun getInstance(context: Context): MediaArtUtils =
            instance ?: synchronized(this) {
                instance ?: MediaArtUtils(context).also { instance = it }
            }
    }
}
