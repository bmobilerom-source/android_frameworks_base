/*
 * Copyright (C) 2018-2023 The LineageOS Project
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

package com.android.systemui.statusbar.phone;

import android.content.Context;
import android.database.ContentObserver;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import com.android.systemui.Dependency;
import com.android.systemui.plugins.DarkIconDispatcher;
import com.android.systemui.res.R;
import com.android.systemui.statusbar.phone.ui.StatusBarIconController;
import com.android.systemui.statusbar.policy.Clock;

import lineageos.providers.LineageSettings;

public class ClockController {

    private static final String TAG = "ClockController";

    private static final int CLOCK_POSITION_RIGHT = 0;
    private static final int CLOCK_POSITION_CENTER = 1;
    private static final int CLOCK_POSITION_LEFT = 2;

    private Context mContext;
    private View mStatusBar;
    private Clock mActiveClock, mCenterClock, mLeftClock, mRightClock;

    private int mClockPosition;
    private boolean mDenyListed;

    public ClockController(Context context, View statusBar) {
        mContext = context;
        mStatusBar = statusBar;

        mCenterClock = statusBar.findViewById(R.id.clock_center);
        mLeftClock = statusBar.findViewById(R.id.clock);
        mRightClock = statusBar.findViewById(R.id.clock_right);

        mActiveClock = firstAvailableClock(mLeftClock, mCenterClock, mRightClock);

        Uri iconHideList = Settings.Secure.getUriFor(StatusBarIconController.ICON_HIDE_LIST);
        Uri statusBarClock = LineageSettings.System.getUriFor(
                LineageSettings.System.STATUS_BAR_CLOCK);
        ContentObserver contentObserver = new ContentObserver(null) {
            @Override
            public void onChange(boolean selfChange, @Nullable Uri uri) {
                if (iconHideList.equals(uri)) {
                    mDenyListed = StatusBarIconController.getIconHideList(mContext,
                            Settings.Secure.getString(mContext.getContentResolver(),
                                    StatusBarIconController.ICON_HIDE_LIST)).contains("clock");
                } else if (statusBarClock.equals(uri)) {
                    mClockPosition = LineageSettings.System.getInt(mContext.getContentResolver(),
                            LineageSettings.System.STATUS_BAR_CLOCK, CLOCK_POSITION_LEFT);
                }
                updateActiveClock();
            }
        };
        mContext.getContentResolver().registerContentObserver(iconHideList, false, contentObserver);
        mContext.getContentResolver().registerContentObserver(statusBarClock, false,
                contentObserver);
        contentObserver.onChange(true, iconHideList);
        contentObserver.onChange(true, statusBarClock);
        updateCenteredAreaGravity();
    }

    public Clock getClock() {
        switch (mClockPosition) {
            case CLOCK_POSITION_RIGHT:
                return firstAvailableClock(mRightClock, mLeftClock, mCenterClock);
            case CLOCK_POSITION_CENTER:
                return firstAvailableClock(mCenterClock, mLeftClock, mRightClock);
            case CLOCK_POSITION_LEFT:
            default:
                return firstAvailableClock(mLeftClock, mCenterClock, mRightClock);
        }
    }

    private static Clock firstAvailableClock(Clock primary, Clock secondary, Clock tertiary) {
        if (primary != null) {
            return primary;
        }
        if (secondary != null) {
            return secondary;
        }
        return tertiary;
    }

    private void updateActiveClock() {
        mContext.getMainExecutor().execute(() -> {
            final Clock nextClock = getClock();
            if (nextClock == null) {
                return;
            }
            if (mActiveClock != null) {
                mActiveClock.setClockVisibleByUser(false);
                removeDarkReceiver();
            }
            mActiveClock = nextClock;
            if (mLeftClock != null && mLeftClock != mActiveClock) {
                mLeftClock.setClockVisibleByUser(false);
            }
            if (mCenterClock != null && mCenterClock != mActiveClock) {
                mCenterClock.setClockVisibleByUser(false);
            }
            if (mRightClock != null && mRightClock != mActiveClock) {
                mRightClock.setClockVisibleByUser(false);
            }
            addDarkReceiver();

            // Override any previous setting
            mActiveClock.setClockVisibleByUser(!mDenyListed);
            updateCenteredAreaGravity();
        });
    }

    /**
     * On tall center-cutout devices (e.g. crosshatch / Pixel 3 XL) the clock must sit in the
     * bottom of the status bar band, not at the top of {@code centered_area} where the notch is.
     */
    private void updateCenteredAreaGravity() {
        View centeredArea = mStatusBar.findViewById(R.id.centered_area);
        if (!(centeredArea instanceof LinearLayout)) {
            return;
        }
        LinearLayout area = (LinearLayout) centeredArea;
        int gravity = mClockPosition == CLOCK_POSITION_CENTER
                ? (Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL)
                : (Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        area.setGravity(gravity);
    }

    public void addDarkReceiver() {
        if (mActiveClock != null) {
            Dependency.get(DarkIconDispatcher.class).addDarkReceiver(mActiveClock);
        }
    }

    public void removeDarkReceiver() {
        if (mActiveClock != null) {
            Dependency.get(DarkIconDispatcher.class).removeDarkReceiver(mActiveClock);
        }
    }

    public void onDensityOrFontScaleChanged() {
        if (mActiveClock != null) {
            mActiveClock.onDensityOrFontScaleChanged();
        }
    }
}
