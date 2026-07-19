/*
 * Copyright (C) 2021 AOSP-Krypton Project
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

package com.android.systemui.statusbar.policy

import android.app.StatusBarManager
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.UserHandle
import android.provider.Settings.System.SECURE_LOCKSCREEN_QS_DISABLED
import android.util.Log

import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.statusbar.CommandQueue
import com.android.systemui.util.settings.SystemSettings

import javax.inject.Inject

/**
 * Applies [StatusBarManager.DISABLE2_QUICK_SETTINGS] while the lockscreen is showing and
 * [SECURE_LOCKSCREEN_QS_DISABLED] is enabled.
 *
 * Blocks QS on any showing keyguard (PIN/pattern/password **or** swipe). The previous
 * {@code !isUnlocked} check never fired without a secure credential because swipe lockscreens
 * report {@code canDismissLockScreen() == true}.
 */
@SysUISingleton
class SecureLockscreenQSDisabler @Inject constructor(
    private val context: Context,
    private val commandQueue: CommandQueue,
    private val systemSettings: SystemSettings,
    private val keyguardStateController: KeyguardStateController,
    @Main handler: Handler,
) {

    companion object {
        private const val TAG = "SecureLockscreenQSDisabler"
    }

    private var disableQSOnLockscreen: Boolean = shouldDisableQS()

    init {
        val settingsObserver = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                disableQSOnLockscreen = shouldDisableQS()
                Log.i(TAG, "setting changed enabled=$disableQSOnLockscreen")
                recomputeDisableFlags()
            }
        }
        systemSettings.registerContentObserverForUserSync(
            SECURE_LOCKSCREEN_QS_DISABLED,
            settingsObserver,
            UserHandle.USER_ALL
        )

        keyguardStateController.addCallback(object : KeyguardStateController.Callback {
            override fun onUnlockedChanged() {
                recomputeDisableFlags()
            }

            override fun onKeyguardShowingChanged() {
                recomputeDisableFlags()
            }
        })
    }

    fun adjustDisableFlags(state2: Int): Int {
        return if (shouldBlockQsNow()) {
            state2 or StatusBarManager.DISABLE2_QUICK_SETTINGS
        } else {
            state2
        }
    }

    private fun shouldBlockQsNow(): Boolean {
        // Any visible lockscreen (secure or swipe). Occluded activities keep keyguard "showing"
        // underneath — still block QS there so tiles aren't reachable over lock.
        return disableQSOnLockscreen && keyguardStateController.isShowing
    }

    private fun shouldDisableQS(): Boolean =
        systemSettings.getIntForUser(
            SECURE_LOCKSCREEN_QS_DISABLED,
            0,
            UserHandle.USER_CURRENT
        ) == 1

    private fun recomputeDisableFlags() {
        commandQueue.recomputeDisableFlags(context.displayId, true /* animate */)
    }
}
