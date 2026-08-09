/*
 * Copyright (C) 2023-2024 The risingOS Android Project
 * Copyright (C) 2025 The AxionAOSP Project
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

import android.app.WallpaperColors
import android.content.ContentResolver
import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.*
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.view.KeyEvent
import android.view.View

import com.android.internal.jank.InteractionJankMonitor
import com.android.systemui.Dependency
import com.android.systemui.animation.*
import com.android.systemui.monet.ColorScheme
import com.android.systemui.media.dialog.MediaOutputDialogManager

import kotlinx.coroutines.flow.*
import kotlinx.coroutines.*

class MediaSessionManagerHelper private constructor(private val context: Context) {

    interface MediaMetadataListener {
        fun onMediaMetadataChanged() {}
        fun onPlaybackStateChanged() {}
        fun onMediaColorsChanged() {}
        /** Fired when MediaControlPanel pushes album art (Axion 22.2). */
        fun onAlbumArtChanged() {}
    }

    private val _mediaMetadata = MutableStateFlow<MediaMetadata?>(null)
    val mediaMetadata: StateFlow<MediaMetadata?> = _mediaMetadata

    private val _playbackState = MutableStateFlow<PlaybackState?>(null)
    val playbackState: StateFlow<PlaybackState?> = _playbackState

    private val _mediaColors = MutableStateFlow(0)
    val mediaColors: StateFlow<Int> = _mediaColors

    private val _currentColorScheme = MutableStateFlow<ColorScheme?>(null)
    val currentColorScheme: StateFlow<ColorScheme?> = _currentColorScheme

    private val scope = CoroutineScope(Dispatchers.Main)
    private var collectJob: Job? = null

    private var lastSavedPackageName: String? = null
    private val mediaSessionManager: MediaSessionManager = context.getSystemService(MediaSessionManager::class.java)!!
    private val activityLauncherUtils = ActivityLauncherUtils(context)
    private var activeController: MediaController? = null
    private val listeners = mutableSetOf<MediaMetadataListener>()

    /** Artwork from MediaControlPanel — same source as the QS/lock media player card. */
    private var artworkDrawable: Drawable? = null

    private val mediaControllerCallback = object : MediaController.Callback() {
        override fun onSessionDestroyed() {
            clearArtworkDrawable()
            _mediaMetadata.value = null
            _playbackState.value = null
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            _mediaMetadata.value = metadata
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            _playbackState.value = state
        }
    }

    /**
     * Prefer MediaSessionManager's change callback over a 1s getActiveSessions() poll.
     * The previous ticker flooded system_server binders and contributed to SystemUI kills
     * ("Too many Binders sent to SYSTEM").
     */
    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            scope.launch {
                applyActiveController(selectController(controllers.orEmpty()))
            }
        }

    init {
        lastSavedPackageName = Settings.System.getString(
            context.contentResolver,
            "media_session_last_package_name"
        )

        mediaSessionManager.addOnActiveSessionsChangedListener(sessionsChangedListener, null)

        scope.launch {
            applyActiveController(fetchActiveController())
        }

        // Recolor only when metadata changes — not on a fixed timer.
        scope.launch {
            mediaMetadata.collect {
                updateMediaColors()
            }
        }
    }

    private suspend fun fetchActiveController(): MediaController? = withContext(Dispatchers.IO) {
        selectController(mediaSessionManager.getActiveSessions(null).orEmpty())
    }

    private fun selectController(controllers: List<MediaController>): MediaController? {
        val preferredPackage = MediaSessionSelector.getPreferredPackage(context)
        return MediaSessionSelector.selectBestController(controllers, preferredPackage)
    }

    private suspend fun applyActiveController(controller: MediaController?) {
        if (sameSessions(activeController, controller)) {
            // Still refresh metadata/playback in case callbacks missed an update.
            _mediaMetadata.value = controller?.metadata
            _playbackState.value = controller?.playbackState
            return
        }
        activeController?.unregisterCallback(mediaControllerCallback)
        activeController = controller
        if (controller == null) {
            clearArtworkDrawable()
        }
        controller?.registerCallback(mediaControllerCallback)
        _mediaMetadata.value = controller?.metadata
        _playbackState.value = controller?.playbackState
        saveLastNonNullPackageName()
    }

    private suspend fun updateMediaColors() = withContext(Dispatchers.Default) {
        val bitmap = getMediaBitmap() ?: return@withContext

        val wallpaperColors = WallpaperColors.fromBitmap(bitmap) ?: return@withContext
        val config = context.resources.configuration
        val isDarkTheme = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        
        ColorScheme(wallpaperColors, isDarkTheme).let { scheme ->
            val newColor = if (isDarkTheme) scheme.accent1.s100 else scheme.accent1.s800
            if (_mediaColors.value != newColor) {
                _mediaColors.value = newColor
                _currentColorScheme.value = scheme
            }
        }
    }

    fun addMediaMetadataListener(listener: MediaMetadataListener) {
        listeners.add(listener)
        if (listeners.size == 1) {
            startCollecting()
        }
        listener.onMediaMetadataChanged()
        listener.onPlaybackStateChanged()
        listener.onMediaColorsChanged()
    }

    fun removeMediaMetadataListener(listener: MediaMetadataListener) {
        listeners.remove(listener)
        if (listeners.isEmpty()) {
            stopCollecting()
        }
    }

    private fun startCollecting() {
        collectJob = scope.launch {
            launch { mediaMetadata.collect { notifyListeners { onMediaMetadataChanged() } } }
            launch { playbackState.collect { notifyListeners { onPlaybackStateChanged() } } }
            launch { mediaColors.collect { notifyListeners { onMediaColorsChanged() } } }
        }
    }

    private fun stopCollecting() {
        collectJob?.cancel()
        collectJob = null
    }

    private fun notifyListeners(action: MediaMetadataListener.() -> Unit) {
        listeners.forEach { it.action() }
    }

    fun seekTo(time: Long) {
        activeController?.transportControls?.seekTo(time)
    }

    fun getTotalDuration() = mediaMetadata.value?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L

    private fun saveLastNonNullPackageName() {
        activeController?.packageName?.takeIf { it.isNotEmpty() }?.let { pkg ->
            if (pkg != lastSavedPackageName) {
                Settings.System.putString(
                    context.contentResolver,
                    "media_session_last_package_name",
                    pkg
                )
                lastSavedPackageName = pkg
            }
        }
    }

    fun getMediaBitmap(): Bitmap? {
        // Prefer MediaControlPanel artwork (Media3 / Muzza often only expose Icon there).
        drawableToBitmap(artworkDrawable)?.let { return it }

        val metadata = mediaMetadata.value ?: return null
        return metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: metadata.description?.iconBitmap
            ?: loadBitmapFromUri(metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI))
            ?: loadBitmapFromUri(metadata.getString(MediaMetadata.METADATA_KEY_ART_URI))
            ?: loadBitmapFromUri(metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI))
            ?: loadBitmapFromUri(metadata.description?.iconUri?.toString())
    }

    private fun drawableToBitmap(drawable: Drawable?): Bitmap? {
        if (drawable == null) return null
        if (drawable is BitmapDrawable) {
            return drawable.bitmap?.takeIf { !it.isRecycled }
        }
        val width = drawable.intrinsicWidth.coerceAtLeast(1)
        val height = drawable.intrinsicHeight.coerceAtLeast(1)
        return try {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun loadBitmapFromUri(uri: String?): Bitmap? {
        if (uri.isNullOrEmpty()) return null
        val parsed = Uri.parse(uri)
        return try {
            when (parsed.scheme) {
                ContentResolver.SCHEME_CONTENT,
                ContentResolver.SCHEME_ANDROID_RESOURCE,
                ContentResolver.SCHEME_FILE ->
                    context.contentResolver.openInputStream(parsed).use { inputStream ->
                        BitmapFactory.decodeStream(inputStream)
                    }
                // Media3 / Muzza often publish https album-art URIs (e.g. ytimg). ContentResolver
                // cannot open those; decode via URL when the platform grants SystemUI network.
                "http", "https" ->
                    java.net.URL(uri).openStream().use { inputStream ->
                        BitmapFactory.decodeStream(inputStream)
                    }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Called by MediaControlPanel with the same Icon artwork shown on the media card. */
    fun setArtworkDrawable(drawable: Drawable?) {
        artworkDrawable = drawable
        notifyListeners { onAlbumArtChanged() }
    }

    fun clearArtworkDrawable() {
        if (artworkDrawable == null) return
        artworkDrawable = null
        notifyListeners { onAlbumArtChanged() }
    }

    fun getMediaMetadata(): MediaMetadata? {
        return mediaMetadata.value
    }

    fun getMediaColor(): Int {
        return mediaColors.value
    }

    fun isMediaControllerAvailable() = activeController?.packageName?.isNotEmpty() ?: false

    fun isMediaPlaying() = MediaSessionSelector.isPlayingState(
        playbackState.value?.state ?: PlaybackState.STATE_NONE
    )

    fun getMediaControllerPlaybackState(): PlaybackState? {
        return activeController?.playbackState ?: null
    }

    private fun sameSessions(a: MediaController?, b: MediaController?): Boolean {
        if (a == b) return true
        if (a == null) return false
        return a.controlsSameSession(b)
    }

    private fun dispatchMediaKeyWithWakeLockToMediaSession(keycode: Int) {
        if (dispatchTransportKey(keycode)) {
            return
        }
        val helper = MediaSessionLegacyHelper.getHelper(context) ?: return
        var event = KeyEvent(
            SystemClock.uptimeMillis(),
            SystemClock.uptimeMillis(),
            KeyEvent.ACTION_DOWN,
            keycode,
            0
        )
        helper.sendMediaButtonEvent(event, true)
        event = KeyEvent.changeAction(event, KeyEvent.ACTION_UP)
        helper.sendMediaButtonEvent(event, true)
    }

    private fun dispatchTransportKey(keycode: Int): Boolean {
        val controller = activeController ?: return false
        val transportControls = controller.transportControls
        return when (keycode) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                transportControls.play()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                transportControls.pause()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (isMediaPlaying()) transportControls.pause() else transportControls.play()
                true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                transportControls.skipToNext()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                transportControls.skipToPrevious()
                true
            }
            else -> false
        }
    }

    fun prevSong() {
        dispatchMediaKeyWithWakeLockToMediaSession(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    fun nextSong() {
        dispatchMediaKeyWithWakeLockToMediaSession(KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun toggleMediaPlaybackState() {
        if (isMediaPlaying()) {
            dispatchMediaKeyWithWakeLockToMediaSession(KeyEvent.KEYCODE_MEDIA_PAUSE)
        } else {
            dispatchMediaKeyWithWakeLockToMediaSession(KeyEvent.KEYCODE_MEDIA_PLAY)
        }
    }
    
    fun showMediaDialog(view: View) {
        val packageName = lastSavedPackageName?.takeIf { it.isNotEmpty() } ?: return
        Dependency.get(MediaOutputDialogManager::class.java)
            .createAndShowWithController(
                packageName,
                true,
                Expandable.fromView(view).dialogController()
            )
    }

    fun launchMediaApp() {
        lastSavedPackageName?.takeIf { it.isNotEmpty() }?.let {
            activityLauncherUtils.launchMediaPlayerApp(it)
        }
    }
    
    private fun Expandable.dialogController(): DialogTransitionAnimator.Controller? {
        return dialogTransitionController(
            cuj =
                DialogCuj(
                    InteractionJankMonitor.CUJ_SHADE_DIALOG_OPEN,
                    MediaOutputDialogManager.INTERACTION_JANK_TAG
                )
        )
    }

    companion object {
        @Volatile
        private var instance: MediaSessionManagerHelper? = null

        fun getInstance(context: Context): MediaSessionManagerHelper =
            instance ?: synchronized(this) {
                instance ?: MediaSessionManagerHelper(context).also { instance = it }
            }
    }
}
