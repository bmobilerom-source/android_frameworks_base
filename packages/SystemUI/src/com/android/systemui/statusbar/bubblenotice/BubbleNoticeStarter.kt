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
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.statusbar.NotificationListener
import com.android.systemui.statusbar.policy.KeyguardStateController
import javax.inject.Inject

/** Starts Bubble Notice on a dedicated SystemUI overlay window. */
@SysUISingleton
class BubbleNoticeStarter
@Inject
constructor(
    private val context: Context,
    private val notificationListener: NotificationListener,
    private val keyguardStateController: KeyguardStateController,
    private val activityStarter: ActivityStarter,
    private val overlayHost: BubbleNoticeOverlayHost,
    private val notificationSuppressor: BubbleNoticeNotificationSuppressor,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val settingsRepository = BubbleNoticeSettingsRepository(context, handler)
    private var controller: BubbleNoticeController? = null
    private var setupObserver: ContentObserver? = null
    private var featureObserverRegistered = false
    private var attachRetryCount = 0

    @Synchronized
    fun bind() {
        ensureFeatureObserver()
        handler.post { bindInternal() }
    }

    private fun bindInternal() {
        try {
            if (!isUserSetupComplete()) {
                Log.d(TAG, "Deferring Bubble Notice bind until setup completes")
                tearDownRuntime()
                registerSetupObserver()
                return
            }
            unregisterSetupObserver()

            val enabled = settingsRepository.readSettings().enabled
            if (!enabled) {
                // Stay dormant: no overlay window, no notification handlers, no attach retries.
                if (controller != null || attachRetryCount != 0) {
                    Log.d(TAG, "Bubble Notice disabled — tearing down")
                }
                tearDownRuntime()
                return
            }

            if (!overlayHost.attachIfNeeded()) {
                attachRetryCount++
                if (attachRetryCount <= MAX_ATTACH_RETRIES) {
                    handler.postDelayed({ bindInternal() }, ATTACH_RETRY_MS)
                } else {
                    Log.w(TAG, "Bubble Notice overlay attach failed after $MAX_ATTACH_RETRIES tries")
                }
                return
            }
            attachRetryCount = 0

            val existing = controller
            if (existing != null) {
                if (existing.isStarted()) {
                    existing.requestUiRefresh()
                } else {
                    existing.start()
                }
                return
            }
            controller =
                BubbleNoticeController(
                    context,
                    overlayHost.composeView,
                    overlayHost,
                    notificationListener,
                    keyguardStateController,
                    activityStarter,
                    notificationSuppressor,
                ).also { it.start() }
            Log.d(TAG, "Bubble Notice bound to overlay host")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to bind Bubble Notice", e)
        }
    }

    @Synchronized
    fun destroy() {
        unregisterSetupObserver()
        unregisterFeatureObserver()
        tearDownRuntime()
    }

    private fun tearDownRuntime() {
        attachRetryCount = 0
        controller?.destroy()
        controller = null
        overlayHost.detach()
    }

    private fun ensureFeatureObserver() {
        if (featureObserverRegistered) {
            return
        }
        settingsRepository.onSettingsChanged = {
            handler.post { bindInternal() }
        }
        settingsRepository.register()
        featureObserverRegistered = true
    }

    private fun unregisterFeatureObserver() {
        if (!featureObserverRegistered) {
            return
        }
        settingsRepository.onSettingsChanged = null
        settingsRepository.unregister()
        featureObserverRegistered = false
    }

    private fun isUserSetupComplete(): Boolean {
        return Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.USER_SETUP_COMPLETE,
            0,
        ) == 1
    }

    private fun registerSetupObserver() {
        if (setupObserver != null) {
            return
        }
        setupObserver =
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    if (isUserSetupComplete()) {
                        bindInternal()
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
        private const val TAG = "BubbleNoticeStarter"
        private const val MAX_ATTACH_RETRIES = 5
        private const val ATTACH_RETRY_MS = 2000L
    }
}
