/*
 * Copyright (C) 2021 The Android Open Source Project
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

package com.android.systemui.shade

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.annotation.IdRes
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Insets
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import android.os.Trace
import android.os.Trace.TRACE_TAG_APP
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.DisplayCutout
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.constraintlayout.motion.widget.MotionLayout
import androidx.core.view.doOnLayout
import com.android.app.animation.Interpolators
import com.android.settingslib.Utils
import com.android.systemui.Dumpable
import com.android.systemui.animation.ShadeInterpolation
import com.android.systemui.battery.BatteryMeterView
import com.android.systemui.battery.BatteryMeterViewController
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.demomode.DemoMode
import com.android.systemui.demomode.DemoModeController
import com.android.systemui.dump.DumpManager
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.qs.ChipVisibilityListener
import com.android.systemui.qs.HeaderPrivacyIconsController
import com.android.systemui.res.R
import com.android.systemui.shade.ShadeHeaderController.Companion.HEADER_TRANSITION_ID
import com.android.systemui.shade.ShadeHeaderController.Companion.LARGE_SCREEN_HEADER_CONSTRAINT
import com.android.systemui.shade.ShadeHeaderController.Companion.LARGE_SCREEN_HEADER_TRANSITION_ID
import com.android.systemui.shade.ShadeHeaderController.Companion.QQS_HEADER_CONSTRAINT
import com.android.systemui.shade.ShadeHeaderController.Companion.QS_HEADER_CONSTRAINT
import com.android.systemui.shade.ShadeViewProviderModule.Companion.SHADE_HEADER
import com.android.systemui.shade.carrier.ShadeCarrierGroup
import com.android.systemui.shade.carrier.ShadeCarrierGroupController
import com.android.systemui.statusbar.data.repository.StatusBarContentInsetsProviderStore
import com.android.systemui.statusbar.phone.StatusBarLocation
import com.android.systemui.statusbar.phone.StatusIconContainer
import com.android.systemui.statusbar.phone.StatusOverlayHoverListenerFactory
import com.android.systemui.statusbar.phone.ui.StatusBarIconController
import com.android.systemui.statusbar.phone.ui.TintedIconManager
import com.android.systemui.statusbar.policy.Clock
import com.android.systemui.statusbar.policy.CustomClockViewStub
import com.android.systemui.statusbar.policy.ConfigurationController
import com.android.systemui.statusbar.policy.NextAlarmController
import com.android.systemui.statusbar.policy.VariableDateView
import com.android.systemui.statusbar.policy.VariableDateViewController
import com.android.systemui.statusbar.StatusBarState
import com.android.systemui.statusbar.SysuiStatusBarStateController
import com.android.systemui.statusbar.policy.KeyguardStateController
import com.android.systemui.util.ViewController
import com.android.systemui.android.header.StatusBarHeaderMachine
import com.android.systemui.android.header.QsHeaderAnimatable
import com.android.systemui.qs.panels.ui.compose.QsPanelBackgroundImageHost
import com.android.systemui.qs.panels.ui.compose.computeQsHeaderBackgroundHeightPx
import java.io.PrintWriter
import javax.inject.Inject
import javax.inject.Named

/**
 * Controller for QS header.
 *
 * [header] is a [MotionLayout] that has two transitions:
 * * [HEADER_TRANSITION_ID]: [QQS_HEADER_CONSTRAINT] <-> [QS_HEADER_CONSTRAINT] for portrait
 *   handheld device configuration.
 * * [LARGE_SCREEN_HEADER_TRANSITION_ID]: [LARGE_SCREEN_HEADER_CONSTRAINT] for all other
 *   configurations
 */
