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
package com.android.systemui.util

import android.content.Context
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.provider.Settings
import android.text.TextUtils

/** Shared media-session selection policy for QS, lockscreen, and notification media UI. */
object MediaSessionSelector {

    private val ACTIVE_MEDIA_STATES = setOf(
        PlaybackState.STATE_PLAYING,
        PlaybackState.STATE_PAUSED,
        PlaybackState.STATE_BUFFERING,
        PlaybackState.STATE_CONNECTING,
    )

    @JvmStatic
    fun getDefaultMusicPlayerPackage(context: Context): String {
        return context.resources.getString(
            com.android.internal.R.string.config_defaultMusicPlayerPackage
        ).orEmpty()
    }

    @JvmStatic
    fun getPreferredPackage(context: Context): String {
        val lastPackage = Settings.System.getString(
            context.contentResolver,
            "media_session_last_package_name"
        )
        if (!lastPackage.isNullOrEmpty()) {
            return lastPackage
        }
        return getDefaultMusicPlayerPackage(context)
    }

    @JvmStatic
    fun isActiveMediaState(state: Int): Boolean = state in ACTIVE_MEDIA_STATES

    @JvmStatic
    fun isPlayingState(state: Int): Boolean = state == PlaybackState.STATE_PLAYING

    /**
     * Pick the best local media controller from active sessions.
     * Priority: playing local > playing any > active local (paused/buffering) > active any,
     * with preference for [preferredPackage] within each tier.
     */
    @JvmStatic
    fun selectBestController(
        controllers: List<MediaController>,
        preferredPackage: String,
    ): MediaController? {
        var playingLocal: MediaController? = null
        var playingAny: MediaController? = null
        var activeLocal: MediaController? = null
        var activeAny: MediaController? = null
        val remotePackages = mutableSetOf<String>()

        for (controller in controllers) {
            val playbackInfo = controller.playbackInfo ?: continue
            val playbackState = controller.playbackState ?: continue
            val state = playbackState.state
            if (!isActiveMediaState(state)) {
                continue
            }

            val packageName = controller.packageName
            if (playbackInfo.playbackType == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE) {
                remotePackages.add(packageName)
                // Prefer local over a same-package cast session, but keep a remote fallback.
                // Media3 / Muzza often reports PLAYBACK_TYPE_REMOTE for stream playback.
                if (playingLocal?.packageName == packageName) {
                    playingLocal = null
                }
                if (activeLocal?.packageName == packageName) {
                    activeLocal = null
                }
                if (isPlayingState(state)) {
                    playingAny = pickPreferred(playingAny, controller, preferredPackage)
                } else {
                    activeAny = pickPreferred(activeAny, controller, preferredPackage)
                }
                continue
            }

            if (playbackInfo.playbackType != MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL) {
                continue
            }
            if (remotePackages.contains(packageName)) {
                continue
            }

            if (isPlayingState(state)) {
                playingAny = pickPreferred(playingAny, controller, preferredPackage)
                playingLocal = pickPreferred(playingLocal, controller, preferredPackage)
            } else {
                activeAny = pickPreferred(activeAny, controller, preferredPackage)
                activeLocal = pickPreferred(activeLocal, controller, preferredPackage)
            }
        }

        return playingLocal ?: playingAny ?: activeLocal ?: activeAny
    }

    private fun pickPreferred(
        current: MediaController?,
        candidate: MediaController,
        preferredPackage: String,
    ): MediaController {
        if (current == null) {
            return candidate
        }
        if (!preferredPackage.isEmpty()) {
            val currentPreferred = TextUtils.equals(current.packageName, preferredPackage)
            val candidatePreferred = TextUtils.equals(candidate.packageName, preferredPackage)
            if (candidatePreferred && !currentPreferred) {
                return candidate
            }
            if (currentPreferred && !candidatePreferred) {
                return current
            }
        }
        return current
    }
}
