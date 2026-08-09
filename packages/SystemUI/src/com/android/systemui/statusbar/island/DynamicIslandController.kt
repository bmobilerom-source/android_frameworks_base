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

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.database.ContentObserver
import android.net.Uri
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import com.android.compose.theme.PlatformTheme
import com.android.systemui.res.R
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.shade.ShadeController
import com.android.systemui.statusbar.NotificationListener
import com.android.systemui.statusbar.NotificationMediaManager
import com.android.systemui.statusbar.phone.ongoingcall.domain.interactor.OngoingCallInteractor
import com.android.systemui.statusbar.phone.ongoingcall.shared.model.OngoingCallModel
import com.android.systemui.statusbar.policy.BatteryController
import com.android.systemui.statusbar.policy.KeyguardStateController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** @LineageExtension Dynamic Island controller for the status bar cutout region. */
class DynamicIslandController(
    private val context: Context,
    private val composeView: ComposeView,
    private val overlayHost: DynamicIslandOverlayHost,
    private val notificationListener: NotificationListener,
    private val mediaManager: NotificationMediaManager,
    private val batteryController: BatteryController,
    private val keyguardStateController: KeyguardStateController,
    private val activityStarter: ActivityStarter,
    private val shadeController: ShadeController,
    private val ongoingCallInteractor: OngoingCallInteractor,
    private val applicationScope: CoroutineScope,
    private val notificationSuppressor: DynamicIslandNotificationSuppressor,
) : NotificationListener.NotificationHandler,
    NotificationMediaManager.MediaListener,
    BatteryController.BatteryStateChangeCallback,
    KeyguardStateController.Callback {

    private val handler = Handler(Looper.getMainLooper())
    private val settingsRepository = IslandSettingsRepository(context, handler)
    private val uiState = mutableStateOf(IslandUiState())

    private var settings: IslandSettings = IslandSettings()
    private var displayState: IslandDisplayState = IslandDisplayState.CLOSED
    private var activeContent: IslandContent = IslandContent(IslandContentType.NONE, "")
    private var pendingNotification: IslandContent? = null
    private var activeNotification: StatusBarNotification? = null
    private var mediaContent: IslandContent? = null
    private var callContent: IslandContent? = null
    private var activeCallIntent: PendingIntent? = null
    private var batteryContent: IslandContent? = null
    private var lastBatteryPlugged = false
    private var collapseRunnable: Runnable? = null
    private var lastCutout: android.view.DisplayCutout? = null

    private var setupObserver: ContentObserver? = null
    private var callCollectJob: Job? = null
    private var started = false
    private var starting = false
    private var startGeneration = 0
    private var composeInitialized = false
    private var callbacksRegistered = false
    private var settingsRegistered = false
    private var attachRetryCount = 0
    private var callUiHidden = false
    private var mediaUiHidden = false
    private var batteryUiHidden = false
    private val dismissedNotificationKeys = mutableSetOf<String>()
    private var lastMasterEnabled: Boolean? = null

    fun isStarted(): Boolean = started

    fun start() {
        if (started || starting) {
            return
        }
        if (!isUserSetupComplete()) {
            Log.d(TAG, "Deferring Dynamic Island until setup wizard completes")
            registerSetupObserver()
            return
        }
        startInternal()
    }

    /** Re-applies settings and layout after duplicate bind() calls at startup. */
    fun requestUiRefresh() {
        if (!started) {
            start()
            return
        }
        handler.post {
            if (!started) {
                return@post
            }
            overlayHost.attachIfNeeded()
            composeView.requestApplyInsets()
            refreshSettingsAndUiSafe()
            publishUi()
        }
    }

    private fun registerSetupObserver() {
        if (setupObserver != null) {
            return
        }
        setupObserver =
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    if (isUserSetupComplete()) {
                        unregisterSetupObserver()
                        startInternal()
                    }
                }
            }.also { observer ->
                context.contentResolver.registerContentObserver(
                    Settings.Secure.getUriFor(Settings.Secure.USER_SETUP_COMPLETE),
                    false,
                    observer,
                )
            }
    }

    private fun unregisterSetupObserver() {
        setupObserver?.let { context.contentResolver.unregisterContentObserver(it) }
        setupObserver = null
    }

    private fun startInternal() {
        if (started || starting) {
            return
        }
        starting = true
        val generation = ++startGeneration
        handler.post {
            starting = false
            if (started || generation != startGeneration) {
                return@post
            }
            try {
                if (!overlayHost.attachIfNeeded()) {
                    attachRetryCount++
                    if (attachRetryCount <= 5) {
                        Log.w(TAG, "Dynamic Island overlay not attached; retry $attachRetryCount/5")
                        handler.postDelayed({ startInternal() }, 1000L)
                    } else {
                        Log.e(TAG, "Dynamic Island overlay attach gave up after retries")
                    }
                    return@post
                }
                attachRetryCount = 0
                if (!composeView.isAttachedToWindow) {
                    Log.w(TAG, "Compose host not attached; delaying Dynamic Island start")
                    composeView.addOnAttachStateChangeListener(
                        object : View.OnAttachStateChangeListener {
                            override fun onViewAttachedToWindow(v: View) {
                                composeView.removeOnAttachStateChangeListener(this)
                                startInternal()
                            }

                            override fun onViewDetachedFromWindow(v: View) = Unit
                        },
                    )
                    return@post
                }
                if (!composeInitialized) {
                    composeView.setOnApplyWindowInsetsListener { v, insets ->
                        lastCutout = insets.displayCutout
                        v.post { publishUi() }
                        insets
                    }
                    composeView.requestApplyInsets()
                    lastCutout = composeView.rootWindowInsets?.displayCutout
                    val islandCallbacks = callbacks()
                    composeView.setContent {
                        PlatformTheme {
                            DynamicIslandCompose(
                                stateHolder = uiState,
                                callbacks = islandCallbacks,
                            )
                        }
                    }
                    composeInitialized = true
                    Log.d(TAG, "Compose content initialized")
                }
                registerSettingsIfNeeded()
                registerCallbacksIfNeeded()
                startCallCollection()
                refreshSettingsAndUiSafe()
                seedFromActiveNotifications()
                started = true
                publishUi()
                handler.postDelayed({ publishUi() }, 500L)
                Log.i(
                    TAG,
                    "Started: enabled=${settings.enabled} autoCutout=${settings.autoCutout} " +
                        "settingsActive=${isSettingsActive()} " +
                        "keyguard=${keyguardStateController.isShowing} " +
                        "display=${displayWidthPx()}x${displayHeightPx()}",
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start Dynamic Island", e)
                rollbackFailedStart()
            }
        }
    }

    private fun rollbackFailedStart() {
        started = false
        composeView.visibility = View.GONE
        overlayHost.setOverlayVisible(false)
        overlayHost.updateTouchableRegion(null)
    }

    private fun registerSettingsIfNeeded() {
        if (settingsRegistered) {
            return
        }
        settingsRepository.onSettingsChanged = { refreshSettingsAndUiSafe() }
        settingsRepository.register()
        settingsRegistered = true
    }

    private fun registerCallbacksIfNeeded() {
        if (callbacksRegistered) {
            return
        }
        try {
            notificationListener.addNotificationHandler(this)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Notification handler already registered", e)
        }
        mediaManager.addCallback(this)
        batteryController.addCallback(this)
        keyguardStateController.addCallback(this)
        callbacksRegistered = true
    }

    private fun displayWidthPx(): Int = composeView.resources.displayMetrics.widthPixels

    private fun displayHeightPx(): Int = composeView.resources.displayMetrics.heightPixels

    private fun statusBarHeightPx(): Int =
        composeView.resources.getDimensionPixelSize(com.android.internal.R.dimen.status_bar_height)

    private fun computePillWidthPx(displayState: IslandDisplayState): Int {
        val metrics = composeView.resources.displayMetrics
        val compactPx = IslandLayoutCalculator.compactPillSizePx(metrics.density)
        return when (displayState) {
            IslandDisplayState.CLOSED -> compactPx
            IslandDisplayState.OPENED -> {
                val dp = IslandLayoutSizes.openedWidthDp(settings.width, activeContent)
                TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP,
                    dp,
                    metrics,
                ).toInt().coerceAtLeast(compactPx)
            }
            IslandDisplayState.EXPANDED -> {
                val marginPx =
                    TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP,
                        32f,
                        metrics,
                    ).toInt()
                val maxExpandedPx =
                    TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP,
                        360f,
                        metrics,
                    ).toInt()
                (displayWidthPx() - marginPx).coerceAtMost(maxExpandedPx).coerceAtLeast(compactPx)
            }
        }
    }

    private fun computePillHeightPx(displayState: IslandDisplayState): Int {
        val metrics = composeView.resources.displayMetrics
        val density = metrics.density
        val compactPx = IslandLayoutCalculator.compactPillSizePx(density)
        return when (displayState) {
            IslandDisplayState.CLOSED -> compactPx
            IslandDisplayState.OPENED -> {
                val dp =
                    IslandLayoutSizes.openedHeightDp(
                        content = activeContent,
                        additionalNotificationCount = computeAdditionalNotificationCount(),
                        idle = false,
                    )
                (dp * density).toInt().coerceAtLeast(compactPx)
            }
            IslandDisplayState.EXPANDED -> {
                val dp =
                    IslandLayoutSizes.expandedMinHeightDp(
                        content = activeContent,
                        settingsHeightDp = settings.height,
                        additionalNotificationCount = computeAdditionalNotificationCount(),
                    )
                (dp * density).toInt().coerceAtLeast(compactPx)
            }
        }
    }

    private fun computeLayoutPosition(
        idle: Boolean,
        displayState: IslandDisplayState,
    ): IslandLayoutPosition {
        val metrics = composeView.resources.displayMetrics
        val userOffsetXPx = (settings.positionX * metrics.density).toInt()
        val userOffsetYPx = (settings.positionY * metrics.density).toInt()
        return IslandLayoutCalculator.compute(
            displayWidth = displayWidthPx(),
            displayHeight = displayHeightPx(),
            statusBarHeightPx = statusBarHeightPx(),
            cutout = lastCutout,
            pillWidthPx = computePillWidthPx(displayState),
            pillHeightPx = computePillHeightPx(displayState),
            idle = idle,
            userOffsetXPx = userOffsetXPx,
            userOffsetYPx = userOffsetYPx,
            density = metrics.density,
        )
    }

    private fun seedFromActiveNotifications() {
        if (!canProcessIslandEvents() || !settings.pluginNotification) {
            return
        }
        try {
            val notifications = notificationListener.activeNotifications ?: return
            for (sbn in notifications.reversed()) {
                if (shouldAcceptNotification(sbn)) {
                    pendingNotification = notificationToContent(sbn, null)
                    activeNotification = sbn
                    displayState = displayStateForNewAlert()
                    recomputeActiveContent()
                    scheduleAutoCollapse()
                    return
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to seed from active notifications", e)
        }
    }

    private fun isUserSetupComplete(): Boolean {
        return try {
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.USER_SETUP_COMPLETE,
                0,
            ) == 1
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read setup complete state", e)
            false
        }
    }

    fun destroy() {
        started = false
        starting = false
        startGeneration++
        cancelAutoCollapse()
        callCollectJob?.cancel()
        callCollectJob = null
        unregisterSetupObserver()
        if (settingsRegistered) {
            settingsRepository.unregister()
            settingsRegistered = false
        }
        if (callbacksRegistered) {
            mediaManager.removeCallback(this)
            batteryController.removeCallback(this)
            keyguardStateController.removeCallback(this)
            callbacksRegistered = false
        }
        composeInitialized = false
        composeView.setOnApplyWindowInsetsListener(null)
        handler.post {
            composeView.visibility = View.GONE
            overlayHost.setOverlayVisible(false)
            overlayHost.updateTouchableRegion(null)
        }
    }

    private fun callbacks() =
        DynamicIslandCallbacks(
            onTap = {
                when (activeContent.type) {
                    IslandContentType.CALL -> openActiveCall()
                    else ->
                        if (displayState == IslandDisplayState.EXPANDED) {
                            shrink()
                        } else {
                            expand()
                        }
                }
            },
            onDismiss = { dismissActiveContent() },
            onPlayPause = { toggleMediaPlayback() },
            onSkipNext = { mediaManager.getMediaController()?.transportControls?.skipToNext() },
            onSkipPrevious = {
                mediaManager.getMediaController()?.transportControls?.skipToPrevious()
            },
            onNotificationAction = { index -> performNotificationAction(index) },
            onOpenNotification = { openActiveNotification() },
            onOpenCall = { openActiveCall() },
            onPillBoundsChanged = { bounds ->
                handler.post {
                    if (!started || bounds.isEmpty) {
                        return@post
                    }
                    overlayHost.updateTouchableRegion(bounds)
                }
            },
            onAdditionalCountTap = { openNotificationShade() },
        )

    private fun startCallCollection() {
        callCollectJob?.cancel()
        callCollectJob =
            applicationScope.launch {
                ongoingCallInteractor.ongoingCallState.collectLatest { state ->
                    handler.post { updateOngoingCallState(state) }
                }
            }
    }

    private fun updateOngoingCallState(state: OngoingCallModel) {
        if (!canProcessIslandEvents() || !settings.pluginCall) {
            callContent = null
            activeCallIntent = null
            recomputeActiveContent()
            publishUi()
            return
        }
        when (state) {
            is OngoingCallModel.InCall -> {
                callUiHidden = false
                val caller = callerTitleForCall(state.notificationKey)
                val callTitle =
                    caller
                        ?: context.getString(R.string.dynamic_island_call_in_progress)
                callContent =
                    IslandContent(
                        type = IslandContentType.CALL,
                        title = callTitle,
                        subtitle = context.getString(R.string.dynamic_island_call_in_progress),
                        detail =
                            if (caller != null) {
                                context.getString(R.string.dynamic_island_call_in_progress)
                            } else {
                                ""
                            },
                        compactSubtitle = IslandCallFormatter.formatElapsed(state.startTimeMs),
                        callStartTimeMs = state.startTimeMs,
                        notificationKey = state.notificationKey,
                    )
                activeCallIntent = state.intent
                cancelAutoCollapse()
                if (displayState == IslandDisplayState.CLOSED ||
                    activeContent.type != IslandContentType.CALL
                ) {
                    displayState = IslandDisplayState.OPENED
                }
            }
            else -> {
                callContent = null
                activeCallIntent = null
                callUiHidden = false
            }
        }
        recomputeActiveContent()
        publishUi()
    }

    private fun openActiveCall() {
        val intent = activeCallIntent ?: return
        try {
            activityStarter.startPendingIntentDismissingKeyguard(
                intent,
                null,
                composeView,
            )
            Log.d(TAG, "Returned to ongoing call")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to open ongoing call", e)
        }
    }

    private fun refreshSettingsAndUiSafe() {
        try {
            refreshSettingsAndUi()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to refresh Dynamic Island UI", e)
            composeView.visibility = View.GONE
            uiState.value = IslandUiState()
        }
    }

    private fun refreshSettingsAndUi() {
        var incoming = settingsRepository.readSettings()
        if (lastMasterEnabled == true && !incoming.enabled) {
            settingsRepository.clearAutoCutoutSetting()
            incoming = settingsRepository.readSettings()
        }
        if (incoming.enabled && lastMasterEnabled != true) {
            // Mutual exclusion with Bubble Notice.
            com.android.systemui.statusbar.bubblenotice.BubbleNoticeMutex.disableBubbleNotice(
                context.contentResolver,
            )
        }
        lastMasterEnabled = incoming.enabled
        settings = incoming
        notificationSuppressor.update(isSettingsActive(), settings)
        recomputeActiveContent()
        publishUi()
        Log.d(
            TAG,
            "Settings: enabled=${settings.enabled} autoCutout=${settings.autoCutout} " +
                "featureVisible=${isFeatureVisible()}",
        )
    }

    /** Island stays off during setup wizard; optionally hidden on the lock screen. */
    private fun isKeyguardBlocked(): Boolean {
        return keyguardStateController.isShowing && settings.hideOnKeyguard
    }

    private fun canProcessIslandEvents(): Boolean {
        return started && isUserSetupComplete() && !isKeyguardBlocked()
    }

    private fun isSettingsActive(): Boolean {
        if (!started || !isUserSetupComplete()) {
            return false
        }
        return settingsRepository.isFeatureEnabled(settings)
    }

    private fun resolveCutout(): android.view.DisplayCutout? {
        lastCutout?.let { return it }
        composeView.rootWindowInsets?.displayCutout?.let { return it }
        return try {
            context.display?.cutout
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read display cutout", e)
            null
        }
    }

    private fun isFeatureVisible(): Boolean {
        return isSettingsActive() && !isKeyguardBlocked()
    }

    private fun publishUi() {
        handler.post {
            if (!started) {
                return@post
            }
            try {
                val settingsActive = isSettingsActive()
                val canShow = isFeatureVisible()
                val hasContent = activeContent.type != IslandContentType.NONE
                val showIdle = canShow && settingsActive && !hasContent
                val showPill = canShow && (hasContent || showIdle)
                val effectiveDisplayState =
                    when {
                        !showPill -> IslandDisplayState.CLOSED
                        showIdle -> IslandDisplayState.CLOSED
                        displayState == IslandDisplayState.CLOSED && hasContent ->
                            IslandDisplayState.OPENED
                        else -> displayState
                    }
                val layout =
                    computeLayoutPosition(
                        idle = showIdle,
                        displayState = effectiveDisplayState,
                    )
                uiState.value =
                    IslandUiState(
                        visible = showPill,
                        idle = showIdle,
                        anchor = layout.anchor,
                        offsetXPx = layout.offsetXPx,
                        offsetYPx = layout.offsetYPx,
                        displayState = effectiveDisplayState,
                        settings = settings,
                        content =
                            if (hasContent) {
                                activeContent
                            } else {
                                IslandContent(IslandContentType.NONE, "")
                            },
                        additionalNotificationCount = computeAdditionalNotificationCount(),
                    )
                // Keep overlay window up whenever the feature is on (was visible before touch fix).
                // Compose + touch region only activate when the pill should draw.
                val overlayUp = settingsActive && !isKeyguardBlocked()
                overlayHost.setOverlayVisible(overlayUp)
                composeView.visibility = if (showPill) View.VISIBLE else View.GONE
                if (showPill) {
                    val pillBounds =
                        IslandLayoutCalculator.computePillBounds(
                            displayWidth = displayWidthPx(),
                            displayHeight = displayHeightPx(),
                            layout = layout,
                            pillWidthPx = computePillWidthPx(effectiveDisplayState),
                            pillHeightPx = computePillHeightPx(effectiveDisplayState),
                        )
                    overlayHost.updateTouchableRegion(pillBounds)
                    composeView.requestLayout()
                    composeView.invalidate()
                } else {
                    overlayHost.updateTouchableRegion(null)
                }
                if (!showPill) {
                    Log.d(
                        TAG,
                        "publishUi hidden: settingsActive=$settingsActive canShow=$canShow " +
                            "enabled=${settings.enabled} autoCutout=${settings.autoCutout} " +
                            "started=$started setup=${isUserSetupComplete()} " +
                            "keyguard=${keyguardStateController.isShowing} " +
                            "overlayAttached=${overlayHost.isAttached()}",
                    )
                } else {
                    Log.d(
                        TAG,
                        "publishUi visible: showIdle=$showIdle hasContent=$hasContent " +
                            "anchor=${layout.anchor} offset=(${layout.offsetXPx},${layout.offsetYPx})",
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to publish Dynamic Island UI", e)
                composeView.visibility = View.GONE
                overlayHost.setOverlayVisible(false)
                overlayHost.updateTouchableRegion(null)
                uiState.value = IslandUiState()
            }
        }
    }

    private fun displayStateForNewAlert(): IslandDisplayState {
        return if (settings.peekOnly) {
            IslandDisplayState.OPENED
        } else {
            IslandDisplayState.EXPANDED
        }
    }

    private fun openNotificationShade() {
        if (!settings.badgeOpensShade) {
            return
        }
        try {
            shadeController.animateExpandShade()
            shrink()
            Log.d(TAG, "Opened notification shade from +N badge")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to open notification shade", e)
        }
    }

    private fun expand() {
        if (activeContent.type == IslandContentType.NONE) return
        displayState = IslandDisplayState.EXPANDED
        cancelAutoCollapse()
        performExpandHaptic()
        publishUi()
    }

    private fun performExpandHaptic() {
        try {
            composeView.performHapticFeedback(
                HapticFeedbackConstants.CONTEXT_CLICK,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
            )
        } catch (e: Exception) {
            Log.w(TAG, "Haptic feedback on expand failed", e)
        }
    }

    /** Count of other active alerts besides the one currently shown (for "+N" badge). */
    private fun computeAdditionalNotificationCount(): Int {
        if (!settings.pluginNotification) {
            return 0
        }
        val total = countEligibleActiveNotifications()
        return if (total > 1) total - 1 else 0
    }

    private fun countEligibleActiveNotifications(): Int {
        return try {
            notificationListener.getActiveNotifications()
                ?.count { shouldAcceptNotification(it) }
                ?: 0
        } catch (e: Exception) {
            Log.w(TAG, "Unable to count active notifications for island badge", e)
            0
        }
    }

    private fun shrink() {
        displayState =
            if (activeContent.type == IslandContentType.NONE) {
                IslandDisplayState.CLOSED
            } else {
                IslandDisplayState.OPENED
            }
        scheduleAutoCollapse()
        publishUi()
    }

    private fun dismissActiveContent() {
        when (activeContent.type) {
            IslandContentType.CALL -> {
                callUiHidden = true
                displayState = IslandDisplayState.CLOSED
                cancelAutoCollapse()
                recomputeActiveContent()
                publishUi()
                return
            }
            IslandContentType.NOTIFICATION -> {
                activeNotification?.key?.let { dismissedNotificationKeys.add(it) }
                pendingNotification?.notificationKey?.let { dismissedNotificationKeys.add(it) }
                pendingNotification = null
                activeNotification = null
            }
            IslandContentType.MEDIA -> {
                mediaContent = null
                mediaUiHidden = true
            }
            IslandContentType.BATTERY -> {
                batteryUiHidden = true
                batteryContent = null
            }
            IslandContentType.NONE -> Unit
        }
        displayState = IslandDisplayState.CLOSED
        cancelAutoCollapse()
        recomputeActiveContent()
        publishUi()
    }

    private fun performNotificationAction(index: Int) {
        val sbn = activeNotification ?: return
        val actions = sbn.notification.actions ?: return
        if (index !in actions.indices) return
        try {
            activityStarter.startPendingIntentDismissingKeyguard(
                actions[index].actionIntent,
                null,
                composeView,
            )
            scheduleAutoCollapse()
        } catch (e: Exception) {
            Log.w(TAG, "Notification action failed", e)
        }
    }

    private fun openActiveNotification() {
        val sbn = activeNotification ?: return
        val intent = sbn.notification.contentIntent ?: return
        try {
            activityStarter.startPendingIntentDismissingKeyguard(
                intent,
                null,
                composeView,
            )
            displayState = IslandDisplayState.CLOSED
            pendingNotification = null
            activeNotification = null
            cancelAutoCollapse()
            recomputeActiveContent()
            publishUi()
            Log.d(TAG, "Opened notification for ${sbn.packageName}")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to open notification", e)
        }
    }

    private fun recomputeActiveContent() {
        activeContent =
            listOfNotNull(
                if (settings.pluginCall && !callUiHidden) callContent else null,
                if (settings.pluginNotification) pendingNotification else null,
                if (settings.pluginMedia && !mediaUiHidden) mediaContent else null,
                if (settings.pluginBattery && !batteryUiHidden) batteryContent else null,
            ).firstOrNull() ?: IslandContent(IslandContentType.NONE, "")

        if (activeContent.type == IslandContentType.NONE) {
            displayState = IslandDisplayState.CLOSED
        } else if (isPersistentContent(activeContent.type)) {
            cancelAutoCollapse()
            if (displayState == IslandDisplayState.CLOSED) {
                displayState = IslandDisplayState.OPENED
            }
        } else if (displayState == IslandDisplayState.CLOSED) {
            displayState = IslandDisplayState.OPENED
            scheduleAutoCollapse()
        }
    }

    private fun isPersistentContent(type: IslandContentType): Boolean {
        return type == IslandContentType.CALL
    }

    private fun scheduleAutoCollapse() {
        if (isPersistentContent(activeContent.type)) {
            cancelAutoCollapse()
            return
        }
        cancelAutoCollapse()
        val delayMs = settings.autoHideMs.coerceIn(MIN_AUTO_HIDE_MS, MAX_AUTO_HIDE_MS)
        collapseRunnable =
            Runnable {
                displayState = IslandDisplayState.CLOSED
                pendingNotification = null
                activeNotification = null
                // Do not preserve charging content after timeout; otherwise the
                // recompute path re-opens the island while still plugged in.
                batteryContent = null
                recomputeActiveContent()
                publishUi()
            }.also { handler.postDelayed(it, delayMs) }
    }

    private fun cancelAutoCollapse() {
        collapseRunnable?.let { handler.removeCallbacks(it) }
        collapseRunnable = null
    }

    private fun toggleMediaPlayback() {
        val controller = mediaManager.getMediaController() ?: return
        val state = controller.playbackState?.state ?: return
        val controls = controller.transportControls
        if (state == PlaybackState.STATE_PLAYING) {
            controls.pause()
        } else {
            controls.play()
        }
    }

    private fun shouldAcceptNotification(sbn: StatusBarNotification): Boolean {
        return IslandNotificationRules.shouldHandle(sbn, settings)
    }

    private fun notificationToContent(
        sbn: StatusBarNotification,
        rankingMap: NotificationListenerService.RankingMap?,
    ): IslandContent {
        val notification = sbn.notification
        val fallback = context.getString(R.string.dynamic_island_notification_fallback)
        val lines = IslandContentDetails.fromNotification(sbn, fallback)
        val appLabel = loadAppLabel(sbn.packageName)
        val icon = loadNotificationIcon(notification)
        val navLine =
            if (settings.navigationHints) {
                IslandNavigationHints.turnLine(sbn)
            } else {
                ""
            }
        val compactSubtitle =
            navLine.ifEmpty { lines.compactSubtitle }
        val (isLow, isHigh) = resolvePriorityFlags(sbn, rankingMap)
        val actions =
            notification.actions
                ?.mapIndexed { index, action ->
                    IslandNotificationAction(
                        label = action.title?.toString()?.takeIf { it.isNotBlank() } ?: "Action",
                        index = index,
                    )
                }
                ?.take(MAX_NOTIFICATION_ACTIONS)
                ?: emptyList()
        return IslandContent(
            type = IslandContentType.NOTIFICATION,
            title = lines.title,
            subtitle = lines.subtitle,
            detail = lines.detail,
            compactSubtitle = compactSubtitle,
            navigationLine = navLine,
            isLowPriority = isLow,
            isHighPriority = isHigh,
            packageName = sbn.packageName,
            appLabel = appLabel,
            iconDrawable = icon,
            notificationKey = sbn.key,
            actions = actions,
        )
    }

    private fun resolvePriorityFlags(
        sbn: StatusBarNotification,
        rankingMap: NotificationListenerService.RankingMap?,
    ): Pair<Boolean, Boolean> {
        if (!settings.priorityStyling) {
            return false to false
        }
        val ranking = NotificationListenerService.Ranking()
        val importance =
            if (rankingMap != null && rankingMap.getRanking(sbn.key, ranking)) {
                ranking.importance
            } else {
                notificationImportanceFallback(sbn.notification)
            }
        val isLow =
            importance <= NotificationManager.IMPORTANCE_LOW
        val isHigh =
            importance >= NotificationManager.IMPORTANCE_HIGH
        return isLow to isHigh
    }

    private fun notificationImportanceFallback(notification: Notification): Int {
        return when (notification.priority) {
            Notification.PRIORITY_MIN -> NotificationManager.IMPORTANCE_MIN
            Notification.PRIORITY_LOW -> NotificationManager.IMPORTANCE_LOW
            Notification.PRIORITY_HIGH -> NotificationManager.IMPORTANCE_HIGH
            Notification.PRIORITY_MAX -> NotificationManager.IMPORTANCE_MAX
            else -> NotificationManager.IMPORTANCE_DEFAULT
        }
    }

    private fun callerTitleForCall(notificationKey: String): String? {
        if (notificationKey.isEmpty()) {
            return null
        }
        return try {
            notificationListener.getActiveNotifications()
                ?.firstOrNull { it.key == notificationKey }
                ?.let { sbn ->
                    sbn.notification.extras
                        ?.getCharSequence(Notification.EXTRA_TITLE)
                        ?.toString()
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read call notification title", e)
            null
        }
    }

    private fun loadAppLabel(packageName: String): String {
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    private fun loadNotificationIcon(notification: Notification): Drawable? {
        return try {
            notification.smallIcon?.loadDrawable(context)
        } catch (e: Exception) {
            null
        }
    }

    override fun onNotificationPosted(
        sbn: StatusBarNotification,
        rankingMap: NotificationListenerService.RankingMap,
    ) {
        if (!started || !canProcessIslandEvents() || !shouldAcceptNotification(sbn)) return
        if (sbn.key in dismissedNotificationKeys) return
        if (callContent != null && settings.pluginCall) return
        pendingNotification = notificationToContent(sbn, rankingMap)
        activeNotification = sbn
        displayState = displayStateForNewAlert()
        recomputeActiveContent()
        scheduleAutoCollapse()
        publishUi()
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification,
        rankingMap: NotificationListenerService.RankingMap,
    ) {
        dismissedNotificationKeys.remove(sbn.key)
        if (activeNotification?.key == sbn.key ||
            pendingNotification?.notificationKey == sbn.key
        ) {
            pendingNotification = null
            activeNotification = null
            recomputeActiveContent()
            publishUi()
        }
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification,
        rankingMap: NotificationListenerService.RankingMap,
        reason: Int,
    ) {
        onNotificationRemoved(sbn, rankingMap)
    }

    override fun onNotificationRankingUpdate(
        rankingMap: NotificationListenerService.RankingMap,
    ) = Unit

    override fun onNotificationsInitialized() = Unit

    override fun onPrimaryMetadataOrStateChanged(metadata: MediaMetadata?, state: Int) {
        if (!canProcessIslandEvents() || !settings.pluginMedia) return
        if (metadata == null) {
            mediaContent = null
            mediaUiHidden = false
            recomputeActiveContent()
            publishUi()
            return
        }
        mediaUiHidden = false
        val title =
            metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?: context.getString(R.string.dynamic_island_media_fallback)
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)?.trim() ?: ""
        val album = IslandContentDetails.mediaAlbum(metadata)
        val playing = state == PlaybackState.STATE_PLAYING
        val albumArt = IslandMediaArt.loadAlbumArtDrawable(context, metadata)
        mediaContent =
            IslandContent(
                type = IslandContentType.MEDIA,
                title = title,
                subtitle = artist,
                detail = album,
                compactSubtitle = IslandContentDetails.mediaCompactSubtitle(artist, album),
                albumArtDrawable = albumArt,
                isPlaying = playing,
            )
        recomputeActiveContent()
        publishUi()
    }

    override fun onBatteryLevelChanged(level: Int, pluggedIn: Boolean, charging: Boolean) {
        if (!canProcessIslandEvents() || !settings.pluginBattery) return
        if (!pluggedIn) {
            batteryUiHidden = false
            batteryContent = null
            lastBatteryPlugged = false
            recomputeActiveContent()
            publishUi()
            return
        }
        if (batteryUiHidden) {
            lastBatteryPlugged = pluggedIn
            return
        }
        if (pluggedIn && !lastBatteryPlugged) {
            batteryContent =
                IslandContent(
                    type = IslandContentType.BATTERY,
                    title = context.getString(R.string.dynamic_island_battery_charging, level),
                    subtitle = context.getString(R.string.dynamic_island_battery_detail_plugged),
                    detail = IslandContentDetails.batteryDetail(context, level),
                    compactSubtitle =
                        context.getString(R.string.dynamic_island_battery_detail_plugged),
                    batteryLevel = level,
                    isCharging = true,
                )
            displayState = IslandDisplayState.OPENED
            recomputeActiveContent()
            scheduleAutoCollapse()
            publishUi()
        }
        lastBatteryPlugged = pluggedIn
    }

    override fun onKeyguardShowingChanged() {
        if (keyguardStateController.isShowing && settings.hideOnKeyguard) {
            displayState = IslandDisplayState.CLOSED
            pendingNotification = null
            activeNotification = null
            batteryContent = null
            batteryUiHidden = false
            dismissedNotificationKeys.clear()
            cancelAutoCollapse()
        }
        publishUi()
    }

    companion object {
        private const val TAG = "DynamicIslandController"
        private const val MIN_AUTO_HIDE_MS = 500L
        private const val MAX_AUTO_HIDE_MS = 60_000L
        private const val MAX_NOTIFICATION_ACTIONS = 3
    }
}

data class DynamicIslandCallbacks(
    val onTap: () -> Unit = {},
    val onDismiss: () -> Unit = {},
    val onPlayPause: () -> Unit = {},
    val onSkipNext: () -> Unit = {},
    val onSkipPrevious: () -> Unit = {},
    val onNotificationAction: (Int) -> Unit = {},
    val onOpenNotification: () -> Unit = {},
    val onOpenCall: () -> Unit = {},
    val onPillBoundsChanged: (android.graphics.Rect) -> Unit = {},
    val onAdditionalCountTap: () -> Unit = {},
)
