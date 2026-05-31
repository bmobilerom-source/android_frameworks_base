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

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.app.WallpaperManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.graphics.Rect
import androidx.compose.ui.Alignment
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.res.R

@Composable
fun DynamicIslandCompose(
    stateHolder: MutableState<IslandUiState>,
    callbacks: DynamicIslandCallbacks,
) {
    DynamicIslandComposeContent(stateHolder = stateHolder, callbacks = callbacks)
}

@Composable
private fun DynamicIslandComposeContent(
    stateHolder: MutableState<IslandUiState>,
    callbacks: DynamicIslandCallbacks,
) {
    val state by stateHolder
    LaunchedEffect(state.visible) {
        if (!state.visible) {
            callbacks.onPillBoundsChanged(Rect())
        }
    }
    if (!state.visible) {
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val offsetX = with(density) { state.offsetXPx.toDp() }
        val offsetY = with(density) { state.offsetYPx.toDp() }
        val pillAlignment =
            when (state.anchor) {
                IslandAnchor.SCREEN_CENTER -> Alignment.Center
                IslandAnchor.TOP_CENTER -> Alignment.TopCenter
            }

        val systemDark = isSystemInDarkTheme()
        val colorScheme =
            when (state.settings.theme) {
                IslandThemeMode.LIGHT -> lightColorScheme()
                IslandThemeMode.DARK -> darkColorScheme()
                IslandThemeMode.AMOLED ->
                    darkColorScheme(
                        surface = Color.Black,
                        onSurface = Color.White,
                        primary = Color.White,
                    )
                IslandThemeMode.SYSTEM ->
                    if (systemDark) {
                        darkColorScheme()
                    } else {
                        lightColorScheme()
                    }
            }

        val compactSize = IslandLayoutSizes.COMPACT_DP.dp
        val idleSize = IslandLayoutSizes.IDLE_DP.dp
        val openedHeightDp =
            IslandLayoutSizes.openedHeightDp(
                content = state.content,
                additionalNotificationCount = state.additionalNotificationCount,
                idle = state.idle,
            )
        val expandedMinHeightDp =
            IslandLayoutSizes.expandedMinHeightDp(
                content = state.content,
                settingsHeightDp = state.settings.height,
                additionalNotificationCount = state.additionalNotificationCount,
            )
        val targetWidth =
            when (state.displayState) {
                IslandDisplayState.CLOSED -> if (state.idle) idleSize else compactSize
                IslandDisplayState.OPENED ->
                    IslandLayoutSizes.openedWidthDp(state.settings.width, state.content).dp
                IslandDisplayState.EXPANDED ->
                    (LocalConfiguration.current.screenWidthDp - 32).dp.coerceAtMost(360.dp)
            }
        val targetHeight =
            when (state.displayState) {
                IslandDisplayState.CLOSED -> if (state.idle) idleSize else compactSize
                IslandDisplayState.OPENED -> openedHeightDp.dp
                IslandDisplayState.EXPANDED -> expandedMinHeightDp.dp
            }
        val targetRadius =
            when (state.displayState) {
                IslandDisplayState.CLOSED,
                IslandDisplayState.OPENED,
                -> (targetHeight / 2).coerceAtLeast(compactSize / 2)
                IslandDisplayState.EXPANDED -> state.settings.cornerRadius.dp.coerceAtLeast(24.dp)
            }

        val width by animateDpAsState(targetValue = targetWidth, label = "islandWidth")
        val height by animateDpAsState(targetValue = targetHeight, label = "islandHeight")
        val radius by animateDpAsState(targetValue = targetRadius, label = "islandRadius")
        val isExpanded = state.displayState == IslandDisplayState.EXPANDED

        val context = LocalContext.current
        val pillBackground =
            rememberIslandPillBackground(
                context = context,
                settings = state.settings,
                systemDark = systemDark,
            )
        val contentColor = islandContentColor(colorScheme.onSurface, state.content)

        MaterialTheme(colorScheme = colorScheme) {
            val tapModifier =
                if (state.displayState == IslandDisplayState.EXPANDED) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        onClick = callbacks.onTap,
                        onLongClick = callbacks.onDismiss,
                    )
                }
            // Idle: cutout-safe screen center. Active: top center below the notch.
            Box(
                modifier =
                    Modifier
                        .align(pillAlignment)
                        .offset(
                            x = offsetX,
                            y = offsetY,
                        )
                        .onGloballyPositioned { coordinates ->
                            if (!state.visible) {
                                return@onGloballyPositioned
                            }
                            val bounds = coordinates.boundsInWindow()
                            if (bounds.width <= 0f || bounds.height <= 0f) {
                                return@onGloballyPositioned
                            }
                            callbacks.onPillBoundsChanged(
                                Rect(
                                    bounds.left.toInt(),
                                    bounds.top.toInt(),
                                    bounds.right.toInt(),
                                    bounds.bottom.toInt(),
                                ),
                            )
                        }
                        .then(tapModifier)
                        .then(
                            if (isExpanded) {
                                Modifier
                                    .width(width)
                                    .heightIn(min = height, max = IslandLayoutSizes.EXPANDED_MAX_DP.dp)
                                    .wrapContentHeight()
                            } else {
                                Modifier.width(width).height(height)
                            },
                        )
                        .shadow(
                            elevation = if (isExpanded) 8.dp else 12.dp,
                            shape = RoundedCornerShape(radius),
                            clip = true,
                        )
                        .background(pillBackground, RoundedCornerShape(radius))
                        .then(islandPriorityBorder(state, colorScheme, radius))
                        .semantics {
                            contentDescription =
                                state.content.title.ifBlank {
                                    "Dynamic Island"
                                }
                        },
                contentAlignment = if (isExpanded) Alignment.TopCenter else Alignment.Center,
            ) {
                when (state.displayState) {
                    IslandDisplayState.CLOSED ->
                        if (state.idle) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(12.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(colorScheme.onSurface),
                            )
                        }
                    IslandDisplayState.OPENED ->
                        CompactIslandContent(
                            content = state.content,
                            contentColor = contentColor,
                            onDismiss = callbacks.onDismiss,
                        )
                    IslandDisplayState.EXPANDED ->
                        ExpandedIslandContent(state.content, callbacks, contentColor)
                }
                if (
                    state.additionalNotificationCount > 0 &&
                        state.settings.pluginNotification &&
                        !state.idle
                ) {
                    NotificationCountBadge(
                        count = state.additionalNotificationCount,
                        backgroundColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                        onClick =
                            if (state.settings.badgeOpensShade) {
                                callbacks.onAdditionalCountTap
                            } else {
                                null
                            },
                        modifier =
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp),
                    )
                }
            }
        }
    }
}

