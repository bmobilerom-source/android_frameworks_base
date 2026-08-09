/*
 * SPDX-FileCopyrightText: 2026 BMobile / LineageOS contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.alerter;

import android.annotation.MainThread;
import android.app.BmobileAlerterRequest;

import com.android.systemui.CoreStartable;
import com.android.systemui.dagger.SysUISingleton;
import com.android.systemui.statusbar.CommandQueue;
import com.bmobile.alerter.BmobileAlerterController;

import javax.inject.Inject;

/** Receives vendor alert IPC from CommandQueue and renders via {@link BmobileAlerterController}. */
@SysUISingleton
public class BmobileAlerterUI implements CoreStartable, CommandQueue.Callbacks {

    private final CommandQueue mCommandQueue;
    private final BmobileAlerterController mController;

    @Inject
    public BmobileAlerterUI(CommandQueue commandQueue, BmobileAlerterController controller) {
        mCommandQueue = commandQueue;
        mController = controller;
    }

    @Override
    public void start() {
        mCommandQueue.addCallback(this);
    }

    @Override
    @MainThread
    public void showBmobileAlerter(BmobileAlerterRequest request) {
        mController.show(request);
    }

    @Override
    @MainThread
    public void hideBmobileAlerter(String packageName, String token) {
        mController.hide(packageName, token);
    }
}
