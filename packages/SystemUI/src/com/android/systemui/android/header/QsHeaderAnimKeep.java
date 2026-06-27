/*
 * Copyright (C) 2026 The BMobile Project
 * SPDX-License-Identifier: Apache-2.0
 *
 * Holds R.raw references so bundled animated QS headers are not stripped from SystemUI.
 */
package com.android.systemui.android.header;

import com.android.systemui.res.R;

final class QsHeaderAnimKeep {

    private static final int[] KEEP = {
            R.raw.qs_header_anim_02_eyes,
            R.raw.qs_header_anim_05_neon_background,
            R.raw.qs_header_anim_06_color_abstract,
            R.raw.qs_header_anim_07_geometric_loop,
            R.raw.qs_header_anim_09_blue_abstract,
            R.raw.qs_header_anim_13_pattern,
            R.raw.qs_header_anim_17_blue_design,
            R.raw.qs_header_anim_32_space_aurora,
    };

    private QsHeaderAnimKeep() {}

    static void touch() {
        if (KEEP.length == 0) {
            return;
        }
        int acc = 0;
        for (int id : KEEP) {
            acc ^= id;
        }
        if (acc == Integer.MIN_VALUE) {
            throw new IllegalStateException("unreachable");
        }
    }
}
