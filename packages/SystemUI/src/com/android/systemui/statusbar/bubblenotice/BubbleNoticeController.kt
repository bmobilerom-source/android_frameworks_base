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

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.view.View
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import com.android.compose.theme.PlatformTheme
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.NotificationListener
import com.android.systemui.statusbar.policy.KeyguardStateController
import java.util.ArrayList
import java.util.LinkedHashMap

/** Lightweight edge-bubble notification overlay — alternative to Dynamic Island. */
class BubbleNoticeController(
    private val context: Context,
    private val composeView: ComposeView,
    private val overlayHost: BubbleNoticeOverlayHost,
    private val notificationListener: NotificationListener,
    private val keyguardStateController: KeyguardStateController,
    private val activityStarter: ActivityStarter,
    private val notificationSuppressor: BubbleNoticeNotificationSuppressor,
) : NotificationListener.NotificationHandler, KeyguardStateController.Callback {

    private val handler = Handler(Looper.getMainLooper())
    private val settingsRepository = BubbleNoticeSettingsRepository(context, handler)
    private val uiState = mutableStateOf(BubbleNoticeUiState())

    private var settings: BubbleNoticeSettings = BubbleNoticeSettings()
    private val bubbles = LinkedHashMap<String, BubbleNoticeItem>()
    /** Live SBNs keyed by stack key — action/reply intents must come from here. */
    private val activeSbns = LinkedHashMap<String, StatusBarNotification>()
    private var expandedKey: String? = null
    private var composingReplyKey: String? = null
    private var stackOffsetXPx: Float = 0f
    private var stackOffsetYPx: Float = 0f
    private var started = false
    private var starting = false
    private var composeInitialized = false
    private var callbacksRegistered = false
    private var settingsRegistered = false
    private var setupObserver: ContentObserver? = null
    private var attachRetryCount = 0

    fun isStarted(): Boolean = started

    fun start() {
        if (started || starting) {
            return
        }
        if (!isUserSetupComplete()) {
            registerSetupObserver()
            return
        }
        startInternal()
    }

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
            refreshSettingsAndUi()
            publishUi()
        }
    }

    private fun startInternal() {
        if (started || starting) {
            return
        }
        starting = true
        handler.post {
            starting = false
            if (started) {
                return@post
            }
            try {
                if (!overlayHost.attachIfNeeded()) {
                    attachRetryCount++
                    if (attachRetryCount <= 5) {
                        handler.postDelayed({ startInternal() }, 1000L)
                    }
                    return@post
                }
                attachRetryCount = 0
                if (!composeView.isAttachedToWindow) {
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
                    val callbacks = callbacks()
                    composeView.setContent {
                        PlatformTheme {
                            BubbleNoticeCompose(stateHolder = uiState, callbacks = callbacks)
                        }
                    }
                    composeInitialized = true
                }
                registerSettingsIfNeeded()
                refreshSettingsAndUi()
                if (settings.enabled) {
                    registerCallbacksIfNeeded()
                    seedFromActiveNotifications()
                }
                started = true
                publishUi()
                Log.i(TAG, "Started enabled=${settings.enabled} apps=${settings.enabledApps.size}")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start Bubble Notice", e)
                started = false
            }
        }
    }

    fun destroy() {
        started = false
        starting = false
        unregisterSetupObserver()
        if (settingsRegistered) {
            settingsRepository.unregister()
            settingsRegistered = false
        }
        unregisterCallbacksIfNeeded()
        composeInitialized = false
        handler.post {
            stopInlineReply()
            composeView.visibility = View.GONE
            overlayHost.setOverlayVisible(false)
            overlayHost.updateTouchableRegion(null)
        }
    }

    private fun registerSettingsIfNeeded() {
        if (settingsRegistered) {
            return
        }
        settingsRepository.onSettingsChanged = { refreshSettingsAndUi() }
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
        keyguardStateController.addCallback(this)
        callbacksRegistered = true
    }

    private fun refreshSettingsAndUi() {
        settings = settingsRepository.readSettings()
        // Defensive mutex: if Island is on, keep Notice visually off.
        if (settings.enabled && isIslandEnabled()) {
            BubbleNoticeMutex.disableBubbleNotice(context.contentResolver)
            settings = settings.copy(enabled = false)
        }
        notificationSuppressor.update(settings.enabled && canShowUi(), settings)
        if (!settings.enabled) {
            bubbles.clear()
            activeSbns.clear()
            expandedKey = null
            stopInlineReply()
            // Drop notification/keyguard callbacks while disabled to avoid binder churn.
            unregisterCallbacksIfNeeded()
        } else {
            registerCallbacksIfNeeded()
            // Drop packages no longer allowlisted.
            val removeKeys =
                bubbles.values
                    .filter { !settings.enabledApps.contains(it.packageName) }
                    .map { it.key }
            removeKeys.forEach {
                bubbles.remove(it)
                activeSbns.remove(it)
            }
            if (expandedKey != null && !bubbles.containsKey(expandedKey)) {
                expandedKey = null
            }
            if (composingReplyKey != null && !bubbles.containsKey(composingReplyKey)) {
                stopInlineReply()
            }
            // Re-scan active notifications whenever settings flip on or the allowlist
            // changes — otherwise bubbles only appear after the next fresh post.
            seedFromActiveNotifications()
        }
        publishUi()
    }

    private fun unregisterCallbacksIfNeeded() {
        if (!callbacksRegistered) {
            return
        }
        notificationListener.removeNotificationHandler(this)
        keyguardStateController.removeCallback(this)
        callbacksRegistered = false
    }

    private fun isIslandEnabled(): Boolean {
        return try {
            Settings.System.getInt(
                context.contentResolver,
                lineageos.providers.LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND,
                0,
            ) == 1 ||
                lineageos.providers.LineageSettings.System.getInt(
                    context.contentResolver,
                    lineageos.providers.LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND,
                    0,
                ) == 1
        } catch (_: Exception) {
            false
        }
    }

    private fun canShowUi(): Boolean {
        if (!settings.enabled) {
            return false
        }
        if (settings.hideOnKeyguard && keyguardStateController.isShowing) {
            return false
        }
        return true
    }

    private fun seedFromActiveNotifications() {
        if (!settings.enabled) {
            return
        }
        try {
            val active = notificationListener.activeNotifications ?: return
            for (sbn in active) {
                if (BubbleNoticeRules.shouldHandle(sbn, settings)) {
                    upsertBubble(sbn, isUpdate = true)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to seed active notifications", e)
        }
    }

    private fun callbacks() =
        BubbleNoticeCallbacks(
            onBubbleTap = { key ->
                handler.post {
                    if (expandedKey == key) {
                        stopInlineReply()
                        expandedKey = null
                    } else {
                        expandedKey = key
                    }
                    publishUi()
                }
            },
            onDismiss = { key ->
                handler.post {
                    if (composingReplyKey == key) {
                        stopInlineReply()
                    }
                    bubbles.remove(key)
                    activeSbns.remove(key)
                    if (expandedKey == key) {
                        expandedKey = null
                    }
                    publishUi()
                }
            },
            onOpen = { key ->
                handler.post {
                    stopInlineReply()
                    openConversation(key)
                }
            },
            onReply = { key ->
                handler.post { startInlineReply(key) }
            },
            onSendReply = { key, text ->
                handler.post { sendInlineReply(key, text) }
            },
            onCancelReply = {
                handler.post {
                    stopInlineReply()
                    publishUi()
                }
            },
            onAction = { key, index ->
                handler.post { fireNotificationAction(key, index) }
            },
            onCollapse = {
                handler.post {
                    stopInlineReply()
                    expandedKey = null
                    publishUi()
                }
            },
            onDragBy = { dx, dy ->
                handler.post {
                    val metrics = context.resources.displayMetrics
                    val maxX = metrics.widthPixels * 0.75f
                    val maxY = metrics.heightPixels * 0.7f
                    stackOffsetXPx = (stackOffsetXPx + dx).coerceIn(-maxX, maxX * 0.15f)
                    stackOffsetYPx = (stackOffsetYPx + dy).coerceIn(-maxY * 0.3f, maxY)
                    publishUi()
                }
            },
            onBoundsChanged = { bounds ->
                handler.post {
                    if (!started) {
                        return@post
                    }
                    overlayHost.updateTouchableRegion(bounds)
                }
            },
        )

    private fun startInlineReply(stackKey: String) {
        val item = bubbles[stackKey]
        if (item == null) {
            return
        }
        if (!item.canInlineReply) {
            // No RemoteInput — open the conversation instead.
            openConversation(stackKey)
            return
        }
        expandedKey = stackKey
        composingReplyKey = stackKey
        overlayHost.setImeFocusEnabled(true)
        publishUi()
    }

    private fun stopInlineReply() {
        if (composingReplyKey == null) {
            overlayHost.setImeFocusEnabled(false)
            return
        }
        composingReplyKey = null
        overlayHost.setImeFocusEnabled(false)
    }

    private fun sendInlineReply(stackKey: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return
        }
        val sbn = activeSbns[stackKey]
        val item = bubbles[stackKey]
        val replyIndex = item?.replyActionIndex
        if (sbn == null || replyIndex == null) {
            Log.w(TAG, "Cannot send inline reply — missing live SBN/action for $stackKey")
            openConversation(stackKey)
            return
        }
        val action = sbn.notification.actions?.getOrNull(replyIndex)
        val pendingIntent = action?.actionIntent
        val remoteInputs = action?.remoteInputs
        if (pendingIntent == null || remoteInputs == null || remoteInputs.isEmpty()) {
            Log.w(TAG, "Reply action missing RemoteInput for $stackKey")
            openConversation(stackKey)
            return
        }
        val remoteInput =
            remoteInputs.firstOrNull { it.allowFreeFormInput } ?: remoteInputs[0]
        val results = Bundle().apply { putString(remoteInput.resultKey, trimmed) }
        val fillInIntent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        RemoteInput.addResultsToIntent(remoteInputs, fillInIntent, results)
        RemoteInput.setResultsSource(fillInIntent, RemoteInput.SOURCE_FREE_FORM_INPUT)
        try {
            val options = ActivityOptions.makeBasic()
            options.setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
            )
            pendingIntent.send(context, 0, fillInIntent, null, null, null, options.toBundle())
            Log.i(TAG, "Sent inline reply for $stackKey")
            stopInlineReply()
            // Keep bubble briefly; the app usually cancels/updates the notification.
            expandedKey = null
            publishUi()
            // Messaging apps rewrite the notification asynchronously after RemoteInput.
            handler.postDelayed({ refreshBubbleFromActive(stackKey) }, 350L)
            handler.postDelayed({ refreshBubbleFromActive(stackKey) }, 1200L)
        } catch (e: Exception) {
            Log.w(TAG, "Inline reply send failed for $stackKey", e)
            // Fall back to opening the conversation so the user can still reply.
            stopInlineReply()
            openConversation(stackKey)
        }
    }

    /** Pull the newest live SBN for this stack so preview text stays current. */
    private fun refreshBubbleFromActive(stackKey: String) {
        if (!started || !settings.enabled) {
            return
        }
        val pkg = stackKey.removePrefix("pkg:")
        try {
            val newest =
                notificationListener.activeNotifications
                    ?.filter {
                        it.packageName == pkg && BubbleNoticeRules.shouldHandle(it, settings)
                    }
                    ?.maxByOrNull { it.postTime }
            if (newest != null) {
                upsertBubble(newest, isUpdate = true)
                publishUi()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to refresh bubble after reply for $stackKey", e)
        }
    }

    private fun openConversation(stackKey: String) {
        val sbn = activeSbns[stackKey]
        val contentIntent =
            sbn?.notification?.contentIntent ?: bubbles[stackKey]?.contentIntent
        if (launchPendingIntent(contentIntent, "open:$stackKey")) {
            stopInlineReply()
            if (expandedKey == stackKey) {
                expandedKey = null
                publishUi()
            }
            return
        }
        val replyIndex = bubbles[stackKey]?.replyActionIndex
        if (sbn != null && replyIndex != null) {
            val replyIntent = sbn.notification.actions?.getOrNull(replyIndex)?.actionIntent
            if (launchPendingIntent(replyIntent, "reply-action:$stackKey")) {
                stopInlineReply()
                if (expandedKey == stackKey) {
                    expandedKey = null
                    publishUi()
                }
            }
        }
    }

    private fun fireNotificationAction(stackKey: String, index: Int) {
        val sbn = activeSbns[stackKey]
        val liveIntent = sbn?.notification?.actions?.getOrNull(index)?.actionIntent
        val cachedIntent = bubbles[stackKey]?.actions?.getOrNull(index)?.pendingIntent
        if (launchPendingIntent(liveIntent ?: cachedIntent, "action:$stackKey:$index")) {
            Log.d(TAG, "Fired notification action $index for $stackKey")
        }
    }

    private fun launchPendingIntent(intent: PendingIntent?, reason: String): Boolean {
        if (intent == null) {
            Log.w(TAG, "No pending intent for $reason")
            return false
        }
        try {
            activityStarter.startPendingIntentDismissingKeyguard(intent)
            return true
        } catch (e: Exception) {
            Log.w(TAG, "ActivityStarter failed for $reason, falling back to send()", e)
        }
        return try {
            val options = ActivityOptions.makeBasic()
            options.setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
            )
            intent.send(context, 0, null, null, null, null, options.toBundle())
            true
        } catch (e: Exception) {
            Log.w(TAG, "PendingIntent.send failed for $reason", e)
            false
        }
    }

    private fun publishUi() {
        val show = canShowUi() && bubbles.isNotEmpty()
        val list = bubbles.values.toList().asReversed()
        if (!show) {
            stopInlineReply()
        }
        uiState.value =
            BubbleNoticeUiState(
                visible = show,
                bubbles = list,
                expandedKey = if (show) expandedKey else null,
                composingReplyKey = if (show) composingReplyKey else null,
                offsetXPx = stackOffsetXPx,
                offsetYPx = stackOffsetYPx,
            )
        composeView.visibility = if (show) View.VISIBLE else View.GONE
        overlayHost.setOverlayVisible(show)
        if (!show) {
            overlayHost.updateTouchableRegion(null)
        }
        notificationSuppressor.update(settings.enabled && canShowUi(), settings)
    }

    private fun upsertBubble(sbn: StatusBarNotification, isUpdate: Boolean) {
        val pkg = sbn.packageName
        val existing = bubbles.values.firstOrNull { it.packageName == pkg }
        val item = toItem(sbn, existing)
        // One bubble per package — replace by package key for stacking.
        val stackKey = "pkg:$pkg"
        val previous = bubbles.remove(stackKey)
        val merged =
            item.copy(
                key = stackKey,
                count = if (previous != null && isUpdate.not()) {
                    previous.count + 1
                } else if (previous != null) {
                    previous.count
                } else {
                    1
                },
            )
        bubbles[stackKey] = merged
        activeSbns[stackKey] = sbn
        // Cap stack size.
        while (bubbles.size > 5) {
            val oldest = bubbles.keys.first()
            bubbles.remove(oldest)
            activeSbns.remove(oldest)
            if (expandedKey == oldest) {
                expandedKey = null
            }
            if (composingReplyKey == oldest) {
                stopInlineReply()
            }
        }
    }

    private fun toItem(sbn: StatusBarNotification, existing: BubbleNoticeItem?): BubbleNoticeItem {
        val notification = sbn.notification
        val extras = notification.extras
        val appLabel = loadAppLabel(sbn.packageName)
        val preview = extractMessagePreview(notification)
        val title =
            preview.title
                ?: extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
                ?: existing?.title
                ?: appLabel
        var text = preview.text
        if (text.isBlank()) {
            text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        }
        if (text.isBlank()) {
            text = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        }
        if (text.isBlank()) {
            // Never keep a stale first-message preview when the notification was rewritten.
            text = context.getString(R.string.bubble_notice_fallback_title)
        }
        val actions = ArrayList<BubbleNoticeAction>()
        var replyIndex: Int? = null
        var canInlineReply = false
        notification.actions?.forEachIndexed { index, action ->
            val label = action.title?.toString() ?: return@forEachIndexed
            val isReply = isReplyAction(action)
            actions.add(BubbleNoticeAction(label, action.actionIntent, isReply))
            if (isReply && replyIndex == null) {
                replyIndex = index
                canInlineReply = !action.remoteInputs.isNullOrEmpty()
            }
        }
        return BubbleNoticeItem(
            key = sbn.key,
            packageName = sbn.packageName,
            appLabel = appLabel,
            title = title,
            text = text,
            icon = loadIcon(notification, sbn.packageName),
            contentIntent = notification.contentIntent,
            actions = actions,
            replyActionIndex = replyIndex,
            canInlineReply = canInlineReply,
            count = 1,
        )
    }

    /**
     * Bubble previews must show the *newest* MessagingStyle lines. Joining from the oldest
     * message makes later replies/incoming texts look "stuck" on the first message when
     * Compose Text ellipsizes to a few lines.
     */
    private fun extractMessagePreview(notification: Notification): MessagePreview {
        val messaging =
            androidx.core.app.NotificationCompat.MessagingStyle
                .extractMessagingStyleFromNotification(notification)
        if (messaging != null && messaging.messages.isNotEmpty()) {
            val conversationTitle =
                messaging.conversationTitle?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            val latest = messaging.messages.takeLast(MAX_PREVIEW_MESSAGES)
            val preview =
                latest
                    .mapNotNull { msg ->
                        val body = msg.text?.toString()?.trim().orEmpty()
                        if (body.isEmpty()) {
                            return@mapNotNull null
                        }
                        val sender = msg.person?.name?.toString()?.trim()
                        if (!sender.isNullOrEmpty() && latest.size > 1) {
                            "$sender: $body"
                        } else {
                            body
                        }
                    }
                    .joinToString("\n")
            if (preview.isNotEmpty()) {
                return MessagePreview(conversationTitle, preview)
            }
        }
        return MessagePreview(title = null, text = "")
    }

    private data class MessagePreview(val title: String?, val text: String)

    private fun isReplyAction(action: Notification.Action): Boolean {
        if (action.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY) {
            return true
        }
        val remoteInputs = action.remoteInputs
        if (remoteInputs != null && remoteInputs.isNotEmpty()) {
            return true
        }
        val label = action.title?.toString()?.lowercase() ?: return false
        return label.contains("reply") || label.contains("respond")
    }

    private fun loadAppLabel(packageName: String): String {
        return try {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    private fun loadIcon(notification: Notification, packageName: String): Drawable? {
        return try {
            notification.getLargeIcon()?.loadDrawable(context)
                ?: notification.smallIcon?.loadDrawable(context)
                ?: context.packageManager.getApplicationIcon(packageName)
        } catch (_: Exception) {
            null
        }
    }

    override fun onNotificationPosted(
        sbn: StatusBarNotification,
        rankingMap: NotificationListenerService.RankingMap,
    ) {
        if (!started || !settings.enabled) {
            return
        }
        if (!BubbleNoticeRules.shouldHandle(sbn, settings)) {
            return
        }
        handler.post {
            upsertBubble(sbn, isUpdate = false)
            if (settings.takeOver) {
                try {
                    notificationListener.cancelNotification(sbn.key)
                } catch (e: Exception) {
                    Log.w(TAG, "Take-over cancel failed for ${sbn.key}", e)
                }
            }
            publishUi()
        }
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification,
        rankingMap: NotificationListenerService.RankingMap,
    ) {
        handler.post {
            val stackKey = "pkg:${sbn.packageName}"
            // Only remove if no other active notifications remain for the package.
            val stillActive =
                try {
                    notificationListener.activeNotifications?.any {
                        it.packageName == sbn.packageName &&
                            it.key != sbn.key &&
                            BubbleNoticeRules.shouldHandle(it, settings)
                    } == true
                } catch (_: Exception) {
                    false
                }
            if (!stillActive) {
                if (composingReplyKey == stackKey) {
                    stopInlineReply()
                }
                bubbles.remove(stackKey)
                activeSbns.remove(stackKey)
                if (expandedKey == stackKey) {
                    expandedKey = null
                }
                publishUi()
            } else {
                // Keep the newest live SBN for this package so actions stay valid.
                try {
                    val newest =
                        notificationListener.activeNotifications
                            ?.filter {
                                it.packageName == sbn.packageName &&
                                    BubbleNoticeRules.shouldHandle(it, settings)
                            }
                            ?.maxByOrNull { it.postTime }
                    if (newest != null) {
                        upsertBubble(newest, isUpdate = true)
                        publishUi()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to refresh live SBN after remove", e)
                }
            }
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

    override fun onKeyguardShowingChanged() {
        handler.post { publishUi() }
    }

    private fun isUserSetupComplete(): Boolean {
        return try {
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.USER_SETUP_COMPLETE,
                0,
            ) == 1
        } catch (_: Exception) {
            false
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

    companion object {
        private const val TAG = "BubbleNoticeController"
        private const val MAX_PREVIEW_MESSAGES = 3
    }
}
