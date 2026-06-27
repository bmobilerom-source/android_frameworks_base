/*
 * Copyright (C) 2026 BMobile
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

package com.android.systemui.qs.panels.ui.compose

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.internal.policy.SystemBarUtils

private const val HEADER_HEIGHT_MIN_DP = 80
/** Header band — same for static and animated (milestone: band + CENTER_CROP). */
private const val HEADER_HEIGHT_MAX_DP = 700
private const val HEADER_HEIGHT_DEFAULT_DP = 142
private const val HEADER_HEIGHT_VISUAL_BOOST = 1.0f

fun readQsHeaderBackgroundSettingDp(context: Context): Int =
    Settings.System.getIntForUser(
            context.contentResolver,
            Settings.System.STATUS_BAR_CUSTOM_HEADER_HEIGHT,
            HEADER_HEIGHT_DEFAULT_DP,
            UserHandle.USER_CURRENT,
        )
        .coerceIn(HEADER_HEIGHT_MIN_DP, HEADER_HEIGHT_MAX_DP)

/** Band height from the user setting (static and animated share the same band). */
fun readQsHeaderBackgroundBandDp(context: Context): Int = readQsHeaderBackgroundSettingDp(context)

/** crDroid-style QS header band height (setting dp + status bar inset). */
fun computeQsHeaderBackgroundHeightPx(context: Context): Int {
    val bandPx =
        android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_DIP,
                readQsHeaderBackgroundBandDp(context).toFloat() * HEADER_HEIGHT_VISUAL_BOOST,
                context.resources.displayMetrics,
            )
            .toInt()
    return bandPx + SystemBarUtils.getStatusBarHeight(context)
}

/** Reads header height setting (dp, 80–700) + status bar inset for Compose layout. */
@Composable
fun rememberQsHeaderBackgroundHeightDp(): Dp {
    val context = LocalContext.current
    val density = LocalDensity.current

    var settingHeightDp by remember { mutableIntStateOf(readQsHeaderBackgroundSettingDp(context)) }
    DisposableEffect(context) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    settingHeightDp = readQsHeaderBackgroundSettingDp(context)
                }
            }
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.STATUS_BAR_CUSTOM_HEADER_HEIGHT),
            false,
            observer,
            UserHandle.USER_ALL,
        )
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    val statusBarDp = with(density) { SystemBarUtils.getStatusBarHeight(context).toDp() }
    return (settingHeightDp * HEADER_HEIGHT_VISUAL_BOOST).dp + statusBarDp
}
