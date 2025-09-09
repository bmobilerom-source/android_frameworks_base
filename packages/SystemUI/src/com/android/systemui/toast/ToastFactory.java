/*
 * Copyright (C) 2020 The Android Open Source Project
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

package com.android.systemui.toast;

import android.content.Context;
import android.os.SystemProperties;
import android.view.LayoutInflater;

import androidx.annotation.NonNull;

import com.android.systemui.Dumpable;
import com.android.systemui.dagger.SysUISingleton;
import com.android.systemui.dump.DumpManager;
import com.android.systemui.plugins.PluginListener;
import com.android.systemui.plugins.PluginManager;
import com.android.systemui.plugins.ToastPlugin;

import com.bmobile.toast.BmobileToastPlugin;

import java.io.PrintWriter;

import javax.inject.Inject;

/**
 * Factory for creating toasts to be shown by ToastUI.
 * These toasts can be customized by {@link ToastPlugin}.
 */
@SysUISingleton
public class ToastFactory implements Dumpable {
    // only one external ToastPlugin can be connected at a time.
    private ToastPlugin mExternalPlugin;
    private final BmobileToastPlugin mBuiltInPlugin;

    @Inject
    public ToastFactory(
            PluginManager pluginManager,
            DumpManager dumpManager,
            BmobileToastPlugin builtInPlugin) {
        mBuiltInPlugin = builtInPlugin;
        dumpManager.registerDumpable("ToastFactory", this);
        pluginManager.addPluginListener(
                new PluginListener<ToastPlugin>() {
                    @Override
                    public void onPluginConnected(ToastPlugin plugin, Context pluginContext) {
                        mExternalPlugin = plugin;
                    }

                    @Override
                    public void onPluginDisconnected(ToastPlugin plugin) {
                        if (plugin.equals(mExternalPlugin)) {
                            mExternalPlugin = null;
                        }
                    }
                }, ToastPlugin.class, false /* Allow multiple plugins */);
    }

    /**
     * Create a toast to be shown by ToastUI.
     */
    public SystemUIToast createToast(Context applicationContext, Context displayContext,
            CharSequence text, String packageName, int userId, int orientation) {
        return createToast(applicationContext, displayContext, text, packageName, userId, orientation,
                BmobileToastPlugin.STYLE_DEFAULT);
    }

    /**
     * Create a toast to be shown by ToastUI.
     */
    public SystemUIToast createToast(Context applicationContext, Context displayContext,
            CharSequence text, String packageName, int userId, int orientation, int toastStyle) {
        LayoutInflater layoutInflater = LayoutInflater.from(displayContext);
        BmobileToastPlugin builtIn = getActiveBuiltInPlugin();
        if (builtIn != null) {
            return new SystemUIToast(layoutInflater, applicationContext, displayContext, text,
                    builtIn.createToast(text, packageName, userId, toastStyle), packageName, userId,
                    orientation);
        }
        ToastPlugin plugin = mExternalPlugin;
        if (plugin != null) {
            return new SystemUIToast(layoutInflater, applicationContext, displayContext, text,
                    plugin.createToast(text, packageName, userId), packageName, userId,
                    orientation);
        }
        return new SystemUIToast(layoutInflater, applicationContext, displayContext, text,
                packageName, userId, orientation);
    }

    /** When "1", built-in BMobile toast styling is disabled (stock AOSP pill). */
    private static final String DISABLE_PROPERTY = "persist.sys.disable_bmobile_toast";

    private BmobileToastPlugin getActiveBuiltInPlugin() {
        if (SystemProperties.getBoolean(DISABLE_PROPERTY, false)) {
            return null;
        }
        return mBuiltInPlugin;
    }

    @Override
    public void dump(@NonNull PrintWriter pw, @NonNull String[] args) {
        pw.println("ToastFactory:");
        pw.println("    mBuiltInPlugin=" + mBuiltInPlugin);
        pw.println("    mExternalPlugin=" + mExternalPlugin);
    }
}
