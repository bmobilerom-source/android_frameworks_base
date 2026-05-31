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

import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.statusbar.notification.collection.NotificationEntry
import com.android.systemui.statusbar.notification.interruption.NotificationInterruptSuppressor
import com.android.systemui.statusbar.notification.interruption.VisualInterruptionDecisionProvider
import javax.inject.Inject

/**
 * Optionally suppresses standard heads-up notifications when Dynamic Island handles the same
 * alert.
 */
@SysUISingleton
class DynamicIslandNotificationSuppressor
@Inject
constructor(
    visualInterruptionDecisionProvider: VisualInterruptionDecisionProvider,
) {
    @Volatile
    private var featureActive: Boolean = false

    @Volatile
    private var settings: IslandSettings = IslandSettings()

    private val suppressor =
        object : NotificationInterruptSuppressor {
            override fun getName(): String = "DynamicIsland"

            override fun suppressAwakeHeadsUp(entry: NotificationEntry): Boolean {
                return shouldSuppress(entry)
            }
        }

    init {
        visualInterruptionDecisionProvider.addLegacySuppressor(suppressor)
    }

    fun update(featureActive: Boolean, settings: IslandSettings) {
        this.featureActive = featureActive
        this.settings = settings
    }

    private fun shouldSuppress(entry: NotificationEntry): Boolean {
        if (!featureActive || !settings.suppressSystemNotifications) {
            return false
        }
        return IslandNotificationRules.shouldHandle(entry.sbn, settings)
    }
}
