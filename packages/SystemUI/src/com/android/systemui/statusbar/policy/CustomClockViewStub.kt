/*
 * Copyright (C) 2023-2024 the risingOS Android Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.systemui.statusbar.policy

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout

import com.android.systemui.res.R

class CustomClockViewStub @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val settingsObserver: ContentObserver
    private var currentClockView: View? = null
    private var clockStyle = 0
    private var expandFraction = 0f

    init {
        settingsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                updateLayout()
            }
        }
        updateLayout()
    }

    private fun updateLayout() {
        clockStyle = Settings.System.getIntForUser(
            context.contentResolver, "qs_header_clock_style", 2, UserHandle.USER_CURRENT
        )
        currentClockView?.let {
            removeView(it)
            currentClockView = null
        }
        val layoutResId = when (clockStyle) {
            CHIP -> R.layout.qs_header_clock_chip
            OOS -> R.layout.qs_header_clock_oos
            ANALOG -> R.layout.qs_header_clock_analog
            SIMPLE -> R.layout.qs_header_clock_simple
            MOTO -> R.layout.qs_header_clock_moto
            IDE -> R.layout.qs_header_clock_ide
            FERN -> R.layout.qs_header_clock_fern
            BLOOM -> R.layout.qs_header_clock_bloom
            CLOVER -> R.layout.qs_header_clock_clover
            WEATHER -> R.layout.qs_header_clock_weather
            PEONY -> R.layout.qs_header_clock_peony
            LILY -> R.layout.qs_header_clock_lily
            ROSE -> R.layout.qs_header_clock_rose
            AZALEA -> R.layout.qs_header_clock_azalea
            JUNIPER -> R.layout.qs_header_clock_juniper
            else -> R.layout.qs_header_clock_oos
        }
        if (clockStyle != 0) {
            currentClockView = LayoutInflater.from(context).inflate(layoutResId, this, false)
            addView(currentClockView)
        }
        visibility = if (clockStyle == 0) View.GONE else View.VISIBLE
        currentClockView?.visibility = if (clockStyle == 0) View.GONE else View.VISIBLE
        expandFraction = 0f
        applyExpandedScale()
    }

    /**
     * Per-style QS expand scaling. MotionLayout no longer applies a global 2.57x scale (that broke
     * analog and chip layouts); each style gets its own tuned expand curve instead.
     * [expandedFraction] is 0 (QQS) .. 1 (fully expanded QS).
     */
    fun updateExpandedState(expandedFraction: Float) {
        if (expandFraction == expandedFraction) return
        expandFraction = expandedFraction
        applyExpandedScale()
    }

    private fun applyExpandedScale() {
        if (currentClockView == null) return
        // 10% base size for all styles; grow another 30% from QQS midpoint through fully expanded QS.
        val t = ((expandFraction - 0.5f) / 0.5f).coerceIn(0f, 1f)
        val scale = BASE_CLOCK_SCALE * (1f + EXPAND_GROWTH * t)

        val targetScaleX = scale
        val targetScaleY = scale
        val applyScale = {
            pivotX = 0f
            pivotY = 0f
            this.scaleX = targetScaleX
            this.scaleY = targetScaleY
        }
        if (width > 0) {
            applyScale()
            onScaleChangedListener?.invoke()
        } else {
            post {
                applyScale()
                onScaleChangedListener?.invoke()
            }
        }
    }

    /** Called after expand scale is applied so the header can re-measure carrier spacing. */
    var onScaleChangedListener: (() -> Unit)? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor("qs_header_clock_style"),
            false,
            settingsObserver
        )
        updateLayout()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        context.contentResolver.unregisterContentObserver(settingsObserver)
    }

    companion object {
        private const val BASE_CLOCK_SCALE = 1.1f
        private const val EXPAND_GROWTH = 0.30f
        private const val CHIP = 1
        private const val OOS = 2
        private const val ANALOG = 3
        private const val SIMPLE = 4
        private const val MOTO = 5
        private const val IDE = 6
        private const val FERN = 7
        private const val BLOOM = 8
        private const val CLOVER = 9
        private const val WEATHER = 10
        private const val PEONY = 11
        private const val LILY = 12
        private const val ROSE = 13
        private const val AZALEA = 14
        private const val JUNIPER = 15
    }
}
