/*
 * SPDX-FileCopyrightText: 2026 BMobile / LineageOS contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.alerter;

import android.content.Context;

import com.android.systemui.dagger.SysUISingleton;
import com.bmobile.alerter.BmobileAlerterController;

import dagger.Module;
import dagger.Provides;

/** Dagger wiring for the vendor BMobile alerter overlay. */
@Module
public class BmobileAlerterDaggerModule {

    @Provides
    @SysUISingleton
    static BmobileAlerterController provideBmobileAlerterController(Context context) {
        return new BmobileAlerterController(context);
    }
}