private fun islandContentColor(base: Color, content: IslandContent): Color {
    return when {
        content.isLowPriority -> base.copy(alpha = 0.55f)
        content.isHighPriority -> base
        else -> base
    }
}

private fun islandPriorityBorder(
    state: IslandUiState,
    colorScheme: androidx.compose.material3.ColorScheme,
    radius: Dp,
): Modifier {
    if (state.idle || state.content.type == IslandContentType.NONE) {
        return if (state.idle) {
            Modifier.border(
                width = 1.5.dp,
                color = colorScheme.onSurface.copy(alpha = 0.35f),
                shape = RoundedCornerShape(radius),
            )
        } else {
            Modifier
        }
    }
    val shape = RoundedCornerShape(radius)
    return when {
        state.content.isHighPriority ->
            Modifier.border(
                width = 1.dp,
                color = colorScheme.primary.copy(alpha = 0.5f),
                shape = shape,
            )
        state.content.isLowPriority ->
            Modifier.border(
                width = 1.dp,
                color = colorScheme.onSurface.copy(alpha = 0.22f),
                shape = shape,
            )
        else -> Modifier
    }
}

@Composable
private fun NotificationCountBadge(
    count: Int,
    backgroundColor: Color,
    contentColor: Color,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (count <= 0) {
        return
    }
    val label = stringResource(R.string.dynamic_island_notification_count_more, count)
    val description =
        stringResource(R.string.dynamic_island_notification_count_content_description, count)
    val clickModifier =
        if (onClick != null) {
            Modifier.clickable(onClick = onClick)
        } else {
            Modifier
        }
    Box(
        modifier =
            modifier
                .then(clickModifier)
                .semantics {
                    contentDescription = description
                }
                .background(backgroundColor, CircleShape)
                .padding(horizontal = 5.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}

@Composable
private fun IslandLeadingArt(
    content: IslandContent,
    size: Dp,
    cornerRadius: Dp,
    contentDescription: String? = null,
) {
    val drawable =
        when (content.type) {
            IslandContentType.MEDIA -> content.albumArtDrawable ?: content.iconDrawable
            else -> content.iconDrawable
        }
    drawable?.let { art ->
        Image(
            painter = rememberDrawablePainter(art),
            contentDescription = contentDescription,
            modifier =
                Modifier
                    .size(size)
                    .clip(RoundedCornerShape(cornerRadius)),
        )
    }
}

@Composable
private fun CompactIslandContent(
    content: IslandContent,
    contentColor: Color,
    onDismiss: () -> Unit,
) {
    when (content.type) {
        IslandContentType.CALL -> CallCompactContent(content, contentColor)
        IslandContentType.MEDIA -> MediaCompactContent(content, contentColor, onDismiss)
        IslandContentType.BATTERY -> BatteryCompactContent(content, contentColor, onDismiss)
        else ->
            Row(
                modifier =
                    Modifier
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .combinedClickable(
                            onClick = {},
                            onLongClick = onDismiss,
                        ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IslandLeadingArt(
                    content = content,
                    size = 20.dp,
                    cornerRadius = 10.dp,
                )
                Column(modifier = Modifier.widthIn(max = 200.dp)) {
                    Text(
                        text = content.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = contentColor,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    if (content.compactSubtitle.isNotEmpty()) {
                        Text(
                            text = content.compactSubtitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = contentColor.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
    }
}

@Composable
private fun MediaCompactContent(
    content: IslandContent,
    contentColor: Color,
    onDismiss: () -> Unit,
) {
    val artSize = if (content.albumArtDrawable != null) 24.dp else 20.dp
    Row(
        modifier =
            Modifier
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .combinedClickable(
                    onClick = {},
                    onLongClick = onDismiss,
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IslandLeadingArt(
            content = content,
            size = artSize,
            cornerRadius = if (content.albumArtDrawable != null) 6.dp else 10.dp,
        )
        Column(modifier = Modifier.widthIn(max = 180.dp)) {
            Text(
                text = content.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = contentColor,
                style = MaterialTheme.typography.labelMedium,
            )
            if (content.compactSubtitle.isNotEmpty()) {
                Text(
                    text = content.compactSubtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = contentColor.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun BatteryCompactContent(
    content: IslandContent,
    contentColor: Color,
    onDismiss: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .combinedClickable(
                    onClick = {},
                    onLongClick = onDismiss,
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(modifier = Modifier.widthIn(max = 200.dp)) {
            Text(
                text = content.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = contentColor,
                style = MaterialTheme.typography.labelMedium,
            )
            if (content.compactSubtitle.isNotEmpty()) {
                Text(
                    text = content.compactSubtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = contentColor.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun CallCompactContent(content: IslandContent, contentColor: Color) {
    var elapsed by remember(content.callStartTimeMs) {
        mutableStateOf(IslandCallFormatter.formatElapsed(content.callStartTimeMs))
    }
    LaunchedEffect(content.callStartTimeMs) {
        while (true) {
            elapsed = IslandCallFormatter.formatElapsed(content.callStartTimeMs)
            delay(1000L)
        }
    }
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(
            text = content.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = contentColor,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            text = elapsed,
            maxLines = 1,
            color = contentColor.copy(alpha = 0.85f),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun ExpandedIslandContent(
    content: IslandContent,
    callbacks: DynamicIslandCallbacks,
    contentColor: Color,
) {
    val scrollState = rememberScrollState()
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IslandLeadingArt(
                    content = content,
                    size = if (content.type == IslandContentType.MEDIA && content.albumArtDrawable != null) {
                        48.dp
                    } else {
                        28.dp
                    },
                    cornerRadius =
                        if (content.type == IslandContentType.MEDIA && content.albumArtDrawable != null) {
                            8.dp
                        } else {
                            14.dp
                        },
                )
                Column(modifier = Modifier.weight(1f)) {
                    if (content.appLabel.isNotEmpty()) {
                        Text(
                            text = content.appLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = contentColor.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    Text(
                        text = content.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = contentColor,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
            IconButton(
                onClick = callbacks.onDismiss,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.dynamic_island_dismiss),
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        when (content.type) {
            IslandContentType.MEDIA -> {
                val status =
                    stringResource(
                        if (content.isPlaying) {
                            R.string.dynamic_island_media_playing
                        } else {
                            R.string.dynamic_island_media_paused
                        },
                    )
                Text(
                    text = status,
                    maxLines = 1,
                    color = contentColor.copy(alpha = 0.65f),
                    style = MaterialTheme.typography.labelSmall,
                )
                if (content.subtitle.isNotEmpty()) {
                    Text(
                        text = content.subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = contentColor.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (content.detail.isNotEmpty()) {
                    Text(
                        text = content.detail,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = contentColor.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            IslandContentType.CALL -> {
                if (content.subtitle.isNotEmpty()) {
                    Text(
                        text = content.subtitle,
                        maxLines = 1,
                        color = contentColor.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                CallExpandedTimer(content, contentColor)
            }
            else -> {
                if (content.navigationLine.isNotEmpty()) {
                    Text(
                        text = content.navigationLine,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = contentColor,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (content.subtitle.isNotEmpty()) {
                    Text(
                        text = content.subtitle,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        color = contentColor.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (content.detail.isNotEmpty()) {
                    Text(
                        text = content.detail,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = contentColor.copy(alpha = 0.65f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        if (content.type == IslandContentType.NOTIFICATION && content.actions.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                content.actions.forEach { action ->
                    TextButton(onClick = { callbacks.onNotificationAction(action.index) }) {
                        Text(
                            text = action.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (content.type) {
                IslandContentType.CALL ->
                    TextButton(
                        onClick = callbacks.onOpenCall,
                        modifier = Modifier.heightIn(min = 40.dp),
                    ) {
                        Text(stringResource(R.string.dynamic_island_call_return))
                    }
                IslandContentType.MEDIA ->
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(
                            onClick = callbacks.onSkipPrevious,
                            modifier = Modifier.heightIn(min = 40.dp),
                        ) {
                            Text(stringResource(R.string.dynamic_island_skip_previous))
                        }
                        TextButton(
                            onClick = callbacks.onPlayPause,
                            modifier = Modifier.heightIn(min = 40.dp),
                        ) {
                            Text(
                                stringResource(
                                    if (content.isPlaying) {
                                        R.string.dynamic_island_pause
                                    } else {
                                        R.string.dynamic_island_play
                                    },
                                ),
                            )
                        }
                        TextButton(
                            onClick = callbacks.onSkipNext,
                            modifier = Modifier.heightIn(min = 40.dp),
                        ) {
                            Text(stringResource(R.string.dynamic_island_skip_next))
                        }
                    }
                IslandContentType.NOTIFICATION ->
                    TextButton(
                        onClick = callbacks.onOpenNotification,
                        modifier = Modifier.heightIn(min = 40.dp),
                    ) {
                        Text(stringResource(R.string.dynamic_island_open))
                    }
                else -> Box(modifier = Modifier.widthIn(min = 1.dp))
            }
            TextButton(
                onClick = callbacks.onDismiss,
                modifier = Modifier.heightIn(min = 40.dp),
            ) {
                Text(stringResource(R.string.dynamic_island_dismiss))
            }
        }
    }
}

@Composable
private fun CallExpandedTimer(content: IslandContent, contentColor: Color) {
    var elapsed by remember(content.callStartTimeMs) {
        mutableStateOf(IslandCallFormatter.formatElapsed(content.callStartTimeMs))
    }
    LaunchedEffect(content.callStartTimeMs) {
        while (true) {
            elapsed = IslandCallFormatter.formatElapsed(content.callStartTimeMs)
            delay(1000L)
        }
    }
    Text(
        text = elapsed,
        color = contentColor,
        style = MaterialTheme.typography.headlineSmall,
    )
}

@Composable
private fun rememberIslandPillBackground(
    context: android.content.Context,
    settings: IslandSettings,
    systemDark: Boolean,
): Color {
    val useMonet = settings.monetTint && settings.theme == IslandThemeMode.SYSTEM
    var monetColor by remember(settings.monetTint, settings.theme) {
        mutableStateOf<Color?>(null)
    }
    DisposableEffect(useMonet, systemDark) {
        if (!useMonet) {
            monetColor = null
            onDispose {}
        } else {
            val wallpaperManager = context.getSystemService(WallpaperManager::class.java)
            if (wallpaperManager == null) {
                onDispose {}
            } else {
                val listener =
                    WallpaperManager.OnColorsChangedListener { colors, which ->
                        if (which and WallpaperManager.FLAG_SYSTEM == 0) {
                            return@OnColorsChangedListener
                        }
                        monetColor =
                            colors?.let {
                                IslandWallpaperTint.pillBackgroundFromWallpaperColors(
                                    it,
                                    systemDark,
                                )
                            }
                    }
                val handler = Handler(Looper.getMainLooper())
                wallpaperManager.addOnColorsChangedListener(listener, handler)
                IslandWallpaperTint.systemWallpaperColors(context)?.let { colors ->
                    monetColor =
                        IslandWallpaperTint.pillBackgroundFromWallpaperColors(colors, systemDark)
                }
                onDispose {
                    wallpaperManager.removeOnColorsChangedListener(listener)
                }
            }
        }
    }
    return monetColor
        ?: IslandWallpaperTint.pillBackground(context, settings, systemDark)
}
