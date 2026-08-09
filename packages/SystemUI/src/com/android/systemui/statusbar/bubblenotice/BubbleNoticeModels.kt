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

import android.app.PendingIntent
import android.graphics.drawable.Drawable

data class BubbleNoticeSettings(
    val enabled: Boolean = false,
    /** Allowlist of packages; seeded with Messages/SafeAlert when unset. */
    val enabledApps: Set<String> = emptySet(),
    /** Always on for kid-simple UX (not exposed in Settings). */
    val suppressHun: Boolean = true,
    val takeOver: Boolean = false,
    val hideOnKeyguard: Boolean = true,
)

data class BubbleNoticeAction(
    val label: String,
    val pendingIntent: PendingIntent?,
    val isReply: Boolean = false,
)

data class BubbleNoticeItem(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val icon: Drawable?,
    val contentIntent: PendingIntent?,
    val actions: List<BubbleNoticeAction> = emptyList(),
    val replyActionIndex: Int? = null,
    /** True when the reply action carries RemoteInput (inline reply possible). */
    val canInlineReply: Boolean = false,
    val count: Int = 1,
)

data class BubbleNoticeUiState(
    val visible: Boolean = false,
    val bubbles: List<BubbleNoticeItem> = emptyList(),
    val expandedKey: String? = null,
    /** When set, that bubble shows the inline reply composer. */
    val composingReplyKey: String? = null,
    /** Drag offset from the default top-right stack position (px). */
    val offsetXPx: Float = 0f,
    val offsetYPx: Float = 0f,
)
