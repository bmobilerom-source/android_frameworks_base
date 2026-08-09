/*
 * SPDX-FileCopyrightText: 2026 BMobile / LineageOS contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.alerter

import com.android.systemui.CoreStartable
import dagger.Binds
import dagger.Module
import dagger.multibindings.ClassKey
import dagger.multibindings.IntoMap

@Module
interface BmobileAlerterModule {
    @Binds
    @IntoMap
    @ClassKey(BmobileAlerterUI::class)
    fun bindBmobileAlerterStartable(service: BmobileAlerterUI): CoreStartable
}
