/*
 * SPDX-FileCopyrightText: 2026 BMobile / LineageOS contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.toast;

import android.content.Context;

import com.android.systemui.dagger.SysUISingleton;
import com.bmobile.toast.BmobileToastPlugin;

import dagger.Module;
import dagger.Provides;

/** Dagger wiring for the vendor BMobile toast plugin (lives outside SystemUI pods). */
@Module
public class BmobileToastDaggerModule {

    @Provides
    @SysUISingleton
    static BmobileToastPlugin provideBmobileToastPlugin(Context context) {
        return new BmobileToastPlugin(context);
    }
}
