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

package com.android.systemui.statusbar.bubblenotice

import android.content.Context
import android.content.pm.PackageManager

/** Kid-safe defaults: Messages and SafeAlert when those packages are installed. */
object BubbleNoticeDefaults {
    val PREFERRED_PACKAGES =
        listOf(
            "com.android.messaging",
            "com.bmobile.safealert",
        )

    fun installedPreferredPackages(context: Context): Set<String> {
        val pm = context.packageManager
        val out = linkedSetOf<String>()
        for (pkg in PREFERRED_PACKAGES) {
            if (isInstalled(pm, pkg)) {
                out.add(pkg)
            }
        }
        return out
    }

    private fun isInstalled(pm: PackageManager, packageName: String): Boolean {
        return try {
            pm.getApplicationInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }
}
