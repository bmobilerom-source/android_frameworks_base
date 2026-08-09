/*
 * Copyright (C) 2023-2024 The risingOS Android Project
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
package com.android.systemui.util;

import android.content.Context;

import com.android.systemui.Dependency;
import com.android.systemui.statusbar.phone.ScrimController;

/**
 * Former MediaArt bridge — inert. Lockscreen media art was removed from this ROM because
 * MediaSessionManagerHelper always-on registration flooded system_server binders and killed
 * SystemUI. Kept as a no-op stub so QSImpl / ScrimView call sites still compile.
 */
public class ScrimUtils {

    public enum ExpansionState {
        QS_NOT_EXPANDED,
        QS_FULLY_EXPANDED
    }

    private static ScrimUtils instance;
    private final ScrimController mScrimController;

    private ScrimUtils(Context context) {
        mScrimController = Dependency.get(ScrimController.class);
    }

    public static ScrimUtils getInstance(Context context) {
        if (instance == null) {
            instance = new ScrimUtils(context);
        }
        return instance;
    }

    public void setViewAlpha(float subjectAlpha) {}

    public void setQsExpansion(float expansion) {}

    public void onScreenStateChange() {}

    public void onScrimDispatched() {}

    public float getScrimBehindAlphaKeyguard() {
        return mScrimController.getScrimBehindAlpha();
    }
}
