/*
 * SPDX-FileCopyrightText: 2026 bmobile
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.tiles

import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.util.Log
import com.android.internal.logging.MetricsLogger
import com.android.systemui.animation.Expandable
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.plugins.FalsingManager
import com.android.systemui.plugins.qs.QSTile.BooleanState
import com.android.systemui.plugins.statusbar.StatusBarStateController
import com.android.systemui.qs.QSHost
import com.android.systemui.qs.QsEventLogger
import com.android.systemui.qs.logging.QSLogger
import com.android.systemui.qs.tileimpl.QSTileImpl
import com.android.systemui.res.R
import lineageos.providers.LineageSettings
import javax.inject.Inject

/**
 * SafeAlert QS tile — 3-zone Off / SMS / Full via [SafeAlertQSTileViewImpl].
 */
class SafeAlertModeTile @Inject constructor(
    host: QSHost,
    uiEventLogger: QsEventLogger,
    @Background backgroundLooper: Looper,
    @Main private val mainHandler: Handler,
    falsingManager: FalsingManager,
    metricsLogger: MetricsLogger,
    statusBarStateController: StatusBarStateController,
    activityStarter: ActivityStarter,
    qsLogger: QSLogger
) : QSTileImpl<BooleanState>(
    host,
    uiEventLogger,
    backgroundLooper,
    mainHandler,
    falsingManager,
    metricsLogger,
    statusBarStateController,
    activityStarter,
    qsLogger
) {
    private val modeToRes = mapOf(
        MODE_OFF to Pair(R.drawable.ic_qs_safealert_off, R.string.qs_tile_safealert_off),
        MODE_SMS to Pair(R.drawable.ic_qs_safealert_sms, R.string.qs_tile_safealert_sms),
        MODE_FULL to Pair(R.drawable.ic_qs_safealert_full, R.string.qs_tile_safealert_full),
    )

    private val modeObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            refreshState()
        }
    }

    override fun newTileState() = BooleanState().apply {
        label = tileLabel
        handlesLongClick = false
        state = Tile.STATE_INACTIVE
    }

    override fun handleSetListening(listening: Boolean) {
        if (listening) {
            mContext.contentResolver.registerContentObserver(
                SETTINGS_URI,
                false,
                modeObserver
            )
        } else {
            mContext.contentResolver.unregisterContentObserver(modeObserver)
        }
    }

    override fun handleClick(expandable: Expandable?) {
        // Handled by SafeAlertQSTileViewImpl zone taps.
    }

    override fun getLongClickIntent() = null

    override fun getTileLabel() = mContext.getString(R.string.qs_tile_safealert_label)

    override fun handleUpdateState(state: BooleanState, arg: Any?) {
        val mode = readMode()
        modeToRes[mode]?.let { (iconRes, cdRes) ->
            state.icon = ResourceIcon.get(iconRes)
            state.contentDescription = mContext.getString(cdRes)
            state.state = if (mode == MODE_OFF) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        }
    }

    private fun readMode(): Int {
        return try {
            LineageSettings.Secure.getInt(
                mContext.contentResolver,
                LineageSettings.Secure.SAFEALERT_SOS_MODE,
                MODE_OFF
            ).coerceIn(MODE_OFF, MODE_FULL)
        } catch (e: Exception) {
            Log.e(TAG, "readMode failed", e)
            MODE_OFF
        }
    }

    companion object {
        private const val TAG = "SafeAlertModeTile"
        const val TILE_SPEC = "safealert"

        const val MODE_OFF = 0
        const val MODE_SMS = 1
        const val MODE_FULL = 2

        private val SETTINGS_URI: Uri = LineageSettings.Secure.getUriFor(
            LineageSettings.Secure.SAFEALERT_SOS_MODE
        )
    }
}
