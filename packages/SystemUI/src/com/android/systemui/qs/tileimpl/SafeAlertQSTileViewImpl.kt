/*
 * SPDX-FileCopyrightText: 2026 bmobile
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.tileimpl

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.database.ContentObserver
import android.content.res.Resources.ID_NULL
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.android.settingslib.Utils
import com.android.systemui.plugins.qs.QSTile
import com.android.systemui.plugins.qs.QSTileView
import com.android.systemui.qs.QsTileHaptics
import com.android.systemui.qs.tiles.SafeAlertModeTile
import com.android.systemui.res.R
import kotlin.math.abs
import lineageos.providers.LineageSettings

/** 3-zone QS tile (Off / SMS / Full) — mirrors [RingerQSTileViewImpl]. */
class SafeAlertQSTileViewImpl @JvmOverloads constructor(
    private val context: Context
) : QSTileView(context), HeightOverrideable {

    private val activeIconLayout: FrameLayout
    private val activeIconContainer: FrameLayout
    private val activeIcon: QSIconViewImpl
    private var activeMode: Int = SafeAlertModeTile.MODE_OFF
    private lateinit var tileState: QSTile.State
    private val vibrator = context.getSystemService(Vibrator::class.java)

    private val stateChangeRunnable = Runnable { handleStateChanged() }
    private val modeChangeRunnable = Runnable {
        LineageSettings.Secure.putInt(
            context.contentResolver,
            LineageSettings.Secure.SAFEALERT_SOS_MODE,
            activeMode
        )
        notifyEmergencyInfoSync()
        syncModeFromSecure(animate = true)
    }

    private val modeObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            post { syncModeFromSecure(animate = !selfChange) }
        }
    }

    private val touchListener = object : View.OnTouchListener {
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
        var downX = 0f
        var downY = 0f
        var isMoving = false

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    isMoving = false
                    QsTileHaptics.performPress(this@SafeAlertQSTileViewImpl, vibrator)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaX = abs(event.x - downX)
                    val deltaY = abs(event.y - downY)
                    if (deltaX > touchSlop || deltaY > touchSlop) {
                        isMoving = true
                        return false
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (isMoving) {
                        return false
                    }
                    val spacing = measuredWidth / 3f
                    val mode = when {
                        event.x < spacing -> SafeAlertModeTile.MODE_OFF
                        event.x < spacing * 2f -> SafeAlertModeTile.MODE_SMS
                        else -> SafeAlertModeTile.MODE_FULL
                    }
                    if (activeMode != mode) {
                        activeMode = mode
                        removeCallbacks(modeChangeRunnable)
                        post(modeChangeRunnable)
                        performHapticForMode(mode)
                    }
                    return true
                }
            }
            return false
        }
    }

    override var heightOverride: Int = HeightOverrideable.NO_OVERRIDE
        set(value) {
            if (field == value) return
            field = value
            updateHeight()
        }

    override var squishinessFraction: Float = 1f
        set(value) {
            if (field == value) return
            field = value
            updateHeight()
        }

    init {
        id = generateViewId()
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        clipChildren = false
        clipToPadding = false
        isFocusable = true
        background = ModesBgDrawable()
        setOnTouchListener(touchListener)

        activeIconLayout = LayoutInflater.from(context)
            .inflate(R.layout.qs_safealert_icon_layout, this, false) as FrameLayout
        addView(activeIconLayout)
        activeIconContainer =
            activeIconLayout.requireViewById(R.id.qs_safealert_active_icon_container)
                as FrameLayout

        activeIcon = QSIconViewImpl(context)
        val iconSize = context.resources.getDimensionPixelSize(R.dimen.qs_icon_size)
        activeIconContainer.addView(
            activeIcon,
            FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER)
        )
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        background = ModesBgDrawable()
    }

    override fun setClipChildren(clipChildren: Boolean) {
        super.setClipChildren(false)
    }

    override fun setClipToPadding(clipToPadding: Boolean) {
        super.setClipToPadding(false)
    }

    override fun updateAccessibilityOrder(previousView: View?): View {
        accessibilityTraversalAfter = previousView?.id ?: ID_NULL
        return this
    }

    override fun getIcon() = activeIcon

    override fun getIconWithBackground() = activeIconLayout

    override fun init(tile: QSTile) {
        onStateChanged(tile.state)
    }

    override fun onStateChanged(state: QSTile.State) {
        tileState = state
        removeCallbacks(stateChangeRunnable)
        post(stateChangeRunnable)
    }

    override fun getDetailY() = top + height / 2

    override fun setPosition(position: Int) {
        // noop
    }

    override fun resetOverride() {
        heightOverride = HeightOverrideable.NO_OVERRIDE
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        context.contentResolver.registerContentObserver(
            SETTINGS_URI,
            true,
            modeObserver
        )
        syncModeFromSecure(animate = false)
    }

    override fun onDetachedFromWindow() {
        context.contentResolver.unregisterContentObserver(modeObserver)
        super.onDetachedFromWindow()
    }

    private fun handleStateChanged() {
        if (!::tileState.isInitialized) {
            return
        }
        contentDescription = tileState.contentDescription
        icon.setIcon(tileState, /*allowAnimations=*/ false)
        syncModeFromSecure(animate = false)
    }

    private fun syncModeFromSecure(animate: Boolean) {
        activeMode = LineageSettings.Secure.getInt(
            context.contentResolver,
            LineageSettings.Secure.SAFEALERT_SOS_MODE,
            SafeAlertModeTile.MODE_OFF
        ).coerceIn(SafeAlertModeTile.MODE_OFF, SafeAlertModeTile.MODE_FULL)
        if (width > 0) {
            updateIconPosition(animate)
        } else {
            post { updateIconPosition(animate) }
        }
    }

    private fun updateIconPosition(animate: Boolean) {
        val spacing = measuredWidth / 3f
        val extra = (measuredWidth - activeIconContainer.measuredWidth * 3) / 4f
        val translationX = (activeMode * spacing + extra).coerceAtLeast(0f)
        if (!animate) {
            activeIconContainer.translationX = translationX
            return
        }
        activeIconContainer.animate()
            .translationX(translationX)
            .setDuration(ICON_TRANSLATION_DURATION)
            .start()
    }

    private fun performHapticForMode(mode: Int) {
        vibrator?.let {
            when (mode) {
                SafeAlertModeTile.MODE_OFF -> it.vibrate(
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                )
                SafeAlertModeTile.MODE_SMS -> it.vibrate(
                    VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE)
                )
                SafeAlertModeTile.MODE_FULL -> it.vibrate(
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                )
            }
        }
    }

    private fun notifyEmergencyInfoSync() {
        context.sendBroadcast(
            Intent(ACTION_APPLY_FROM_QS)
                .setComponent(
                    ComponentName(
                        EMERGENCY_INFO_PACKAGE,
                        "com.bmobile.safealert.SafeAlertModeApplyReceiver"
                    )
                )
        )
    }

    private fun updateHeight() {
        val actualHeight =
            if (heightOverride != HeightOverrideable.NO_OVERRIDE) {
                heightOverride
            } else {
                measuredHeight
            }
        val constrainedSquishiness = constrainSquishiness(squishinessFraction)
        bottom = top + (actualHeight * constrainedSquishiness).toInt()
        scrollY = (actualHeight - height) / 2
        activeIconContainer.scaleY = constrainedSquishiness
    }

    inner class ModesBgDrawable : GradientDrawable() {

        private val dotRadius = context.resources.getDimensionPixelSize(
            R.dimen.qs_ringer_tile_dot_radius).toFloat()

        private val dotPaint = Paint().apply {
            color = Utils.getColorAttrDefaultColor(context, R.attr.onShadeInactive)
            style = Paint.Style.FILL
        }

        init {
            shape = RECTANGLE
            cornerRadius =
                context.resources.getDimensionPixelSize(R.dimen.qs_corner_radius).toFloat()
            setColor(Utils.getColorAttrDefaultColor(context, R.attr.shadeInactive))
        }

        override fun draw(canvas: Canvas) {
            super.draw(canvas)

            val spacing = (bounds.right - bounds.left) / 3f
            val y = (bounds.bottom - bounds.top) / 2f
            val startX = bounds.left

            for (i in 0..2) {
                canvas.drawCircle(
                    startX + spacing * (i + 0.5f),
                    y,
                    dotRadius,
                    dotPaint
                )
            }
        }
    }

    companion object {
        private const val ICON_TRANSLATION_DURATION = 200L
        private const val EMERGENCY_INFO_PACKAGE = "com.android.emergency"
        private const val ACTION_APPLY_FROM_QS = "com.bmobile.safealert.action.APPLY_FROM_QS"
        private val SETTINGS_URI: Uri = LineageSettings.Secure.getUriFor(
            LineageSettings.Secure.SAFEALERT_SOS_MODE
        )
    }
}
