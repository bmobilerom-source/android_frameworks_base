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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.systemui.qs.MultiZonePickerTiles.isZonePicker

/**
 * Quick Settings visual style selector.
 *
 * - [QS_IOS_STYLE_STOCK] — AOSP-style horizontal brightness bar, no header widgets row.
 * - [QS_IOS_STYLE_PANEL_TOP] — iOS media + vertical sliders replace the brightness bar (Option 1).
 * - [QS_IOS_STYLE_CIRCULAR_BOTTOM] — circular/capsule tiles + bottom media/slider row (Option 2).
 * - [QS_IOS_STYLE_NOTHING] — Nothing OS 3 layout: compact circular tiles, thick bottom
 *   brightness bar with adaptive toggle, horizontal ringer strip.
 * - [QS_IOS_STYLE_NOTHING_BENTO] — Nothing bento grid (pill Wi‑Fi/mobile, BT square, circles).
 * - [QS_IOS_STYLE_NOTHING_IOS] — Nothing monochrome iOS-like media + vertical sliders.
 * - [QS_IOS_STYLE_MATERIAL_LABELED] — Material You green labeled squircles, top brightness
 *   capsule, floating settings/power footer (reference Telegram layout).
 *
 * When [QS_IOS_STYLE_LEGACY] (-1) is selected explicitly, legacy risingOS
 * [com.android.systemui.qs.QsControlsView] widgets may show (see [TileUtils.canShowQsWidgets]).
 * Fresh installs default to [QS_IOS_STYLE_DEFAULT] (Option 1 — iOS panel top).
 */
internal const val SETTING_QS_IOS_STYLE = "qs_ios_style"

/** Unset / explicit legacy risingOS QS (header widgets + stock brightness). */
const val QS_IOS_STYLE_LEGACY = -1

/** Stock QS: horizontal brightness slider, square-ish tiles. */
const val QS_IOS_STYLE_STOCK = 0

/** Option 1: iOS panel replaces the brightness slot above tiles. */
const val QS_IOS_STYLE_PANEL_TOP = 1

/** Option 2: circular tiles + iOS panel row below the tile grid. */
const val QS_IOS_STYLE_CIRCULAR_BOTTOM = 2

/** Option 3: Nothing OS 3 — compact circular tiles + bottom brightness/ringer bar. */
const val QS_IOS_STYLE_NOTHING = 3

/** Option 4: Nothing bento — pill connectivity tiles, BT square, circles, pill brightness. */
const val QS_IOS_STYLE_NOTHING_BENTO = 4

/** Option 5: Nothing iOS concept — monochrome circles + bottom media/slider row. */
const val QS_IOS_STYLE_NOTHING_IOS = 5

/** Option 6: Material labeled grid — top brightness capsule, 2-col tiles, floating footer. */
const val QS_IOS_STYLE_MATERIAL_LABELED = 6

/** Material labeled QS: 2 wide columns, 4 rows on the first page. */
internal const val MATERIAL_LABELED_GRID_COLUMNS = 2

/** Extra rows on the first QS page for material labeled style. */
internal const val MATERIAL_LABELED_GRID_ROWS = 4

/** Default for fresh installs — Option 1 (iOS panel replaces brightness bar). */
const val QS_IOS_STYLE_DEFAULT = QS_IOS_STYLE_PANEL_TOP

/** Legacy boolean keys — mapped to [QS_IOS_STYLE_PANEL_TOP] / [QS_IOS_STYLE_CIRCULAR_BOTTOM]. */
internal const val SETTING_QS_IOS_CONTROL_PANEL = "qs_ios_control_panel"
internal const val SETTING_QS_IOS_CIRCULAR_TILES = "qs_ios_circular_tiles"

internal val IosCircularTileCornerRadius: Dp = 999.dp

internal fun Int.showsIosControlPanelInBrightnessSlot(): Boolean = this == QS_IOS_STYLE_PANEL_TOP

internal fun Int.showsIosControlPanelAtBottom(): Boolean = this == QS_IOS_STYLE_CIRCULAR_BOTTOM

internal fun Int.showsNothingOsBottomBar(): Boolean = this == QS_IOS_STYLE_NOTHING

internal fun Int.showsNothingBentoBottomBar(): Boolean = this == QS_IOS_STYLE_NOTHING_BENTO

internal fun Int.showsNothingIosPanelAtBottom(): Boolean = this == QS_IOS_STYLE_NOTHING_IOS

