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

import android.content.ContentResolver
import android.os.UserHandle
import android.provider.Settings as AndroidSettings
import lineageos.providers.LineageSettings

/** Mutual exclusion between Dynamic Island and Bubble Notice masters. */
object BubbleNoticeMutex {
    fun disableIsland(resolver: ContentResolver) {
        putToggle(resolver, LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND, false)
        putToggle(resolver, LineageSettings.System.STATUS_BAR_DYNAMIC_ISLAND_AUTO_CUTOUT, false)
    }

    fun disableBubbleNotice(resolver: ContentResolver) {
        putToggle(resolver, LineageSettings.System.STATUS_BAR_BUBBLE_NOTICE, false)
    }

    fun putToggle(resolver: ContentResolver, key: String, on: Boolean) {
        val value = if (on) 1 else 0
        LineageSettings.System.putIntForUser(
            resolver,
            key,
            value,
            UserHandle.USER_CURRENT,
        )
        AndroidSettings.System.putIntForUser(
            resolver,
            key,
            value,
            UserHandle.USER_CURRENT,
        )
    }

    fun putString(resolver: ContentResolver, key: String, value: String) {
        LineageSettings.System.putStringForUser(
            resolver,
            key,
            value,
            UserHandle.USER_CURRENT,
        )
        AndroidSettings.System.putStringForUser(
            resolver,
            key,
            value,
            UserHandle.USER_CURRENT,
        )
    }
}
