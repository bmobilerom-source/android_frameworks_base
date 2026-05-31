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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.net.Uri

/** Loads album artwork from [MediaMetadata] for the island media plugin. */
object IslandMediaArt {
    fun loadAlbumArtDrawable(context: Context, metadata: MediaMetadata?): Drawable? {
        if (metadata == null) {
            return null
        }
        val bitmap =
            metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                ?: loadBitmapFromUri(context, metadata.getString(MediaMetadata.METADATA_KEY_ART_URI))
                ?: loadBitmapFromUri(
                    context,
                    metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI),
                )
        if (bitmap == null || bitmap.isRecycled) {
            return null
        }
        return BitmapDrawable(context.resources, bitmap)
    }

    private fun loadBitmapFromUri(context: Context, uriString: String?): Bitmap? {
        if (uriString.isNullOrBlank()) {
            return null
        }
        return try {
            context.contentResolver.openInputStream(Uri.parse(uriString))?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream)
            }
        } catch (e: Exception) {
            null
        }
    }
}
