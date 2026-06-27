/*
 * Copyright (C) 2026 BMobile
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.android.header

import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable

/** Start or stop GIF/WebP header animation to match shade visibility. */
object QsHeaderAnimatable {

    @JvmStatic
    fun setRunning(drawable: Drawable?, running: Boolean) {
        val anim = drawable as? Animatable ?: return
        if (running) {
            // Always (re)start after ImageView attach. FileHeaderProvider may have
            // called start() before setImageDrawable, leaving isRunning=true with
            // no callback — animation then freezes on frame 0.
            if (anim.isRunning) {
                anim.stop()
            }
            anim.start()
        } else if (anim.isRunning) {
            anim.stop()
        }
    }
}
