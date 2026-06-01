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

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** Resolves pill background from wallpaper Monet colors when enabled. */
object IslandWallpaperTint {
    fun systemWallpaperColors(context: Context): WallpaperColors? {
        val wm = context.getSystemService(WallpaperManager::class.java) ?: return null
        return wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
    }

    fun pillBackgroundFromWallpaperColors(
        colors: WallpaperColors,
        systemDark: Boolean,
    ): Color {
        val primary = Color(colors.primaryColor.toArgb())
        val secondaryArgb = colors.secondaryColor?.toArgb()
        val blended =
            if (secondaryArgb != null) {
                lerp(primary, Color(secondaryArgb), 0.35f)
            } else {
                primary
            }
        val alpha = if (systemDark) 0.88f else 0.94f
        return blended.copy(alpha = alpha)
    }

    fun pillBackground(
        context: Context,
        settings: IslandSettings,
        systemDark: Boolean,
    ): Color {
        if (settings.monetTint && settings.theme == IslandThemeMode.SYSTEM) {
            val colors = systemWallpaperColors(context)
            if (colors != null) {
                return pillBackgroundFromWallpaperColors(colors, systemDark)
            }
        }
        return defaultPillBackground(settings.theme, systemDark)
    }

    fun defaultPillBackground(theme: IslandThemeMode, systemDark: Boolean): Color {
        return when (theme) {
            IslandThemeMode.AMOLED -> Color(0xFF000000)
            IslandThemeMode.LIGHT -> Color(0xFFF2F2F2)
            IslandThemeMode.DARK -> Color(0xFF2A2A2A)
            IslandThemeMode.SYSTEM ->
                if (systemDark) {
                    Color(0xFF2A2A2A)
                } else {
                    Color(0xFFF2F2F2)
                }
        }
    }
}