@SysUISingleton
class ShadeHeaderController
@Inject
constructor(
    @Named(SHADE_HEADER) private val header: MotionLayout,
    private val statusBarIconController: StatusBarIconController,
    private val tintedIconManagerFactory: TintedIconManager.Factory,
    private val privacyIconsController: HeaderPrivacyIconsController,
    private val insetsProviderStore: StatusBarContentInsetsProviderStore,
    @ShadeDisplayAware private val configurationController: ConfigurationController,
    private val context: Context,
    private val variableDateViewControllerFactory: VariableDateViewController.Factory,
    @Named(SHADE_HEADER) private val batteryMeterViewController: BatteryMeterViewController,
    private val dumpManager: DumpManager,
    private val shadeCarrierGroupControllerBuilder: ShadeCarrierGroupController.Builder,
    private val combinedShadeHeadersConstraintManager: CombinedShadeHeadersConstraintManager,
    private val demoModeController: DemoModeController,
    private val qsBatteryModeController: QsBatteryModeController,
    private val nextAlarmController: NextAlarmController,
    private val activityStarter: ActivityStarter,
    private val statusOverlayHoverListenerFactory: StatusOverlayHoverListenerFactory,
    private val keyguardStateController: KeyguardStateController,
    private val statusBarStateController: SysuiStatusBarStateController,
) : ViewController<View>(header), Dumpable {

    private val insetsProvider = insetsProviderStore.defaultDisplay

    companion object {
        /** IDs for transitions and constraints for the [MotionLayout]. */
        @VisibleForTesting internal val HEADER_TRANSITION_ID = R.id.header_transition
        @VisibleForTesting
        internal val LARGE_SCREEN_HEADER_TRANSITION_ID = R.id.large_screen_header_transition
        @VisibleForTesting internal val QQS_HEADER_CONSTRAINT = R.id.qqs_header_constraint
        @VisibleForTesting internal val QS_HEADER_CONSTRAINT = R.id.qs_header_constraint
        @VisibleForTesting
        internal val LARGE_SCREEN_HEADER_CONSTRAINT = R.id.large_screen_header_constraint

        @VisibleForTesting internal val DEFAULT_CLOCK_INTENT = Intent(AlarmClock.ACTION_SHOW_ALARMS)

      
        internal val QS_HEADER_CLOCK_STYLE =
            "system:" + "qs_header_clock_style"

        private fun Int.stateToString() =
            when (this) {
                QQS_HEADER_CONSTRAINT -> "QQS Header"
                QS_HEADER_CONSTRAINT -> "QS Header"
                LARGE_SCREEN_HEADER_CONSTRAINT -> "Large Screen Header"
                else -> "Unknown state $this"
            }
    }

    var shadeCollapseAction: Runnable? = null

   
    private var qsClockStyle = 0

    private lateinit var iconManager: TintedIconManager
    private lateinit var carrierIconSlots: List<String>
    private lateinit var mShadeCarrierGroupController: ShadeCarrierGroupController

    private val batteryIcon: BatteryMeterView = header.requireViewById(R.id.batteryRemainingIcon)
    private val clock: Clock = header.requireViewById(R.id.clock)
    private val customClock: CustomClockViewStub = header.requireViewById(R.id.custom_clock)
    private val date: TextView = header.requireViewById(R.id.date)
    private val iconContainer: StatusIconContainer = header.requireViewById(R.id.statusIcons)
    private val mShadeCarrierGroup: ShadeCarrierGroup = header.requireViewById(R.id.carrier_group)
    private val systemIconsHoverContainer: View =
        header.requireViewById(R.id.hover_system_icons_container)

    private var roundedCorners = 0
    private var cutout: DisplayCutout? = null
    private var lastInsets: WindowInsets? = null
    private var nextAlarmIntent: PendingIntent? = null
    private var textColorPrimary = Color.TRANSPARENT

    private var qsDisabled = false
    private var visible = false
        set(value) {
            if (field == value) {
                return
            }
            field = value
            updateListeners()
        }

    private var customizing = false

    // QS Header/Panel background image wiring
    private var qsHeaderImage: View? = null
    private var qsPanelBackgroundImage: View? = null
    private var headerMachine: StatusBarHeaderMachine? = null
    private var headerObserver: StatusBarHeaderMachine.IStatusBarHeaderMachineObserver? = null
    private var headerImageSettingsObserver: ContentObserver? = null
        set(value) {
            if (field != value) {
                field = value
                updateVisibility()
            }
        }
    private var qsClockStyleSettingsObserver: ContentObserver? = null

    /**
     * Whether the QQS/QS part of the shade is visible. This is particularly important in
     * Lockscreen, as the shade is visible but QS is not.
     */
    var qsVisible = false
        set(value) {
            if (field == value) {
                return
            }
            field = value
            onShadeExpandedChanged()
        }

    /**
     * Whether we are in a configuration with large screen width. In this case, the header is a
     * single line.
     */
    var largeScreenActive = false
        set(value) {
            if (field == value) {
                return
            }
            field = value
            onHeaderStateChanged()
        }

    /** Expansion fraction of the QQS/QS shade. This is not the expansion between QQS <-> QS. */
    var shadeExpandedFraction = -1f
        set(value) {
            if (qsVisible && field != value) {
                header.alpha = ShadeInterpolation.getContentAlpha(value)
                field = value
                updateIgnoredSlots()
            }
        }

    /** Expansion fraction of the QQS <-> QS animation. */
    var qsExpandedFraction = -1f
        set(value) {
            if (field == value) {
                return
            }
            field = value
            if (visible) {
                iconContainer.setQsExpansionTransitioning(value > 0f && value < 1.0f)
                updatePosition()
                updateIgnoredSlots()
            }
        }

    /** Current scroll of QS. */
    var qsScrollY = 0
        set(value) {
            if (field != value) {
                field = value
                updateScrollY()
            }
        }

    private val insetListener =
        View.OnApplyWindowInsetsListener { view, insets ->
            updateConstraintsForInsets(view as MotionLayout, insets)
            lastInsets = WindowInsets(insets)

            view.onApplyWindowInsets(insets)
        }

    private var singleCarrier = false

    private val demoModeReceiver =
        object : DemoMode {
            override fun demoCommands() = listOf(DemoMode.COMMAND_CLOCK)

            override fun dispatchDemoCommand(command: String, args: Bundle) =
                clock.dispatchDemoCommand(command, args)

            override fun onDemoModeStarted() = clock.onDemoModeStarted()

            override fun onDemoModeFinished() = clock.onDemoModeFinished()
        }

    private val chipVisibilityListener: ChipVisibilityListener =
        object : ChipVisibilityListener {
            override fun onChipVisibilityRefreshed(visible: Boolean) {
                // If the privacy chip is visible, we hide the status icons and battery remaining
                // icon, only in QQS.
                val update =
                    combinedShadeHeadersConstraintManager.privacyChipVisibilityConstraints(visible)
                header.updateAllConstraints(update)
            }
        }

    private val keyguardCallback =
        object : KeyguardStateController.Callback {
            override fun onKeyguardShowingChanged() {
                updateHeaderImageVisibility()
            }
        }

    private val statusBarStateCallback =
        object : com.android.systemui.plugins.statusbar.StatusBarStateController.StateListener {
            override fun onStateChanged(newState: Int) {
                updateHeaderImageVisibility()
            }
        }

    private val configurationControllerListener =
        object : ConfigurationController.ConfigurationListener {
            override fun onConfigChanged(newConfig: Configuration?) {
                val left =
                    header.resources.getDimensionPixelSize(
                        R.dimen.large_screen_shade_header_left_padding
                    )
                header.setPadding(
                    left,
                    header.paddingTop,
                    header.paddingRight,
                    header.paddingBottom,
                )
                systemIconsHoverContainer.setPaddingRelative(
                    resources.getDimensionPixelSize(
                        R.dimen.hover_system_icons_container_padding_start
                    ),
                    resources.getDimensionPixelSize(
                        R.dimen.hover_system_icons_container_padding_top
                    ),
                    resources.getDimensionPixelSize(
                        R.dimen.hover_system_icons_container_padding_end
                    ),
                    resources.getDimensionPixelSize(
                        R.dimen.hover_system_icons_container_padding_bottom
                    ),
                )
            }

            override fun onDensityOrFontScaleChanged() {
                clock.setTextAppearance(R.style.TextAppearance_QS_Status)
                date.setTextAppearance(R.style.TextAppearance_QS_Status)
                updateQsHeaderClockDateVisibility()
                mShadeCarrierGroup.updateTextAppearance(R.style.TextAppearance_QS_Status_Carriers)
                loadConstraints()
                header.minHeight =
                    resources.getDimensionPixelSize(R.dimen.large_screen_shade_header_min_height)
                lastInsets?.let { updateConstraintsForInsets(header, it) }
                updateResources()
                updateCarrierGroupPadding()
                clock.onDensityOrFontScaleChanged()
            }

            override fun onUiModeChanged() {
                updateResources()
            }

            override fun onThemeChanged() {
                clock.setTextAppearance(R.style.TextAppearance_QS_Status)
                date.setTextAppearance(R.style.TextAppearance_QS_Status)
                updateQsHeaderClockDateVisibility()
                mShadeCarrierGroup.updateTextAppearance(R.style.TextAppearance_QS_Status_Carriers)
            }
        }

    private val nextAlarmCallback =
        NextAlarmController.NextAlarmChangeCallback { nextAlarm ->
            nextAlarmIntent = nextAlarm?.showIntent
        }


    fun updateQsHeaderClockDateVisibility() {
        // Check current custom clock style setting
        val currentClockStyle = Settings.System.getIntForUser(
            context.contentResolver, "qs_header_clock_style", 2, UserHandle.USER_CURRENT
        )

        val isCustomClockEnabled = currentClockStyle != 0

        // Hide default clock when custom clock is enabled
        clock.visibility = if (isCustomClockEnabled) View.GONE else View.VISIBLE

        // Hide the default date when custom clock is enabled, to prevent double-date
        date.visibility = if (isCustomClockEnabled) View.GONE else View.VISIBLE

        customClock.visibility = if (isCustomClockEnabled) View.VISIBLE else View.GONE

        if (!isCustomClockEnabled) {
            val colorStateList = ColorStateList.valueOf(Color.WHITE)
            clock.setTextColor(colorStateList)
        }

        loadConstraints()
        updateCarrierGroupPadding()
        updatePosition()
    }

    private fun isCustomQsClockEnabled(): Boolean {
        return Settings.System.getIntForUser(
            context.contentResolver, "qs_header_clock_style", 2, UserHandle.USER_CURRENT
        ) != 0
    }

    private fun isOnKeyguard(): Boolean {
        when (statusBarStateController.state) {
            StatusBarState.KEYGUARD,
            StatusBarState.SHADE_LOCKED -> return true
        }
        // Do not infer keyguard from view visibility — keyguard views stay visible in SHADE_LOCKED
        // and that heuristic caused layout/padding thrash when opening QS on the lockscreen.
        return keyguardStateController.isShowing && !qsVisible
    }

    private fun isHeaderImageEnabled(): Boolean {
        return QsPanelBackgroundImageHost.isCustomHeaderImageEnabled(context)
    }

    private fun computeHeaderBackgroundAlpha(): Float {
        return QsPanelBackgroundImageHost.computeHeaderImageAlpha(context)
    }

    /** crDroid-style header band height (setting dp + status bar). */
    private fun computeHeaderBandHeightPx(): Int = computeQsHeaderBackgroundHeightPx(context)

    private fun applyHeaderStripLayout(stripIv: ImageView) {
        val heightPx = computeHeaderBandHeightPx()
        val lp =
            stripIv.layoutParams
                ?: ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightPx)
        lp.width = ViewGroup.LayoutParams.MATCH_PARENT
        lp.height = heightPx
        stripIv.layoutParams = lp
        stripIv.scaleType = ImageView.ScaleType.CENTER_CROP
    }

    private fun findQsPanelBackgroundImage(): android.widget.ImageView? {
        QsPanelBackgroundImageHost.get()?.let { return it }
        var view =
            header.rootView.findViewById<View?>(com.android.systemui.res.R.id.qs_panel_background_image)
        if (view == null) {
            val container =
                header.rootView.findViewById<View?>(
                    com.android.systemui.res.R.id.quick_settings_container
                )
            view = container?.findViewById(com.android.systemui.res.R.id.qs_panel_background_image)
        }
        return view as? android.widget.ImageView
    }

    private fun shouldShowHeaderBackground(): Boolean {
        if (!isHeaderImageEnabled()) {
            return false
        }
        // Hide only on keyguard when QS is not showing; show on lockscreen QS (SHADE_LOCKED).
        if (statusBarStateController.state == StatusBarState.KEYGUARD && !qsVisible) {
            return false
        }
        return qsVisible || shadeExpandedFraction > 0f || header.visibility == View.VISIBLE
    }

    private fun applyHeaderDrawable(headerImage: android.graphics.drawable.Drawable?) {
        val alpha = computeHeaderBackgroundAlpha()
        val show = shouldShowHeaderBackground() && headerImage != null

        // Primary: Compose full-panel background (qs_panel_background_image host).
        QsPanelBackgroundImageHost.applyDrawable(context, headerImage, show)

        qsPanelBackgroundImage = findQsPanelBackgroundImage()
        val panelIv = qsPanelBackgroundImage as? android.widget.ImageView
        if (panelIv != null) {
            QsPanelBackgroundImageHost.applyLayout(context, panelIv)
            if (headerImage != null) {
                if (panelIv.drawable !== headerImage) {
                    panelIv.setImageDrawable(headerImage)
                }
                panelIv.alpha = alpha
                QsHeaderAnimatable.setRunning(headerImage, show)
            }
            panelIv.visibility = if (show) View.VISIBLE else View.GONE
        }

        // Also keep legacy shade-header strip in sync when present.
        val stripIv = qsHeaderImage as? android.widget.ImageView
        if (stripIv != null) {
            applyHeaderStripLayout(stripIv)
            if (headerImage != null) {
                if (stripIv.drawable !== headerImage) {
                    stripIv.setImageDrawable(headerImage)
                }
                stripIv.alpha = alpha
            }
            // Prefer Compose full-panel background; keep strip as fallback only.
            val useStrip = show && QsPanelBackgroundImageHost.get() == null
            stripIv.visibility = if (useStrip) View.VISIBLE else View.GONE
            QsHeaderAnimatable.setRunning(stripIv.drawable, useStrip)
        }
    }

    private fun updateHeaderImageVisibility() {
        val show = shouldShowHeaderBackground()

        val panelIv = findQsPanelBackgroundImage()
        qsPanelBackgroundImage = panelIv
        if (panelIv != null) {
            QsPanelBackgroundImageHost.applyLayout(context, panelIv)
            val hasImage = panelIv.drawable != null
            val shouldShowPanel = show && (hasImage || isHeaderImageEnabled())
            panelIv.visibility = if (shouldShowPanel && hasImage) View.VISIBLE else View.GONE
            if (shouldShowPanel && hasImage) {
                panelIv.alpha = computeHeaderBackgroundAlpha()
            }
            QsHeaderAnimatable.setRunning(panelIv.drawable, shouldShowPanel && hasImage)
            QsPanelBackgroundImageHost.applyDrawable(
                context,
                panelIv.drawable,
                shouldShowPanel && hasImage,
            )

            if (isHeaderImageEnabled() && !hasImage) {
                (headerMachine as? StatusBarHeaderMachine)?.updateEnablement()
            }
        }

        val stripIv = qsHeaderImage as? android.widget.ImageView
        if (stripIv != null) {
            applyHeaderStripLayout(stripIv)
            val useStrip = show && panelIv == null && stripIv.drawable != null
            stripIv.visibility = if (useStrip) View.VISIBLE else View.GONE
            QsHeaderAnimatable.setRunning(stripIv.drawable, useStrip)
        }

        if (show && panelIv == null && (qsHeaderImage as? android.widget.ImageView)?.drawable == null) {
            header.post {
                val drawable = (headerMachine as? StatusBarHeaderMachine)?.getCurrent()
                if (drawable != null) {
                    applyHeaderDrawable(drawable)
                } else {
                    (headerMachine as? StatusBarHeaderMachine)?.updateEnablement()
                }
            }
        }
    }

    private fun isQsPanelVisible(): Boolean {
        val root = header.rootView
        val qsPanel = root.findViewById<View?>(com.android.systemui.res.R.id.quick_settings_panel)
        val qsContainer = root.findViewById<View?>(com.android.systemui.res.R.id.quick_settings_container)
        return (qsPanel?.visibility == View.VISIBLE) || (qsContainer?.visibility == View.VISIBLE)
    }

    override fun onInit() {
        variableDateViewControllerFactory.create(date as VariableDateView).init()
        batteryMeterViewController.init()

        // battery settings same as in QS icons
        batteryMeterViewController.ignoreTunerUpdates()

        val fgColor =
            Utils.getColorAttrDefaultColor(header.context, android.R.attr.textColorPrimary)
        val bgColor =
            Utils.getColorAttrDefaultColor(header.context, android.R.attr.textColorPrimaryInverse)

        iconManager = tintedIconManagerFactory.create(iconContainer, StatusBarLocation.QS)
        iconManager.setTint(fgColor, bgColor)

        batteryIcon.updateColors(
            fgColor /* foreground */,
            bgColor /* background */,
            fgColor, /* single tone (current default) */
        )

        carrierIconSlots =
            listOf(header.context.getString(com.android.internal.R.string.status_bar_mobile))
        mShadeCarrierGroupController =
            shadeCarrierGroupControllerBuilder.setShadeCarrierGroup(mShadeCarrierGroup).build()

        privacyIconsController.onParentVisible()

        // Initialize header image view and apply default visibility
        qsHeaderImage = header.findViewById<View>(com.android.systemui.res.R.id.qs_header_image_view)
        updateHeaderImageVisibility()

        // Initialize full QS panel background image (lives in qs_panel.xml)
        // Try to find it in root view, but it might not be inflated yet
        qsPanelBackgroundImage =
            header.rootView.findViewById(com.android.systemui.res.R.id.qs_panel_background_image)
        
        // If not found in root view, try finding it after a layout pass
        if (qsPanelBackgroundImage == null) {
            header.post {
                qsPanelBackgroundImage =
                    header.rootView.findViewById(com.android.systemui.res.R.id.qs_panel_background_image)
                if (qsPanelBackgroundImage != null && headerMachine != null) {
                    // If we found it now and header machine is ready, trigger update
                    headerObserver?.let { observer ->
                        val drawable = headerMachine?.getCurrent()
                        if (drawable != null) {
                            observer.updateHeader(drawable, true)
                        }
                    }
                }
            }
        }

        // Hook StatusBarHeaderMachine to dynamically supply headers
        headerMachine = StatusBarHeaderMachine(context)
        (header as? androidx.constraintlayout.widget.ConstraintLayout)?.let {
            // if needed in future
        }
    }

    override fun onViewAttached() {
        privacyIconsController.chipVisibilityListener = chipVisibilityListener
        updateVisibility()
        updateTransition()
        updateCarrierGroupPadding()

        customClock.onScaleChangedListener = { updateCarrierGroupPadding() }

        header.setOnApplyWindowInsetsListener(insetListener)

        clock.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val newPivot = if (v.isLayoutRtl) v.width.toFloat() else 0f
            v.pivotX = newPivot
            v.pivotY = v.height.toFloat() / 2
        }
        clock.setOnClickListener { launchClockActivity() }
        customClock.setOnClickListener { launchCalendarActivity() }
        batteryIcon.setOnClickListener {
            activityStarter.postStartActivityDismissingKeyguard(
                Intent(Intent.ACTION_POWER_USAGE_SUMMARY), 0
            )
        }

        dumpManager.registerDumpable(this)
        configurationController.addCallback(configurationControllerListener)
        demoModeController.addCallback(demoModeReceiver)
        statusBarIconController.addIconGroup(iconManager)
        nextAlarmController.addCallback(nextAlarmCallback)
        keyguardStateController.addCallback(keyguardCallback)
        statusBarStateController.addCallback(statusBarStateCallback)
        updateResources()
        systemIconsHoverContainer.setOnHoverListener(
            statusOverlayHoverListenerFactory.createListener(systemIconsHoverContainer)
        )

        // tunerService.addTunable(this, QS_HEADER_CLOCK_STYLE) // Disabled - TunerService not available
        updateQsHeaderClockDateVisibility() // Update clock/date visibility based on custom clock setting

        // Subscribe header machine
        headerObserver = object: StatusBarHeaderMachine.IStatusBarHeaderMachineObserver {
            override fun updateHeader(headerImage: android.graphics.drawable.Drawable?, force: Boolean) {
                applyHeaderDrawable(headerImage)
            }
            override fun disableHeader() {
                // no-op
            }
            override fun refreshHeader() {
                // no-op
            }
        }
        // Find panel background image if not found yet (view might be inflated now)
        if (qsPanelBackgroundImage == null) {
            qsPanelBackgroundImage =
                header.rootView.findViewById(com.android.systemui.res.R.id.qs_panel_background_image)
        }
        
        (headerMachine as? StatusBarHeaderMachine)?.addObserver(headerObserver)
        QsPanelBackgroundImageHost.setOnViewRegisteredListener {
            updateHeaderImageVisibility()
            val drawable = (headerMachine as? StatusBarHeaderMachine)?.getCurrent()
            if (drawable != null) {
                headerObserver?.updateHeader(drawable, true)
            }
        }
        // Force update enablement to ensure header loads immediately
        (headerMachine as? StatusBarHeaderMachine)?.updateEnablement()
        // Also trigger a manual update to ensure image is applied
        if (isHeaderImageEnabled()) {
            header.post {
                val drawable = (headerMachine as? StatusBarHeaderMachine)?.getCurrent()
                if (drawable != null) {
                    headerObserver?.updateHeader(drawable, true)
                }
            }
        }
        
        // Register ContentObserver to watch for header image setting changes
        headerImageSettingsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (selfChange) {
                    return
                }
                updateHeaderImageVisibility()
                (headerMachine as? StatusBarHeaderMachine)?.updateEnablement()
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.STATUS_BAR_CUSTOM_HEADER),
            false,
            headerImageSettingsObserver,
            UserHandle.USER_CURRENT
        )
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.STATUS_BAR_CUSTOM_HEADER_IMAGE),
            false,
            headerImageSettingsObserver,
            UserHandle.USER_CURRENT
        )
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.STATUS_BAR_FILE_HEADER_IMAGE),
            false,
            headerImageSettingsObserver,
            UserHandle.USER_CURRENT
        )
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.STATUS_BAR_CUSTOM_HEADER_PROVIDER),
            false,
            headerImageSettingsObserver,
            UserHandle.USER_CURRENT
        )
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.STATUS_BAR_CUSTOM_HEADER_HEIGHT),
            false,
            headerImageSettingsObserver,
            UserHandle.USER_CURRENT
        )
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.STATUS_BAR_CUSTOM_HEADER_SHADOW),
            false,
            headerImageSettingsObserver,
            UserHandle.USER_CURRENT
        )

        qsClockStyleSettingsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                updateQsHeaderClockDateVisibility()
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor("qs_header_clock_style"),
            false,
            qsClockStyleSettingsObserver,
            UserHandle.USER_CURRENT,
        )
    }

    override fun onViewDetached() {
        customClock.onScaleChangedListener = null
        customClock.setOnClickListener(null)
        clock.setOnClickListener(null)
        privacyIconsController.chipVisibilityListener = null
        dumpManager.unregisterDumpable(this::class.java.simpleName)
        configurationController.removeCallback(configurationControllerListener)
        demoModeController.removeCallback(demoModeReceiver)
        statusBarIconController.removeIconGroup(iconManager)
        nextAlarmController.removeCallback(nextAlarmCallback)
        keyguardStateController.removeCallback(keyguardCallback)
        statusBarStateController.removeCallback(statusBarStateCallback)
        systemIconsHoverContainer.setOnHoverListener(null)
        // tunerService.removeTunable(this) // Disabled - TunerService not available
        headerObserver?.let { (headerMachine as? StatusBarHeaderMachine)?.removeObserver(it) }
        headerObserver = null
        QsPanelBackgroundImageHost.setOnViewRegisteredListener(null)
        // Unregister ContentObserver
        headerImageSettingsObserver?.let {
            context.contentResolver.unregisterContentObserver(it)
        }
        headerImageSettingsObserver = null
        qsClockStyleSettingsObserver?.let {
            context.contentResolver.unregisterContentObserver(it)
        }
        qsClockStyleSettingsObserver = null
    }

    // Disabled TunerService functionality
    // override fun onTuningChanged(key: String?, value: String?) {
    //     when (key) {
    //         QS_HEADER_CLOCK_STYLE -> {
    //             qsClockStyle = TunerService.parseInteger(value, 0)
    //             updateQsHeaderClockDateVisibility()
    //         }
    //         else -> return
    //     }
    // }

    fun disable(state1: Int, state2: Int, animate: Boolean) {
        val disabled = state2 and StatusBarManager.DISABLE2_QUICK_SETTINGS != 0
        if (disabled == qsDisabled) return
        qsDisabled = disabled
        updateVisibility()
        // Re-evaluate background visibility when state changes
        updateHeaderImageVisibility()
    }

    fun startCustomizingAnimation(show: Boolean, duration: Long) {
        header
            .animate()
            .setDuration(duration)
            .alpha(if (show) 0f else 1f)
            .setInterpolator(if (show) Interpolators.ALPHA_OUT else Interpolators.ALPHA_IN)
            .setListener(CustomizerAnimationListener(show))
            .start()
    }

    @VisibleForTesting
    internal fun launchClockActivity() {
        if (nextAlarmIntent != null) {
            activityStarter.postStartActivityDismissingKeyguard(nextAlarmIntent)
        } else {
            activityStarter.postStartActivityDismissingKeyguard(DEFAULT_CLOCK_INTENT, 0 /*delay */)
        }
    }

    @VisibleForTesting
    internal fun launchCalendarActivity() {
        val timeUri = CalendarContract.CONTENT_URI.buildUpon()
            .appendPath("time")
            .appendPath(System.currentTimeMillis().toString())
            .build()
        activityStarter.postStartActivityDismissingKeyguard(
            Intent(Intent.ACTION_VIEW).setData(timeUri),
            0,
        )
    }

    private fun loadConstraints() {
        // Use resources.getXml instead of passing the resource id due to bug b/205018300
        header
            .getConstraintSet(QQS_HEADER_CONSTRAINT)
            .load(context, resources.getXml(R.xml.qqs_header))
        val qsHeaderXml =
            if (isCustomQsClockEnabled()) R.xml.qs_header_custom else R.xml.qs_header
        header
            .getConstraintSet(QS_HEADER_CONSTRAINT)
            .load(context, resources.getXml(qsHeaderXml))
        header
            .getConstraintSet(LARGE_SCREEN_HEADER_CONSTRAINT)
            .load(context, resources.getXml(R.xml.large_screen_shade_header))
    }

    fun onCustomHeaderLayoutChanged() {
        updateQsHeaderClockDateVisibility()
    }

    private fun updateCarrierGroupPadding() {
        val clockView = if (isCustomQsClockEnabled()) customClock else clock
        clockView.doOnLayout {
            val separator =
                resources.getDimensionPixelSize(R.dimen.qs_header_carrier_separator_width)
            val maxClockWidth = if (isCustomQsClockEnabled()) {
                val scale = customClock.scaleX.coerceAtLeast(1f)
                // Carrier starts at clock_end_barrier (layout end); only pad scale overflow.
                val scaleOverflow = (clockView.width * (scale - 1f)).toInt().coerceAtLeast(0)
                scaleOverflow + separator
            } else {
                (clockView.width * resources.getFloat(R.dimen.qqs_expand_clock_scale)).toInt() +
                    separator
            }
            mShadeCarrierGroup.setPaddingRelative(maxClockWidth, 0, 0, 0)
        }
    }

    private fun updateConstraintsForInsets(view: MotionLayout, insets: WindowInsets) {
        val cutout = insets.displayCutout.also { this.cutout = it }

        val sbInsets: Insets = insetsProvider.getStatusBarContentInsetsForCurrentRotation()
        val cutoutLeft = sbInsets.left
        val cutoutRight = sbInsets.right
        val hasCornerCutout: Boolean = insetsProvider.currentRotationHasCornerCutout()
        updateQQSPaddings()
        // Set these guides as the left/right limits for content that lives in the top row, using
        // cutoutLeft and cutoutRight
        var changes =
            combinedShadeHeadersConstraintManager.edgesGuidelinesConstraints(
                if (view.isLayoutRtl) cutoutRight else cutoutLeft,
                header.paddingStart,
                if (view.isLayoutRtl) cutoutLeft else cutoutRight,
                header.paddingEnd,
            )

        if (cutout != null) {
            val topCutout = cutout.boundingRectTop
            if (topCutout.isEmpty || hasCornerCutout) {
                changes += combinedShadeHeadersConstraintManager.emptyCutoutConstraints()
            } else {
                changes +=
                    combinedShadeHeadersConstraintManager.centerCutoutConstraints(
                        view.isLayoutRtl,
                        (view.width - view.paddingLeft - view.paddingRight - topCutout.width()) / 2,
                    )
            }
        } else {
            changes += combinedShadeHeadersConstraintManager.emptyCutoutConstraints()
        }

        view.setPadding(view.paddingLeft, sbInsets.top, view.paddingRight, view.paddingBottom)
        view.updateAllConstraints(changes)
        updateBatteryMode()
        if (isCustomQsClockEnabled()) {
            updateCarrierGroupPadding()
        }
    }

    private fun updateBatteryMode() {
        qsBatteryModeController.getBatteryMode(cutout, qsExpandedFraction)?.let {
            batteryIcon.setPercentShowMode(it)
        }
    }

    private fun updateScrollY() {
        if (!largeScreenActive) {
            header.scrollY = qsScrollY
        }
    }

    private fun onShadeExpandedChanged() {
        if (qsVisible) {
            privacyIconsController.startListening()
        } else {
            privacyIconsController.stopListening()
        }
        updateVisibility()
        // Re-evaluate header image when shade visibility changes (e.g., entering/exiting keyguard)
        updateHeaderImageVisibility()
        updatePosition()
    }

    private fun onHeaderStateChanged() {
        updateTransition()
    }

    /**
     * If not using [combinedHeaders] this should only be visible on large screen. Else, it should
     * be visible any time the QQS/QS shade is open.
     */
    private fun updateVisibility() {
        val visibility =
            if (qsDisabled) {
                View.GONE
            } else if (qsVisible && !customizing) {
                View.VISIBLE
            } else {
                View.INVISIBLE
            }
        if (header.visibility != visibility) {
            header.visibility = visibility
            visible = visibility == View.VISIBLE
        }
        // Keep header image in sync with overall header visibility/keyguard state
        updateHeaderImageVisibility()
    }

    private fun updateTransition() {
        if (largeScreenActive) {
            logInstantEvent("Large screen constraints set")
            header.setTransition(LARGE_SCREEN_HEADER_TRANSITION_ID)
            systemIconsHoverContainer.isClickable = true
            systemIconsHoverContainer.setOnClickListener { shadeCollapseAction?.run() }
        } else {
            logInstantEvent("Small screen constraints set")
            header.setTransition(HEADER_TRANSITION_ID)
            systemIconsHoverContainer.setOnClickListener(null)
            systemIconsHoverContainer.isClickable = false
        }
        header.jumpToState(header.startState)
        updatePosition()
        updateScrollY()
    }

    private fun updatePosition() {
        if (!largeScreenActive && visible) {
            val fraction = qsExpandedFraction.coerceIn(0f, 1f)
            logInstantEvent("updatePosition: $fraction")
            header.progress = fraction
            updateBatteryMode()
            customClock.updateExpandedState(fraction)
            updateCarrierGroupPadding()
        }
    }

    private fun logInstantEvent(message: String) {
        Trace.instantForTrack(TRACE_TAG_APP, "LargeScreenHeaderController", message)
    }

    private fun updateListeners() {
        mShadeCarrierGroupController.setListening(visible)
        if (visible) {
            singleCarrier = mShadeCarrierGroupController.isSingleCarrier
            updateIgnoredSlots()
            mShadeCarrierGroupController.setOnSingleCarrierChangedListener {
                singleCarrier = it
                updateIgnoredSlots()
            }
        } else {
            mShadeCarrierGroupController.setOnSingleCarrierChangedListener(null)
        }
    }

    private fun updateIgnoredSlots() {
        // switching from QQS to QS state halfway through the transition
        if (singleCarrier || (!largeScreenActive && qsExpandedFraction < 0.5)) {
            iconContainer.removeIgnoredSlots(carrierIconSlots)
        } else {
            iconContainer.addIgnoredSlots(carrierIconSlots)
        }
    }

    private fun updateResources() {
        roundedCorners = resources.getDimensionPixelSize(R.dimen.rounded_corner_content_padding)
        val padding = resources.getDimensionPixelSize(R.dimen.qs_panel_padding)
        header.setPadding(padding, header.paddingTop, padding, header.paddingBottom)
        updateQQSPaddings()
        qsBatteryModeController.updateResources()

        val textColor = Utils.getColorAttrDefaultColor(context, android.R.attr.textColorPrimary)
        val colorStateList = Utils.getColorAttr(context, android.R.attr.textColorPrimary)
        if (textColor != textColorPrimary) {
            val textColorSecondary = Utils.getColorAttrDefaultColor(context,
                    android.R.attr.textColorSecondary)
            textColorPrimary = textColor
            if (iconManager != null) {
                iconManager.setTint(
                    textColorPrimary,
                    Utils.getColorAttrDefaultColor(context, android.R.attr.textColorPrimaryInverse),
                )
            }
            clock.setTextColor(textColorPrimary)
            date.setTextColor(textColorPrimary)
            mShadeCarrierGroup.updateColors(textColorPrimary, colorStateList)
            batteryIcon.updateColors(textColorPrimary, textColorSecondary, textColorPrimary)
        }
    }

    private fun updateQQSPaddings() {
        val clockPaddingStart =
            resources.getDimensionPixelSize(R.dimen.status_bar_left_clock_starting_padding)
        val clockPaddingEnd =
            resources.getDimensionPixelSize(R.dimen.status_bar_left_clock_end_padding)
        clock.setPaddingRelative(
            clockPaddingStart,
            clock.paddingTop,
            clockPaddingEnd,
            clock.paddingBottom,
        )
        customClock.setPaddingRelative(
            clockPaddingStart,
            customClock.paddingTop,
            clockPaddingEnd,
            customClock.paddingBottom,
        )
    }

    override fun dump(pw: PrintWriter, args: Array<out String>) {
        pw.println("visible: $visible")
        pw.println("shadeExpanded: $qsVisible")
        pw.println("shadeExpandedFraction: $shadeExpandedFraction")
        pw.println("active: $largeScreenActive")
        pw.println("qsExpandedFraction: $qsExpandedFraction")
        pw.println("qsScrollY: $qsScrollY")
        pw.println("currentState: ${header.currentState.stateToString()}")
    }

    private fun MotionLayout.updateConstraints(@IdRes state: Int, update: ConstraintChange) {
        val constraints = getConstraintSet(state)
        constraints.update()
        updateState(state, constraints)
    }

    /**
     * Updates the [ConstraintSet] for the case of combined headers.
     *
     * Only non-`null` changes are applied to reduce the number of rebuilding in the [MotionLayout].
     */
    private fun MotionLayout.updateAllConstraints(updates: ConstraintsChanges) {
        if (updates.qqsConstraintsChanges != null) {
            updateConstraints(QQS_HEADER_CONSTRAINT, updates.qqsConstraintsChanges)
        }
        if (updates.qsConstraintsChanges != null) {
            updateConstraints(QS_HEADER_CONSTRAINT, updates.qsConstraintsChanges)
        }
        if (updates.largeScreenConstraintsChanges != null) {
            updateConstraints(LARGE_SCREEN_HEADER_CONSTRAINT, updates.largeScreenConstraintsChanges)
        }
    }

    @VisibleForTesting internal fun simulateViewDetached() = this.onViewDetached()

    inner class CustomizerAnimationListener(private val enteringCustomizing: Boolean) :
        AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: Animator) {
            super.onAnimationEnd(animation)
            header.animate().setListener(null)
            if (enteringCustomizing) {
                customizing = true
            }
        }

        override fun onAnimationStart(animation: Animator) {
            super.onAnimationStart(animation)
            if (!enteringCustomizing) {
                customizing = false
            }
        }
    }
}
