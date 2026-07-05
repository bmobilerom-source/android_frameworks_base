/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.systemui.applock;

import static android.view.WindowManager.LayoutParams.FLAG_SECURE;

import android.app.Activity;
import android.app.applock.AppLockManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.UserHandle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import com.android.systemui.res.R;
import com.bmobile.applock.ui.AppLockPinUiCallback;
import com.bmobile.applock.ui.AppLockPinUiFactory;
import com.bmobile.applock.ui.AppLockPinUiHost;

import javax.inject.Inject;

/** Fullscreen gate for locked pages. */
public class AppLockActivity extends Activity {
    private AppLockManager mAppLockManager;
    private String mPageId;
    private int mUserId;
    private Intent mOriginalIntent;
    private AppLockPinUiHost mPinHost;

    private final OnBackInvokedCallback mBackCallback = this::handleCancel;

    @Inject
    public AppLockActivity() {
        super();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        overridePendingTransition(0, 0);

        getWindow().addFlags(FLAG_SECURE);
        getWindow().setHideOverlayWindows(true);

        setContentView(R.layout.app_lock_challenge);

        mAppLockManager = getSystemService(AppLockManager.class);
        mPageId = getIntent().getStringExtra(AppLockManager.EXTRA_PAGE_ID);
        mUserId = getIntent().getIntExtra(Intent.EXTRA_USER_ID, UserHandle.myUserId());
        mOriginalIntent = getIntent().getParcelableExtra(AppLockManager.EXTRA_ORIGINAL_INTENT,
                Intent.class);

        Button cancel = findViewById(R.id.app_lock_cancel);
        cancel.setOnClickListener(v -> handleCancel());

        ViewGroup container = findViewById(R.id.app_lock_pin_host_container);
        String style = mAppLockManager != null ? mAppLockManager.getPinUiStyle() : null;
        mPinHost = AppLockPinUiFactory.createVerifier(this, style,
                pin -> mAppLockManager != null
                        && mAppLockManager.verifyPasswordForPage(pin, mPageId, mUserId),
                new AppLockPinUiCallback() {
                    @Override
                    public void onPinEntered(String pin) {
                        onUnlockSuccess();
                    }

                    @Override
                    public void onPinRejected() {
                        if (mPinHost != null) {
                            mPinHost.showWrongPin();
                        }
                    }
                });
        container.addView(mPinHost.getView(),
                new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));

        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, mBackCallback);
    }

    private void onUnlockSuccess() {
        if (getIntent().getBooleanExtra(AppLockManager.EXTRA_RETURN_TO_CALLER, false)) {
            setResult(RESULT_OK);
            finish();
            overridePendingTransition(0, 0);
        } else {
            launchOriginal();
            finish();
            overridePendingTransition(0, 0);
        }
    }

    @Override
    public void onBackPressed() {
        handleCancel();
    }

    @Override
    protected void onDestroy() {
        getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(mBackCallback);
        super.onDestroy();
    }

    private void handleCancel() {
        if (isFinishing()) {
            return;
        }
        if (getIntent().getBooleanExtra(AppLockManager.EXTRA_RETURN_TO_CALLER, false)) {
            setResult(RESULT_CANCELED);
            finish();
            overridePendingTransition(0, 0);
            return;
        }
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(home);
        finish();
    }

    private void launchOriginal() {
        if (mOriginalIntent == null) {
            return;
        }
        mOriginalIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivityAsUser(mOriginalIntent, UserHandle.of(mUserId));
    }
}
