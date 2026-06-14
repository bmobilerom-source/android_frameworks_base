/*
 * Copyright (C) 2025 LineageOS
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

package com.android.systemui.custom;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import java.util.Calendar;

/**
 * AOD clock drawn inside ambient text overlay. Animation runs only while visible.
 */
public class AODClockView extends View {

    public static final int STYLE_CLASSIC = 0;
    public static final int STYLE_MORPHING = 1;
    public static final int STYLE_PARTICLE = 2;
    public static final int STYLE_LIQUID = 3;
    public static final int STYLE_GEOMETRIC = 4;

    private static final long FRAME_INTERVAL_MS = 1000L / 10; // 10 FPS while visible

    private int mClockStyle = STYLE_CLASSIC;
    private Calendar mCalendar;
    private Paint mPaint;

    private long mStartTime;
    private float mAnimationPhase = 0f;

    private int mPrimaryColor = Color.WHITE;
    private int mSecondaryColor = Color.parseColor("#B0B0B0");
    private int mAccentColor = Color.parseColor("#00BFFF");

    private final Runnable mFrameRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isShown() || getVisibility() != VISIBLE) {
                return;
            }
            updateAnimation();
            invalidate();
            postDelayed(this, FRAME_INTERVAL_MS);
        }
    };

    public AODClockView(Context context) {
        super(context);
        init();
    }

    public AODClockView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public AODClockView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private static final float CLOCK_SCALE = 1.15f;

    private void init() {
        mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mCalendar = Calendar.getInstance();
        mStartTime = System.currentTimeMillis();
        setClickable(false);
        setFocusable(false);
    }

    public void startAnimationLoop() {
        removeCallbacks(mFrameRunnable);
        post(mFrameRunnable);
    }

    public void stopAnimationLoop() {
        removeCallbacks(mFrameRunnable);
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (changedView == this) {
            if (visibility == VISIBLE && isShown()) {
                startAnimationLoop();
            } else {
                stopAnimationLoop();
            }
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (getVisibility() == VISIBLE) {
            startAnimationLoop();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimationLoop();
        super.onDetachedFromWindow();
    }

    private void updateAnimation() {
        long currentTime = System.currentTimeMillis();
        mAnimationPhase = (currentTime - mStartTime) / 2000f;
        mCalendar.setTimeInMillis(currentTime);
    }

    public void setClockStyle(int style) {
        mClockStyle = style;
        invalidate();
    }

    public void setColors(int primary, int secondary, int accent) {
        mPrimaryColor = primary;
        mSecondaryColor = secondary;
        mAccentColor = accent;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        int centerX = width / 2;
        int centerY = height / 2;

        canvas.save();
        canvas.scale(CLOCK_SCALE, CLOCK_SCALE, centerX, centerY);

        mCalendar.setTimeInMillis(System.currentTimeMillis());
        int hours = mCalendar.get(Calendar.HOUR);
        int minutes = mCalendar.get(Calendar.MINUTE);
        int seconds = mCalendar.get(Calendar.SECOND);

        switch (mClockStyle) {
            case STYLE_CLASSIC:
                drawClassicClock(canvas, centerX, centerY, width, height, hours, minutes, seconds);
                break;
            case STYLE_MORPHING:
                drawMorphingClock(canvas, centerX, centerY, width, height, hours, minutes, seconds);
                break;
            case STYLE_PARTICLE:
                drawParticleClock(canvas, centerX, centerY, width, height, hours, minutes, seconds);
                break;
            case STYLE_LIQUID:
                drawLiquidClock(canvas, centerX, centerY, width, height, hours, minutes, seconds);
                break;
            case STYLE_GEOMETRIC:
                drawGeometricClock(canvas, centerX, centerY, width, height, hours, minutes, seconds);
                break;
            default:
                break;
        }
        canvas.restore();
    }

    private void drawClassicClock(Canvas canvas, int centerX, int centerY, int width, int height,
            int hours, int minutes, int seconds) {
        float radius = Math.min(width, height) * 0.35f;

        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(3f);
        mPaint.setColor(mSecondaryColor);
        canvas.drawCircle(centerX, centerY, radius, mPaint);

        mPaint.setStrokeWidth(2f);
        for (int i = 0; i < 12; i++) {
            double angle = Math.PI * 2 * i / 12 - Math.PI / 2;
            float startX = centerX + (float) (radius * 0.85 * Math.cos(angle));
            float startY = centerY + (float) (radius * 0.85 * Math.sin(angle));
            float endX = centerX + (float) (radius * 0.95 * Math.cos(angle));
            float endY = centerY + (float) (radius * 0.95 * Math.sin(angle));
            canvas.drawLine(startX, startY, endX, endY, mPaint);
        }

        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(mPrimaryColor);
        mPaint.setStrokeWidth(6f);
        double hourAngle = Math.PI * 2 * ((hours % 12) + minutes / 60.0) / 12 - Math.PI / 2;
        canvas.drawLine(centerX, centerY,
                centerX + (float) (radius * 0.5 * Math.cos(hourAngle)),
                centerY + (float) (radius * 0.5 * Math.sin(hourAngle)), mPaint);

        mPaint.setStrokeWidth(4f);
        double minuteAngle = Math.PI * 2 * minutes / 60 - Math.PI / 2;
        canvas.drawLine(centerX, centerY,
                centerX + (float) (radius * 0.7 * Math.cos(minuteAngle)),
                centerY + (float) (radius * 0.7 * Math.sin(minuteAngle)), mPaint);

        mPaint.setStrokeWidth(2f);
        mPaint.setColor(mAccentColor);
        double secondAngle = Math.PI * 2 * seconds / 60 - Math.PI / 2;
        canvas.drawLine(centerX, centerY,
                centerX + (float) (radius * 0.8 * Math.cos(secondAngle)),
                centerY + (float) (radius * 0.8 * Math.sin(secondAngle)), mPaint);

        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(mPrimaryColor);
        canvas.drawCircle(centerX, centerY, 4f, mPaint);
    }

    private void drawMorphingClock(Canvas canvas, int centerX, int centerY, int width, int height,
            int hours, int minutes, int seconds) {
        float radius = Math.min(width, height) * 0.4f;
        float morphFactor = (float) (Math.sin(mAnimationPhase * Math.PI * 2) + 1) / 2;

        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(Color.argb((int) (128 * morphFactor), Color.red(mAccentColor),
                Color.green(mAccentColor), Color.blue(mAccentColor)));
        canvas.drawCircle(centerX, centerY, radius * (0.8f + morphFactor * 0.2f), mPaint);

        mPaint.setColor(mPrimaryColor);
        mPaint.setTextSize(24f + morphFactor * 12f);
        mPaint.setTextAlign(Paint.Align.CENTER);
        String timeString = String.format("%02d:%02d", hours == 0 ? 12 : hours, minutes);
        canvas.drawText(timeString, centerX, centerY + 8, mPaint);
    }

    private void drawParticleClock(Canvas canvas, int centerX, int centerY, int width, int height,
            int hours, int minutes, int seconds) {
        float radius = Math.min(width, height) * 0.35f;
        mPaint.setStyle(Paint.Style.FILL);

        for (int i = 0; i < 24; i++) {
            double angle = Math.PI * 2 * i / 24 - Math.PI / 2;
            float x = centerX + (float) (radius * Math.cos(angle));
            float y = centerY + (float) (radius * Math.sin(angle));
            mPaint.setColor(i < hours ? mAccentColor : mSecondaryColor);
            canvas.drawCircle(x, y, i < hours ? 6f : 4f, mPaint);
        }

        double minuteAngle = Math.PI * 2 * minutes / 60 - Math.PI / 2;
        float minuteX = centerX + (float) (radius * 0.7 * Math.cos(minuteAngle));
        float minuteY = centerY + (float) (radius * 0.7 * Math.sin(minuteAngle));
        mPaint.setColor(mPrimaryColor);
        canvas.drawCircle(minuteX, minuteY, 8f, mPaint);
    }

    private void drawLiquidClock(Canvas canvas, int centerX, int centerY, int width, int height,
            int hours, int minutes, int seconds) {
        float liquidOffset = (float) Math.sin(mAnimationPhase * Math.PI * 2) * 5f;
        RectF liquidRect = new RectF(
                centerX - 80, centerY - 30 + liquidOffset,
                centerX + 80, centerY + 30 + liquidOffset);

        Path liquidPath = new Path();
        liquidPath.moveTo(liquidRect.left, liquidRect.top);
        liquidPath.lineTo(liquidRect.right, liquidRect.top);
        liquidPath.lineTo(liquidRect.right, liquidRect.bottom - 10);
        liquidPath.cubicTo(
                liquidRect.right - 10, liquidRect.bottom,
                liquidRect.left + 10, liquidRect.bottom,
                liquidRect.left, liquidRect.bottom - 10);
        liquidPath.close();

        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(Color.argb(128, Color.red(mAccentColor),
                Color.green(mAccentColor), Color.blue(mAccentColor)));
        canvas.drawPath(liquidPath, mPaint);

        mPaint.setColor(mPrimaryColor);
        mPaint.setTextSize(32f);
        mPaint.setTextAlign(Paint.Align.CENTER);
        String timeString = String.format("%02d:%02d", hours == 0 ? 12 : hours, minutes);
        canvas.drawText(timeString, centerX, centerY + 8, mPaint);
    }

    private void drawGeometricClock(Canvas canvas, int centerX, int centerY, int width, int height,
            int hours, int minutes, int seconds) {
        float size = Math.min(width, height) * 0.35f;
        mPaint.setStyle(Paint.Style.FILL);

        for (int i = 0; i < hours; i++) {
            float angle = (float) (Math.PI * 2 * i / 12 - Math.PI / 2);
            float x = centerX + (float) (size * 0.8 * Math.cos(angle));
            float y = centerY + (float) (size * 0.8 * Math.sin(angle));
            Path triangle = new Path();
            triangle.moveTo(x, y - 8);
            triangle.lineTo(x - 6, y + 8);
            triangle.lineTo(x + 6, y + 8);
            triangle.close();
            mPaint.setColor(Color.argb(255 - i * 20, Color.red(mPrimaryColor),
                    Color.green(mPrimaryColor), Color.blue(mPrimaryColor)));
            canvas.drawPath(triangle, mPaint);
        }

        mPaint.setColor(mPrimaryColor);
        canvas.drawCircle(centerX, centerY, 6f, mPaint);
    }
}
