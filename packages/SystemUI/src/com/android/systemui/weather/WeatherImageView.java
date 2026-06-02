/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.systemui.weather;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;
import android.widget.ImageView;

import com.android.internal.util.android.OmniJawsClient;
import com.android.internal.util.android.OmniJawsClient.WeatherInfo;

/**
 * Lockscreen weather icon backed by OmniJaws when available.
 */
public class WeatherImageView extends ImageView implements OmniJawsClient.OmniJawsObserver {

    private final OmniJawsClient mClient = OmniJawsClient.get();

    public WeatherImageView(Context context) {
        this(context, null);
    }

    public WeatherImageView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public WeatherImageView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setVisibility(GONE);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mClient.addObserver(getContext(), this);
        queryAndUpdateWeather();
    }

    @Override
    protected void onDetachedFromWindow() {
        mClient.removeObserver(getContext(), this);
        super.onDetachedFromWindow();
    }

    @Override
    public void weatherUpdated() {
        queryAndUpdateWeather();
    }

    @Override
    public void weatherError(int errorReason) {
        setVisibility(GONE);
    }

    private void queryAndUpdateWeather() {
        try {
            if (!mClient.isOmniJawsEnabled(getContext())) {
                setVisibility(GONE);
                return;
            }
            mClient.queryWeather(getContext());
            WeatherInfo info = mClient.getWeatherInfo();
            if (info == null) {
                setVisibility(GONE);
                return;
            }
            Drawable icon = mClient.getWeatherConditionImage(getContext(), info.conditionCode);
            if (icon == null) {
                setVisibility(GONE);
                return;
            }
            setImageDrawable(icon);
            setVisibility(VISIBLE);
        } catch (Exception ignored) {
            setVisibility(GONE);
        }
    }
}
