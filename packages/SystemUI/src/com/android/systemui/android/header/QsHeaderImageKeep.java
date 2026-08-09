/*
 * Copyright (C) 2026 The BMobile Project
 * SPDX-License-Identifier: Apache-2.0
 *
 * Holds R.drawable references so AAPT2 keeps optional QS header packs in the
 * SystemUI APK. Supreme CPD customer pack only (qs_header_image_101..119).
 */
package com.android.systemui.android.header;

import com.android.systemui.res.R;

final class QsHeaderImageKeep {

    private static final int[] KEEP = {
            R.drawable.qs_header_image_101,
            R.drawable.qs_header_image_102,
            R.drawable.qs_header_image_103,
            R.drawable.qs_header_image_104,
            R.drawable.qs_header_image_105,
            R.drawable.qs_header_image_106,
            R.drawable.qs_header_image_107,
            R.drawable.qs_header_image_108,
            R.drawable.qs_header_image_109,
            R.drawable.qs_header_image_110,
            R.drawable.qs_header_image_111,
            R.drawable.qs_header_image_112,
            R.drawable.qs_header_image_113,
            R.drawable.qs_header_image_114,
            R.drawable.qs_header_image_115,
            R.drawable.qs_header_image_116,
            R.drawable.qs_header_image_117,
            R.drawable.qs_header_image_118,
            R.drawable.qs_header_image_119,
    };

    private QsHeaderImageKeep() {}

    /** Called at startup so KEEP is not dead-stripped. */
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