internal fun Int.usesMaterialLabeledStyle(): Boolean = this == QS_IOS_STYLE_MATERIAL_LABELED

/** Material labeled QS always uses a fixed 2-column grid (two wide cards per row). */
internal fun Int.resolveQsGridColumns(defaultColumns: Int): Int =
    if (usesMaterialLabeledStyle()) MATERIAL_LABELED_GRID_COLUMNS else defaultColumns

internal fun Int.resolveQsGridRows(defaultRows: Int): Int =
    if (usesMaterialLabeledStyle()) MATERIAL_LABELED_GRID_ROWS else defaultRows

internal fun Int.showsMaterialLabeledBrightnessRow(): Boolean = usesMaterialLabeledStyle()

internal fun Int.hidesStandardFooterActionsBar(): Boolean = usesMaterialLabeledStyle()

internal fun Int.hidesTopBrightnessSlot(): Boolean =
    this == QS_IOS_STYLE_CIRCULAR_BOTTOM ||
        this == QS_IOS_STYLE_NOTHING ||
        this == QS_IOS_STYLE_NOTHING_BENTO ||
        this == QS_IOS_STYLE_NOTHING_IOS

internal fun Int.usesNothingOsStyle(): Boolean = this == QS_IOS_STYLE_NOTHING

internal fun Int.usesNothingBentoStyle(): Boolean = this == QS_IOS_STYLE_NOTHING_BENTO

internal fun Int.usesNothingIosConceptStyle(): Boolean = this == QS_IOS_STYLE_NOTHING_IOS

internal fun Int.usesCapsuleWideTiles(): Boolean =
    this == QS_IOS_STYLE_CIRCULAR_BOTTOM || this == QS_IOS_STYLE_NOTHING_IOS

/** Circular icon-only tiles. */
internal fun Int.usesCircularIconTiles(): Boolean =
    this == QS_IOS_STYLE_CIRCULAR_BOTTOM ||
        this == QS_IOS_STYLE_NOTHING ||
        this == QS_IOS_STYLE_NOTHING_BENTO ||
        this == QS_IOS_STYLE_NOTHING_IOS

/** Monochrome Nothing active/inactive tile palette (bento + iOS concept). */
internal fun Int.usesNothingMonochromeTiles(): Boolean =
    this == QS_IOS_STYLE_NOTHING_BENTO || this == QS_IOS_STYLE_NOTHING_IOS

internal fun Int.usesCircularTiles(): Boolean = usesCircularIconTiles()

internal fun Int.hidesLegacyQsControls(): Boolean = this >= QS_IOS_STYLE_STOCK

/** Classic labeled rectangles (stock + Panels wide tiles). */
internal fun Int.usesLabeledRectTiles(): Boolean =
    this == QS_IOS_STYLE_STOCK ||
        this == QS_IOS_STYLE_PANEL_TOP ||
        usesMaterialLabeledStyle()

/** Stock QS: 1×1 tiles show label only (no icon). */
internal fun Int.usesStockLabelOnlySmallTiles(): Boolean = this == QS_IOS_STYLE_STOCK

/** Hide the in-panel music card; widgets or media host card cover playback. */
internal fun Int.hidesControlPanelMusicPlayer(): Boolean =
    this == QS_IOS_STYLE_PANEL_TOP ||
        this == QS_IOS_STYLE_CIRCULAR_BOTTOM ||
        this == QS_IOS_STYLE_NOTHING_IOS

/** Stock QS: legacy widgets card in the media row above tiles. */
internal fun Int.showsQsWidgetsCardInMediaSlot(): Boolean = this == QS_IOS_STYLE_STOCK

/** Atreyu / Retro / Panels: legacy widgets card (media + shortcuts) in the control row. */
internal fun Int.showsQsWidgetsCardInControlPanel(): Boolean =
    this == QS_IOS_STYLE_PANEL_TOP ||
        this == QS_IOS_STYLE_CIRCULAR_BOTTOM ||
        this == QS_IOS_STYLE_NOTHING_IOS

/** Nothing OS 3 / Bento: widgets card sits above the bottom brightness/ringer bar. */
internal fun Int.showsQsWidgetsCardAboveBottomBar(): Boolean =
    this == QS_IOS_STYLE_NOTHING || this == QS_IOS_STYLE_NOTHING_BENTO

/** Any layout path that embeds the legacy widgets pager (replaces AOSP MediaHost). */
internal fun Int.showsQsWidgetsCardInLayout(): Boolean =
    showsQsWidgetsCardInMediaSlot() ||
        showsQsWidgetsCardInControlPanel() ||
        showsQsWidgetsCardAboveBottomBar()

