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
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.systemui.util.MediaSessionSelector

/** Shared media playback snapshot for the iOS-style QS music card. */
data class IosMediaState(
    val title: String? = null,
    val artist: String? = null,
    val albumArt: Bitmap? = null,
    val isPlaying: Boolean = false,
    val controller: MediaController? = null,
)

/**
 * Keeps a single [MediaSessionManager] listener alive across QQS/QS scene transitions so the music
 * card does not re-query active sessions (and hitch) when switching panels.
 */
object IosMediaSessionHolder {
    private var refCount = 0
    private var appContext: Context? = null
    private var sessionManager: MediaSessionManager? = null
    private var sessionListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private var controllerCallback: MediaController.Callback? = null
    private var currentController: MediaController? = null

    var mediaState by mutableStateOf(IosMediaState())
        private set

    fun acquire(context: Context) {
        if (refCount++ > 0) return
        val ctx = context.applicationContext
        appContext = ctx
        sessionManager =
            ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        refreshActiveSessions()
        sessionListener =
            MediaSessionManager.OnActiveSessionsChangedListener { refreshActiveSessions() }
        val listener = sessionListener
        try {
            if (listener != null) {
                sessionManager?.addOnActiveSessionsChangedListener(listener, null)
            }
        } catch (_: Exception) {}
    }

    fun release() {
        if (--refCount > 0) return
        refCount = 0
        try {
            sessionListener?.let { sessionManager?.removeOnActiveSessionsChangedListener(it) }
        } catch (_: Exception) {}
        sessionListener = null
        controllerCallback?.let { cb -> currentController?.unregisterCallback(cb) }
        controllerCallback = null
        currentController = null
        sessionManager = null
        appContext = null
    }

    private fun attachCallback(ctrl: MediaController?) {
        if (currentController == ctrl) return
        controllerCallback?.let { cb -> currentController?.unregisterCallback(cb) }
        currentController = ctrl
        if (ctrl == null) return
        val cb =
            object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    refreshActiveSessions()
                }

                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    refreshActiveSessions()
                }

                override fun onSessionDestroyed() {
                    refreshActiveSessions()
                }
            }
        ctrl.registerCallback(cb)
        controllerCallback = cb
    }

    private fun refreshActiveSessions() {
        val sessions =
            try {
                sessionManager?.getActiveSessions(null) ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }

        val ctx = appContext
        val preferred = ctx?.let { MediaSessionSelector.getPreferredPackage(it) }.orEmpty()
        val active =
            MediaSessionSelector.selectBestController(sessions, preferred)
                ?: sessions.firstOrNull { ctrl ->
                    val state = ctrl.playbackState?.state ?: PlaybackState.STATE_NONE
                    MediaSessionSelector.isActiveMediaState(state)
                }

        attachCallback(active)

        if (active == null) {
            mediaState = IosMediaState()
            return
        }

        val meta = active.metadata
        mediaState =
            IosMediaState(
                title =
                    meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                        ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
                artist =
                    meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                        ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
                albumArt = artworkFromMetadata(meta),
                isPlaying = MediaSessionSelector.isPlayingState(
                    active.playbackState?.state ?: PlaybackState.STATE_NONE
                ),
                controller = active,
            )
    }

    private fun artworkFromMetadata(meta: MediaMetadata?): Bitmap? {
        if (meta == null) {
            return null
        }
        return meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
    }
}

@Composable
fun rememberIosMediaState(): IosMediaState = IosMediaSessionHolder.mediaState
