/*
 * Copyright (C) 2025 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 */
package com.android.systemui.weather;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.ImageView;

/**
 * Placeholder for lockscreen clock layouts. Weather binding can be wired later; views stay gone
 * until then so inflation never crashes SystemUI.
 */
public class WeatherImageView extends ImageView {

    public WeatherImageView(Context context) {
        super(context);
    }

    public WeatherImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public WeatherImageView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }
}