/** Hide AOSP MediaHost when the legacy widgets card replaces it. Material labeled shows media only while playing. */
internal fun Int.hidesQsMediaObjectInLayout(): Boolean = showsQsWidgetsCardInLayout()

/** Circular icon grid; user tile-resize prefs are overridden for a consistent look. */
internal fun Int.forcesCircularIconGrid(): Boolean =
    this == QS_IOS_STYLE_CIRCULAR_BOTTOM ||
        this == QS_IOS_STYLE_NOTHING ||
        this == QS_IOS_STYLE_NOTHING_IOS

/**
 * Whether a tile renders as icon-only for the active [qs_ios_style].
 * Layout prefs from QS edit mode apply only for stock/legacy paths.
 */
internal fun Int.resolveTileIconOnly(spec: String, layoutPrefersIcon: Boolean): Boolean =
    when {
        usesMaterialLabeledStyle() -> false
        this == QS_IOS_STYLE_STOCK -> layoutPrefersIcon
        this == QS_IOS_STYLE_PANEL_TOP -> layoutPrefersIcon
        forcesCircularIconGrid() -> true
        usesNothingBentoStyle() ->
            !isNothingBentoPillTile(spec) && !isNothingBentoSquareTile(spec)
        else -> layoutPrefersIcon
    }

/**
 * Grid span (1 = circle, 2+ = wide pill/square) for the active [qs_ios_style].
 */
internal fun Int.resolveTileSpan(
    spec: String,
    largeTilesSpan: Int,
    layoutPrefersIcon: Boolean,
): Int =
    when {
        // Every tile is one column wide so exactly two labeled cards fit per row.
        usesMaterialLabeledStyle() -> 1
        isZonePicker(spec) -> largeTilesSpan
        usesNothingBentoStyle() && isNothingBentoPillTile(spec) -> largeTilesSpan
        usesNothingBentoStyle() && isNothingBentoSquareTile(spec) -> largeTilesSpan
        forcesCircularIconGrid() -> 1
        this == QS_IOS_STYLE_STOCK || this == QS_IOS_STYLE_PANEL_TOP ->
            if (layoutPrefersIcon) 1 else largeTilesSpan
        else -> if (layoutPrefersIcon) 1 else largeTilesSpan
    }

@Composable
fun rememberQsIosStyle(): Int {
    val style = rememberIntSystemSetting(SETTING_QS_IOS_STYLE, defaultValue = QS_IOS_STYLE_DEFAULT)
    val controlPanelLegacy = rememberIntSystemSetting(SETTING_QS_IOS_CONTROL_PANEL, defaultValue = 0)
    val circularTilesLegacy = rememberIntSystemSetting(SETTING_QS_IOS_CIRCULAR_TILES, defaultValue = 0)
    return resolveQsIosStyle(style, controlPanelLegacy, circularTilesLegacy)
}

@Composable
private fun rememberIntSystemSetting(key: String, defaultValue: Int): Int {
    val context = LocalContext.current
    val contentResolver = context.contentResolver

    fun readValue(): Int =
        try {
            Settings.System.getIntForUser(contentResolver, key, defaultValue, UserHandle.USER_CURRENT)
        } catch (_: Exception) {
            defaultValue
        }

    var value by remember(key) { mutableIntStateOf(readValue()) }

    DisposableEffect(key) {
        val handler = Handler(Looper.getMainLooper())
        val observer =
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    value = readValue()
                }
            }
        try {
            contentResolver.registerContentObserver(
                Settings.System.getUriFor(key),
                false,
                observer,
                UserHandle.USER_ALL,
            )
        } catch (_: Exception) {}
        onDispose { contentResolver.unregisterContentObserver(observer) }
    }

    return value
}

/** Resolves legacy boolean toggles when [SETTING_QS_IOS_STYLE] has never been set. */
internal fun resolveQsIosStyle(
    style: Int,
    controlPanelLegacy: Int,
    circularTilesLegacy: Int,
): Int {
    if (style >= QS_IOS_STYLE_STOCK) return style
    return when {
        controlPanelLegacy == 1 && circularTilesLegacy == 1 -> QS_IOS_STYLE_CIRCULAR_BOTTOM
        controlPanelLegacy == 1 -> QS_IOS_STYLE_PANEL_TOP
        circularTilesLegacy == 1 -> QS_IOS_STYLE_CIRCULAR_BOTTOM
        else -> style
    }
}
