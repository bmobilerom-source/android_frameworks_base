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

import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.statusbar.notification.collection.NotificationEntry
import com.android.systemui.statusbar.notification.interruption.NotificationInterruptSuppressor
import com.android.systemui.statusbar.notification.interruption.VisualInterruptionDecisionProvider
import javax.inject.Inject

/** Suppresses heads-up when Bubble Notice handles the same notification. */
@SysUISingleton
class BubbleNoticeNotificationSuppressor
@Inject
constructor(
    visualInterruptionDecisionProvider: VisualInterruptionDecisionProvider,
) {
    @Volatile
    private var featureActive: Boolean = false

    @Volatile
    private var settings: BubbleNoticeSettings = BubbleNoticeSettings()

    private val suppressor =
        object : NotificationInterruptSuppressor {
            override fun getName(): String = "BubbleNotice"

            override fun suppressAwakeHeadsUp(entry: NotificationEntry): Boolean {
                return shouldSuppress(entry)
            }
        }

    init {
        visualInterruptionDecisionProvider.addLegacySuppressor(suppressor)
    }

    fun update(featureActive: Boolean, settings: BubbleNoticeSettings) {
        this.featureActive = featureActive
        this.settings = settings
    }

    private fun shouldSuppress(entry: NotificationEntry): Boolean {
        if (!featureActive || !settings.suppressHun) {
            return false
        }
        return BubbleNoticeRules.shouldHandle(entry.sbn, settings)
    }
}
