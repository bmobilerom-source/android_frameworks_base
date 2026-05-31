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
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.shade.ShadeController
import com.android.systemui.statusbar.NotificationListener
import com.android.systemui.statusbar.NotificationMediaManager
import com.android.systemui.statusbar.phone.ongoingcall.domain.interactor.OngoingCallInteractor
import com.android.systemui.statusbar.policy.BatteryController
import com.android.systemui.statusbar.policy.KeyguardStateController
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope

/** Starts Dynamic Island on a dedicated always-on-top SystemUI overlay window. */
@SysUISingleton
class DynamicIslandStarter
@Inject
constructor(
    private val context: Context,
    private val notificationListener: NotificationListener,
    private val mediaManager: NotificationMediaManager,
    private val batteryController: BatteryController,
    private val keyguardStateController: KeyguardStateController,
    private val activityStarter: ActivityStarter,
    private val shadeController: ShadeController,
    private val overlayHost: DynamicIslandOverlayHost,
    private val ongoingCallInteractor: OngoingCallInteractor,
    @Application private val applicationScope: CoroutineScope,
    private val notificationSuppressor: DynamicIslandNotificationSuppressor,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var controller: DynamicIslandController? = null
    private var setupObserver: ContentObserver? = null

    @Synchronized
    fun bind(composeView: androidx.compose.ui.platform.ComposeView?) {
        handler.post { bindInternal() }
    }

    private fun bindInternal() {
        try {
            if (!isUserSetupComplete()) {
                Log.d(TAG, "Deferring Dynamic Island bind until setup wizard completes")
                overlayHost.detach()
                registerSetupObserver()
                return
            }
            unregisterSetupObserver()
            if (!overlayHost.attachIfNeeded()) {
                Log.w(TAG, "Overlay attach failed; will retry on next bind")
                handler.postDelayed({ bindInternal() }, 2000L)
                return
            }
            val existing = controller
            if (existing != null) {
                if (existing.isStarted()) {
                    Log.d(TAG, "Dynamic Island already bound; refreshing")
                    existing.requestUiRefresh()
                } else {
                    Log.d(TAG, "Dynamic Island bound but not started; retrying start")
                    existing.start()
                }
                return
            }
            val target = overlayHost.composeView
            controller =
                DynamicIslandController(
                    context,
                    target,
                    overlayHost,
                    notificationListener,
                    mediaManager,
                    batteryController,
                    keyguardStateController,
                    activityStarter,
                    shadeController,
                    ongoingCallInteractor,
                    applicationScope,
                    notificationSuppressor,
                ).also { it.start() }
            Log.d(TAG, "Dynamic Island bound to overlay host")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to bind Dynamic Island", e)
        }
    }

    @Synchronized
    fun destroy() {
        unregisterSetupObserver()
        controller?.destroy()
        controller = null
        overlayHost.detach()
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
                        Log.d(TAG, "Setup wizard complete; binding Dynamic Island")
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
        private const val TAG = "DynamicIslandStarter"
    }
}
