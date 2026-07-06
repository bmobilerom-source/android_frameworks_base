/*
 * SPDX-FileCopyrightText: 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.tiles

import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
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
import javax.inject.Inject

/** Working Space focus mode — global session without a listed app. */
class WorkingSpaceFocusTile @Inject constructor(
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
    private val settingsObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            refreshState()
        }
    }

    override fun newTileState() = BooleanState().apply {
        label = tileLabel
        state = Tile.STATE_INACTIVE
    }

    override fun handleSetListening(listening: Boolean) {
        if (listening) {
            mContext.contentResolver.registerContentObserver(
                SETTINGS_URI, false, settingsObserver, UserHandle.USER_ALL
            )
        } else {
            mContext.contentResolver.unregisterContentObserver(settingsObserver)
        }
    }

    override fun handleClick(expandable: Expandable?) {
        val next = !isFocusModeActive()
        Settings.Secure.putIntForUser(
            mContext.contentResolver,
            SETTINGS_KEY,
            if (next) 1 else 0,
            mHost.userId
        )
        refreshState()
    }

    override fun getLongClickIntent() = null

    override fun getTileLabel() = mContext.getString(R.string.qs_tile_workingspace_focus_label)

    override fun handleUpdateState(state: BooleanState, arg: Any?) {
        val active = isFocusModeActive()
        state.icon = ResourceIcon.get(
            if (active) R.drawable.ic_qs_workingspace_focus_on
            else R.drawable.ic_qs_workingspace_focus_off
        )
        state.label = tileLabel
        state.contentDescription = mContext.getString(
            if (active) R.string.qs_tile_workingspace_focus_on
            else R.string.qs_tile_workingspace_focus_off
        )
        state.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    }

    private fun isFocusModeActive(): Boolean {
        return try {
            Settings.Secure.getIntForUser(
                mContext.contentResolver,
                SETTINGS_KEY,
                0,
                mHost.userId
            ) == 1
        } catch (e: Exception) {
            Log.e(TAG, "read focus mode failed", e)
            false
        }
    }

    companion object {
        private const val TAG = "WorkingSpaceFocusTile"
        const val TILE_SPEC = "workingspace_focus"
        private const val SETTINGS_KEY = "workingspace_focus_mode_active"
        private val SETTINGS_URI: Uri = Settings.Secure.getUriFor(SETTINGS_KEY)
    }
}
