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

import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.Vibrator
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.android.systemui.brightness.ui.compose.BrightnessSliderContainer
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.qs.QsTileHaptics
import com.android.systemui.res.R

/**
 * Nothing OS 3 bottom controls: thick brightness slider (adaptive toggle on the left) and a
 * horizontal ringer strip (silent / vibrate / ring).
 */
@Composable
fun NothingOsBottomBar(
    brightnessViewModel: BrightnessSliderViewModel,
    modifier: Modifier = Modifier,
    design: NothingOsDesign = rememberNothingOsDesign(),
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(design.bottomBarSpacing),
    ) {
        NothingOsBrightnessRow(
            viewModel = brightnessViewModel,
            design = design,
            modifier = Modifier.fillMaxWidth().height(design.brightnessBarHeight),
        )
        NothingOsRingerStrip(
            design = design,
            modifier = Modifier.fillMaxWidth().height(design.ringerStripHeight),
        )
    }
}

@Composable
private fun NothingOsBrightnessRow(
    viewModel: BrightnessSliderViewModel,
    design: NothingOsDesign,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val vibrator = remember { context.getSystemService(Vibrator::class.java) }
    val cr = context.contentResolver
    var isAdaptive by remember { mutableStateOf(readAdaptiveBrightness(cr)) }

    DisposableEffect(cr) {
        val handler = Handler(Looper.getMainLooper())
        val observer =
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    isAdaptive = readAdaptiveBrightness(cr)
                }
            }
        cr.registerContentObserver(
            Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE),
            false,
            observer,
            UserHandle.USER_ALL,
        )
        onDispose { cr.unregisterContentObserver(observer) }
    }

    Row(
        modifier = modifier.clip(design.barShape).background(design.surfaceTrack),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier.padding(start = 6.dp)
                    .size(design.adaptiveButtonSize)
                    .clip(design.adaptiveButtonShape)
                    .background(if (isAdaptive) design.surfaceFillActive else design.surfaceTrack)
                    .clickable {
                        QsTileHaptics.performClick(view, vibrator)
                        toggleAdaptiveBrightness(context, isAdaptive)
                        isAdaptive = !isAdaptive
                    }
                    .semantics { role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter =
                    painterResource(
                        if (isAdaptive) R.drawable.ic_qs_brightness_auto_on
                        else R.drawable.ic_qs_brightness_auto_off
                    ),
                contentDescription = null,
                tint = if (isAdaptive) design.onSurfaceIcon else design.onSurfaceMuted,
                modifier = Modifier.size(22.dp),
            )
        }
        BrightnessSliderContainer(
            viewModel = viewModel,
            modifier = Modifier.weight(1f).fillMaxHeight().padding(end = 8.dp),
            containerColor = design.surfaceTrack,
        )
    }
}

@Composable
private fun NothingOsRingerStrip(
    design: NothingOsDesign,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val vibrator = remember { context.getSystemService(Vibrator::class.java) }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var ringerMode by remember { mutableIntStateOf(audioManager.ringerMode) }

    DisposableEffect(context) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action == AudioManager.RINGER_MODE_CHANGED_ACTION) {
                        ringerMode = audioManager.ringerMode
                    }
                }
            }
        context.registerReceiver(
            receiver,
            IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION),
            Context.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    val segments =
        listOf(
            RingerSegment(
                mode = AudioManager.RINGER_MODE_SILENT,
                iconRes = R.drawable.ic_volume_ringer_mute,
                label = "Silent",
            ),
            RingerSegment(
                mode = AudioManager.RINGER_MODE_VIBRATE,
                iconRes = R.drawable.ic_volume_ringer_vibrate,
                label = "Vibrate",
            ),
            RingerSegment(
                mode = AudioManager.RINGER_MODE_NORMAL,
                iconRes = R.drawable.ic_volume_ringer,
                label = "Ring",
            ),
        )

    Row(
        modifier = modifier.clip(design.barShape).background(design.surfaceTrack).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        segments.forEach { segment ->
            val isSelected = ringerMode == segment.mode
            val backgroundColor by animateColorAsState(
                targetValue = if (isSelected) design.segmentActive else design.surfaceTrack,
                label = "NothingOsRingerSegment",
            )
            Box(
                modifier =
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .clip(design.barShape)
                        .background(backgroundColor)
                        .clickable {
                            QsTileHaptics.performClick(view, vibrator)
                            audioManager.ringerMode = segment.mode
                            ringerMode = segment.mode
                        }
                        .semantics { role = Role.Button },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(segment.iconRes),
                    contentDescription = segment.label,
                    tint =
                        if (isSelected) MaterialTheme.colorScheme.onSurface
                        else design.onSurfaceMuted,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

private data class RingerSegment(
    val mode: Int,
    val iconRes: Int,
    val label: String,
)

private fun readAdaptiveBrightness(cr: ContentResolver): Boolean {
    return try {
        Settings.System.getIntForUser(
            cr,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            UserHandle.USER_CURRENT,
        ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    } catch (_: Exception) {
        false
    }
}

private fun toggleAdaptiveBrightness(context: Context, currentlyAdaptive: Boolean) {
    val cr = context.contentResolver
    val newMode =
        if (currentlyAdaptive) Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        else Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    Settings.System.putIntForUser(
        cr,
        Settings.System.SCREEN_BRIGHTNESS_MODE,
        newMode,
        UserHandle.USER_CURRENT,
    )
}
