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

package com.android.systemui.qs

import com.android.systemui.qs.tiles.RingerModeTile
import com.android.systemui.qs.tiles.SafeAlertModeTile
import com.android.systemui.qs.tiles.SoundTile

/**
 * QS tiles that use a 3-zone horizontal picker ([RingerQSTileViewImpl],
 * [com.android.systemui.qs.tileimpl.SafeAlertQSTileViewImpl]). These must always render as
 * wide (multi-column) tiles so each zone is easy to tap.
 */
object MultiZonePickerTiles {
    val specs: Set<String> =
        setOf(
            SafeAlertModeTile.TILE_SPEC,
            RingerModeTile.TILE_SPEC,
            SoundTile.TILE_SPEC,
        )

    fun isZonePicker(spec: String): Boolean = spec in specs
}
