/*
 * SPDX-FileCopyrightText: 2026 bmobile
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.panels.ui.compose.infinitegrid

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.systemui.plugins.qs.QSTileView
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.qs.tileimpl.HeightOverrideable
import com.android.systemui.res.R

/**
 * Embeds a legacy multi-zone [QSTileView] in Compose QS.
 *
 * The view is created once via [remember] — recreating it in [AndroidView.factory] on every
 * recomposition was the root cause of SystemUI crashes with the first SafeAlert QS attempt.
 */
@Composable
fun ZoneQSTileAndroidView(
    tile: TileViewModel,
    viewFactory: (Context) -> QSTileView,
    squishiness: () -> Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val qsThemedContext =
        remember(context) {
            ContextThemeWrapper(context, R.style.Theme_SystemUI_QuickSettings)
        }
    val state by tile.state.collectAsStateWithLifecycle(tile.currentState)
    val squishinessState by rememberUpdatedState(squishiness())
    val tileView = remember(tile.spec.spec) {
        viewFactory(qsThemedContext).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            tile.initTileView(this)
        }
    }
    AndroidView(
        modifier =
            modifier
                .fillMaxWidth()
                .height(CommonTileDefaults.TileHeight),
        factory = { tileView },
        update = { view ->
            view.onStateChanged(state)
            (view as? HeightOverrideable)?.squishinessFraction = squishinessState
        },
    )
}
