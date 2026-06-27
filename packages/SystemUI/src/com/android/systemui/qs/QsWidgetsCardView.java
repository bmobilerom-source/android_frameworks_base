/*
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

package com.android.systemui.qs;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Icon;
import android.hardware.camera2.CameraManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionLegacyHelper;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.AsyncTask;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.Vibrator;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;

import com.android.internal.graphics.ColorUtils;
import com.android.systemui.Dependency;
import com.android.systemui.plugins.ActivityStarter;
import com.android.systemui.res.R;
import com.android.systemui.statusbar.NotificationMediaManager;
import com.android.systemui.statusbar.policy.FlashlightController;
import com.android.systemui.util.ActivityLauncherUtils;
import com.android.systemui.util.MediaSessionSelector;

import java.util.ArrayList;
import java.util.List;

/**
 * Swipable QS widgets card (media player + torch/timer/calculator/camera) for Compose QS.
 */
public class QsWidgetsCardView extends FrameLayout {

    private static final int PAGE_MEDIA = 0;
    private static final int PAGE_WIDGETS = 1;

    private final Context mContext;
    private final ActivityLauncherUtils mActivityLauncherUtils;
    private final FlashlightController mFlashlightController;
    private final NotificationMediaManager mNotifManager;
    private final ActivityStarter mActivityStarter;
    private final CameraManager mCameraManager;
    private final Vibrator mVibrator;
    private final Handler mHandler = new Handler(Looper.getMainLooper());

    private ViewPager mViewPager;
    private View mMediaLayout;
    private View mWidgetsLayout;
    private ImageView mTorch;
    private ImageView mClockTimer;
    private ImageView mCalculator;
    private ImageView mCamera;
    private LinearLayout mWidgetsBg;
    private View mMediaCard;
    private ImageView mMediaAlbumArtBg;
    private TextView mMediaTitle;
    private View mMediaTitleContainer;
    private TextView mMediaArtist;
    private ImageView mMediaPrevBtn;
    private ImageView mMediaPlayBtn;
    private ImageView mMediaNextBtn;
    private ImageView mPlayerIcon;
    private QsControlsPageIndicator mMediaPageIndicator;
    private QsControlsPageIndicator mWidgetsPageIndicator;

    private final List<View> mPagerViews = new ArrayList<>();
    private final List<ImageView> mWidgetTiles = new ArrayList<>();
    private final List<View> mMediaControlViews = new ArrayList<>();
    private final List<View> mMediaTextViews = new ArrayList<>();

    private String mCameraId;
    private boolean mFlashOn;
    private boolean mMediaPollingStarted;
    private boolean mClearingMetadata;

    private int mAccentColor;
    private int mBgColor;
    private int mTintColor;
    private int mContainerColor;

    private MediaController mController;
    private MediaMetadata mMediaMetadata;
    private Bitmap mAlbumArt;

    private final Runnable mMediaUpdater = this::updateMediaController;

    private final MediaController.Callback mMediaCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(@NonNull PlaybackState state) {
            updateMediaController();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            mMediaMetadata = metadata;
            updateMediaController();
        }
    };

    private final FlashlightController.FlashlightListener mFlashlightCallback =
            new FlashlightController.FlashlightListener() {
                @Override
                public void onFlashlightChanged(boolean enabled) {
                    mFlashOn = enabled;
                    updateTiles();
                }

                @Override
                public void onFlashlightError() {}

                @Override
                public void onFlashlightAvailabilityChanged(boolean available) {
                    mFlashOn = mFlashlightController.isEnabled() && available;
                    updateTiles();
                }
            };

    public QsWidgetsCardView(@NonNull Context context) {
        this(context, null);
    }

    public QsWidgetsCardView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mContext = context;
        mActivityLauncherUtils = new ActivityLauncherUtils(context);
        mFlashlightController = Dependency.get(FlashlightController.class);
        mNotifManager = Dependency.get(NotificationMediaManager.class);
        mActivityStarter = Dependency.get(ActivityStarter.class);
        mCameraManager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
        mVibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        try {
            mCameraId = mCameraManager.getCameraIdList()[0];
        } catch (Exception ignored) {
            mCameraId = null;
        }
        LayoutInflater.from(context).inflate(R.layout.qs_widgets_card_layout, this, true);
        bindViews();
        setupViewPager();
        setClickListeners();
        updateColors();
        showPage(PAGE_MEDIA);
    }

    private void bindViews() {
        mViewPager = findViewById(R.id.qs_widgets_card_pager);
        mMediaLayout = LayoutInflater.from(mContext).inflate(R.layout.qs_controls_media_widgets, null);
        mWidgetsLayout = LayoutInflater.from(mContext).inflate(R.layout.qs_controls_tile_widgets, null);

        mTorch = mWidgetsLayout.findViewById(R.id.qs_flashlight);
        mClockTimer = mWidgetsLayout.findViewById(R.id.qs_clock_timer);
        mCalculator = mWidgetsLayout.findViewById(R.id.qs_calculator);
        mCamera = mWidgetsLayout.findViewById(R.id.qs_camera);
        mWidgetsBg = mWidgetsLayout.findViewById(R.id.qs_controls_widgets_layout);
        mWidgetsPageIndicator = mWidgetsLayout.findViewById(R.id.widgets_page_indicator);

        mMediaCard = mMediaLayout.findViewById(R.id.media_cardview);
        mMediaAlbumArtBg = mMediaLayout.findViewById(R.id.media_art_bg);
        if (mMediaAlbumArtBg != null) {
            mMediaAlbumArtBg.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        }
        mMediaTitle = mMediaLayout.findViewById(R.id.media_title);
        mMediaTitleContainer = mMediaLayout.findViewById(R.id.media_title_container);
        mMediaArtist = mMediaLayout.findViewById(R.id.artist_name);
        mMediaPrevBtn = mMediaLayout.findViewById(R.id.previous_button);
        mMediaPlayBtn = mMediaLayout.findViewById(R.id.play_button);
        mMediaNextBtn = mMediaLayout.findViewById(R.id.next_button);
        mPlayerIcon = mMediaLayout.findViewById(R.id.player_icon);
        mMediaPageIndicator = mMediaLayout.findViewById(R.id.media_page_indicator);

        mPagerViews.add(mMediaLayout);
        mPagerViews.add(mWidgetsLayout);

        mWidgetTiles.add(mTorch);
        mWidgetTiles.add(mClockTimer);
        mWidgetTiles.add(mCalculator);
        mWidgetTiles.add(mCamera);

        mMediaControlViews.add(mMediaPrevBtn);
        mMediaControlViews.add(mMediaPlayBtn);
        mMediaControlViews.add(mMediaNextBtn);

        mMediaTextViews.add(mMediaTitle);
        mMediaTextViews.add(mMediaArtist);
        mMediaTextViews.add(mPlayerIcon);
    }

    private void setupViewPager() {
        if (mViewPager == null) {
            return;
        }

        PagerAdapter adapter = new PagerAdapter() {
            @Override
            public int getCount() {
                return mPagerViews.size();
            }

            @Override
            public boolean isViewFromObject(@NonNull View view, @NonNull Object object) {
                return view == object;
            }

            @NonNull
            @Override
            public Object instantiateItem(@NonNull ViewGroup container, int position) {
                View view = mPagerViews.get(position);
                if (view.getParent() != null) {
                    ((ViewGroup) view.getParent()).removeView(view);
                }
                container.addView(view);
                return view;
            }

            @Override
            public void destroyItem(@NonNull ViewGroup container, int position, @NonNull Object object) {
                container.removeView((View) object);
            }
        };

        mViewPager.setAdapter(adapter);
        mViewPager.setOffscreenPageLimit(1);
        if (mMediaPageIndicator != null) {
            mMediaPageIndicator.setupWithViewPager(mViewPager);
        }
        if (mWidgetsPageIndicator != null) {
            mWidgetsPageIndicator.setupWithViewPager(mViewPager);
        }
        mViewPager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                showPage(position);
            }
        });
    }

    private void showPage(int position) {
        if (mMediaLayout != null) {
            mMediaLayout.setVisibility(position == PAGE_MEDIA ? VISIBLE : GONE);
        }
        if (mWidgetsLayout != null) {
            mWidgetsLayout.setVisibility(position == PAGE_WIDGETS ? VISIBLE : GONE);
        }
    }

    private void setClickListeners() {
        mTorch.setOnClickListener(view -> {
            performWidgetHaptic();
            toggleFlashlight();
        });
        mClockTimer.setOnClickListener(view -> {
            performWidgetHaptic();
            launchSafely(() -> mActivityLauncherUtils.launchTimer());
        });
        mCalculator.setOnClickListener(view -> {
            performWidgetHaptic();
            launchSafely(() -> mActivityLauncherUtils.launchStudyHelperPage());
        });
        mCamera.setOnClickListener(view -> {
            performWidgetHaptic();
            launchSafely(() -> mActivityLauncherUtils.launchCamera());
        });
        mMediaPlayBtn.setOnClickListener(view -> performMediaAction(MediaAction.TOGGLE_PLAYBACK));
        mMediaPrevBtn.setOnClickListener(view -> performMediaAction(MediaAction.PLAY_PREVIOUS));
        mMediaNextBtn.setOnClickListener(view -> performMediaAction(MediaAction.PLAY_NEXT));
        mMediaTitleContainer.setOnClickListener(view ->
                launchSafely(() -> mActivityLauncherUtils.launchMediaPlayerApp()));
        mMediaTitleContainer.setOnLongClickListener(view -> {
            showMediaOutputDialog();
            return true;
        });
    }

    private void launchSafely(Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            android.util.Log.e("QsWidgetsCardView", "Failed to launch activity", e);
        }
    }

    private void performWidgetHaptic() {
        QsTileHaptics.INSTANCE.performClick(this, mVibrator);
    }

    private void toggleFlashlight() {
        if (mCameraId == null) {
            return;
        }
        try {
            mCameraManager.setTorchMode(mCameraId, !mFlashOn);
            mFlashOn = !mFlashOn;
            updateTiles();
        } catch (Exception ignored) {
        }
    }

    private void updateTiles() {
        for (ImageView tile : mWidgetTiles) {
            if (tile == null) {
                continue;
            }
            final boolean accentActive = (tile == mTorch && mFlashOn) || tile == mCamera;
            final int backgroundResource = accentActive
                    ? R.drawable.qs_controls_tile_background_active
                    : R.drawable.qs_controls_tile_background;
            final int imageTintColor = accentActive ? mBgColor : mTintColor;
            final int backgroundTintColor = accentActive ? mAccentColor : mBgColor;
            tile.setBackgroundResource(backgroundResource);
            tile.setImageTintList(ColorStateList.valueOf(imageTintColor));
            tile.setBackgroundTintList(ColorStateList.valueOf(backgroundTintColor));
        }
    }

    public void updateColors() {
        mAccentColor = mContext.getColor(isNightMode()
                ? R.color.qs_controls_warning_tile_color_dark
                : R.color.qs_controls_warning_tile_color_light);
        mContainerColor = resolveThemeColor(R.attr.shadeInactive,
                isNightMode()
                        ? R.color.qs_controls_container_bg_color_dark
                        : R.color.qs_controls_container_bg_color_light);
        mBgColor = resolveThemeColor(R.attr.scHigh,
                isNightMode()
                        ? R.color.qs_controls_bg_color_dark
                        : R.color.qs_controls_bg_color_light);
        mTintColor = resolveThemeColor(R.attr.onShadeInactive,
                isNightMode()
                        ? R.color.qs_controls_bg_color_light
                        : R.color.qs_controls_bg_color_dark);
        if (mWidgetsBg != null) {
            mWidgetsBg.setBackgroundTintList(ColorStateList.valueOf(mContainerColor));
        }
        if (mMediaCard != null && mMediaCard.getBackground() != null) {
            mMediaCard.getBackground().setTint(mContainerColor);
        }
        if (mMediaPageIndicator != null) {
            mMediaPageIndicator.updateColors(isNightMode());
        }
        if (mWidgetsPageIndicator != null) {
            mWidgetsPageIndicator.updateColors(isNightMode());
        }
        updateTiles();
        updateMediaPlaybackState();
    }

    private int resolveThemeColor(int attr, int fallbackColorRes) {
        TypedValue typedValue = new TypedValue();
        if (mContext.getTheme().resolveAttribute(attr, typedValue, true)) {
            if (typedValue.type >= TypedValue.TYPE_FIRST_COLOR_INT
                    && typedValue.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return typedValue.data;
            }
            if (typedValue.resourceId != 0) {
                return mContext.getColor(typedValue.resourceId);
            }
        }
        return mContext.getColor(fallbackColorRes);
    }

    private boolean isNightMode() {
        return (mContext.getResources().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mFlashlightController.addCallback(mFlashlightCallback);
        mFlashOn = mFlashlightController.isEnabled();
        updateColors();
        startMediaPolling();
        updateMediaController();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        mFlashlightController.removeCallback(mFlashlightCallback);
        stopMediaPolling();
        if (mController != null) {
            mController.unregisterCallback(mMediaCallback);
            mController = null;
        }
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE && isAttachedToWindow()) {
            startMediaPolling();
            updateMediaController();
            updateColors();
        } else if (visibility != VISIBLE) {
            stopMediaPolling();
        }
    }

    @Override
    protected void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        updateColors();
    }

    private void startMediaPolling() {
        if (mMediaPollingStarted) {
            return;
        }
        mMediaPollingStarted = true;
        mHandler.removeCallbacks(mMediaUpdater);
        mHandler.post(mMediaUpdater);
    }

    private void stopMediaPolling() {
        mMediaPollingStarted = false;
        mHandler.removeCallbacks(mMediaUpdater);
    }

    private void updateMediaController() {
        if (mMediaPollingStarted) {
            mHandler.removeCallbacks(mMediaUpdater);
            mHandler.postDelayed(mMediaUpdater, 1000);
        }

        MediaController localController = getActiveLocalMediaController();
        if (localController == null) {
            if (mController != null) {
                mController.unregisterCallback(mMediaCallback);
                mController = null;
            }
            mMediaMetadata = null;
            updateMediaPlaybackState();
            return;
        }
        if (!mNotifManager.sameSessions(mController, localController)) {
            if (mController != null) {
                mController.unregisterCallback(mMediaCallback);
            }
            mController = localController;
            mController.registerCallback(mMediaCallback);
        }
        mMediaMetadata = mController.getMetadata();
        saveLastMediaPackageName();
        updateMediaPlaybackState();
    }

    private void saveLastMediaPackageName() {
        if (!isMediaControllerAvailable()) {
            return;
        }
        final String packageName = mController.getPackageName();
        if (TextUtils.isEmpty(packageName)) {
            return;
        }
        Settings.System.putString(
                mContext.getContentResolver(),
                "media_session_last_package_name",
                packageName);
    }

    private MediaController getActiveLocalMediaController() {
        MediaSessionManager mediaSessionManager =
                mContext.getSystemService(MediaSessionManager.class);
        final String preferredPackage = MediaSessionSelector.getPreferredPackage(mContext);
        return MediaSessionSelector.selectBestController(
                mediaSessionManager.getActiveSessions(null),
                preferredPackage);
    }

    private boolean isMediaControllerAvailable() {
        return mController != null && !TextUtils.isEmpty(mController.getPackageName());
    }

    private void updateMediaPlaybackState() {
        updateMediaMetadata();
        postDelayed(this::updateMediaMetadata, 250);
    }

    private void updateMediaMetadata() {
        Bitmap albumArt = getMetadataArtwork(mMediaMetadata);
        if (albumArt != null) {
            new ProcessArtworkTask().execute(albumArt);
        } else if (mMediaAlbumArtBg != null) {
            mMediaAlbumArtBg.setImageBitmap(null);
        }
        updateMediaViews();
    }

    private Bitmap getMetadataArtwork(MediaMetadata metadata) {
        if (metadata == null) {
            return null;
        }
        Bitmap albumArt = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (albumArt != null) {
            return albumArt;
        }
        albumArt = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (albumArt != null) {
            return albumArt;
        }
        return metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
    }

    private boolean isMediaPlaying() {
        if (!isMediaControllerAvailable()) {
            return false;
        }
        final PlaybackState state = mController.getPlaybackState();
        return state != null && MediaSessionSelector.isPlayingState(state.getState());
    }

    private void clearMediaMetadata() {
        if (mClearingMetadata) {
            return;
        }
        mClearingMetadata = true;
        mMediaMetadata = null;
        mAlbumArt = null;
        mClearingMetadata = false;
        if (mMediaPlayBtn != null) {
            mMediaPlayBtn.setImageResource(R.drawable.ic_media_play);
        }
    }

    private void updateMediaViews() {
        if (!isMediaControllerAvailable()) {
            clearMediaMetadata();
            if (mMediaTitle != null) {
                mMediaTitle.setText(mContext.getString(R.string.no_media_playing));
            }
            if (mMediaArtist != null) {
                mMediaArtist.setText("");
            }
            if (mPlayerIcon != null) {
                mPlayerIcon.setImageIcon(null);
            }
            for (View view : mMediaControlViews) {
                view.setVisibility(GONE);
            }
            return;
        }
        if (mMediaPlayBtn != null) {
            mMediaPlayBtn.setImageResource(isMediaPlaying()
                    ? R.drawable.ic_media_pause : R.drawable.ic_media_play);
            mMediaPlayBtn.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        }
        if (mMediaPrevBtn != null) {
            mMediaPrevBtn.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        }
        if (mMediaNextBtn != null) {
            mMediaNextBtn.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        }
        CharSequence title = mMediaMetadata == null
                ? null : mMediaMetadata.getText(MediaMetadata.METADATA_KEY_TITLE);
        CharSequence artist = mMediaMetadata == null
                ? null : mMediaMetadata.getText(MediaMetadata.METADATA_KEY_ARTIST);
        if (TextUtils.isEmpty(artist) && mMediaMetadata != null) {
            artist = mMediaMetadata.getText(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        }
        if (mMediaTitle != null) {
            mMediaTitle.setText(title != null ? title : mContext.getString(R.string.no_media_playing));
        }
        if (mMediaArtist != null) {
            mMediaArtist.setText(artist != null ? artist : "");
        }
        if (mPlayerIcon != null) {
            mPlayerIcon.setImageIcon(getMediaPlayerIcon());
        }
        final int textColor = Color.WHITE;
        final int secondaryTextColor = 0xE6FFFFFF;
        for (View view : mMediaTextViews) {
            if (view instanceof TextView) {
                ((TextView) view).setTextColor(
                        view == mMediaArtist ? secondaryTextColor : textColor);
            } else if (view instanceof ImageView) {
                ((ImageView) view).setImageTintList(null);
            }
        }
        for (View view : mMediaControlViews) {
            view.setVisibility(VISIBLE);
        }
    }

    private Icon getMediaPlayerIcon() {
        if (mNotifManager != null) {
            Icon mediaIcon = mNotifManager.getMediaIcon();
            if (mediaIcon != null) {
                return mediaIcon;
            }
        }
        String packageName = isMediaControllerAvailable()
                ? mController.getPackageName()
                : mActivityLauncherUtils.getDefaultMusicPlayerPackage();
        if (TextUtils.isEmpty(packageName)) {
            packageName = mActivityLauncherUtils.getInstalledMusicApp();
        }
        if (TextUtils.isEmpty(packageName)) {
            return null;
        }
        try {
            return Icon.createWithResource(packageName,
                    mContext.getPackageManager().getApplicationInfo(packageName, 0).icon);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private class ProcessArtworkTask extends AsyncTask<Bitmap, Void, Bitmap> {
        @Override
        protected Bitmap doInBackground(Bitmap... bitmaps) {
            Bitmap bitmap = bitmaps[0];
            if (bitmap == null || mMediaAlbumArtBg == null) {
                return null;
            }
            int width = mMediaAlbumArtBg.getWidth();
            int height = mMediaAlbumArtBg.getHeight();
            return getScaledRoundedBitmap(bitmap, width, height);
        }

        @Override
        protected void onPostExecute(Bitmap result) {
            if (result == null || mMediaAlbumArtBg == null) {
                return;
            }
            if (mAlbumArt == null || mAlbumArt != result) {
                mAlbumArt = result;
                final int mediaFadeLevel =
                        mContext.getResources().getInteger(R.integer.media_player_fade);
                final int fadeFilter = ColorUtils.blendARGB(
                        Color.TRANSPARENT,
                        mNotifManager == null ? Color.BLACK : mNotifManager.getMediaBgColor(),
                        mediaFadeLevel / 100f);
                mMediaAlbumArtBg.setColorFilter(fadeFilter, PorterDuff.Mode.SRC_ATOP);
                mMediaAlbumArtBg.setImageBitmap(mAlbumArt);
            }
        }
    }

    private Bitmap getScaledRoundedBitmap(Bitmap bitmap, int width, int height) {
        if (width <= 0 || height <= 0) {
            return null;
        }
        float radius = mContext.getResources().getDimensionPixelSize(
                R.dimen.qs_controls_slider_corner_radius);
        Bitmap scaledBitmap = Bitmap.createScaledBitmap(bitmap, width, height, true);
        if (scaledBitmap == null) {
            return null;
        }
        Bitmap output = Bitmap.createBitmap(
                scaledBitmap.getWidth(), scaledBitmap.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint();
        paint.setAntiAlias(true);
        paint.setShader(new BitmapShader(scaledBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        RectF rect = new RectF(0, 0, scaledBitmap.getWidth(), scaledBitmap.getHeight());
        canvas.drawRoundRect(rect, radius, radius, paint);
        return output;
    }

    private void performMediaAction(MediaAction action) {
        updateMediaController();
        switch (action) {
            case TOGGLE_PLAYBACK:
                toggleMediaPlaybackState();
                break;
            case PLAY_PREVIOUS:
                dispatchMediaKeyWithWakeLockToMediaSession(KeyEvent.KEYCODE_MEDIA_PREVIOUS);
                break;
            case PLAY_NEXT:
                dispatchMediaKeyWithWakeLockToMediaSession(KeyEvent.KEYCODE_MEDIA_NEXT);
                break;
            default:
                break;
        }
        updateMediaPlaybackState();
    }

    private void toggleMediaPlaybackState() {
        if (isMediaPlaying()) {
            dispatchMediaKeyWithWakeLockToMediaSession(KeyEvent.KEYCODE_MEDIA_PAUSE);
        } else {
            dispatchMediaKeyWithWakeLockToMediaSession(KeyEvent.KEYCODE_MEDIA_PLAY);
        }
        updateMediaController();
    }

    private void dispatchMediaKeyWithWakeLockToMediaSession(final int keycode) {
        if (dispatchTransportKey(keycode)) {
            return;
        }
        final MediaSessionLegacyHelper helper = MediaSessionLegacyHelper.getHelper(mContext);
        if (helper == null) {
            return;
        }
        KeyEvent event = new KeyEvent(
                SystemClock.uptimeMillis(), SystemClock.uptimeMillis(),
                KeyEvent.ACTION_DOWN, keycode, 0);
        helper.sendMediaButtonEvent(event, true);
        event = KeyEvent.changeAction(event, KeyEvent.ACTION_UP);
        helper.sendMediaButtonEvent(event, true);
    }

    private boolean dispatchTransportKey(int keycode) {
        if (!isMediaControllerAvailable()) {
            return false;
        }
        MediaController.TransportControls transportControls = mController.getTransportControls();
        switch (keycode) {
            case KeyEvent.KEYCODE_MEDIA_PLAY:
                transportControls.play();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                transportControls.pause();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (isMediaPlaying()) {
                    transportControls.pause();
                } else {
                    transportControls.play();
                }
                return true;
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                transportControls.skipToNext();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                transportControls.skipToPrevious();
                return true;
            default:
                return false;
        }
    }

    private void showMediaOutputDialog() {
        try {
            String packageName = mActivityLauncherUtils.getActiveMediaPackage();
            if (!packageName.isEmpty()) {
                Intent intent = new Intent();
                intent.setAction("android.settings.panel.action.MEDIA_OUTPUT");
                intent.putExtra("android.provider.extra.PACKAGE_NAME", packageName);
                mActivityStarter.startActivity(intent, true);
            }
        } catch (Exception e) {
            android.util.Log.e("QsWidgetsCardView", "Failed to show media output dialog", e);
        }
    }

    private enum MediaAction {
        TOGGLE_PLAYBACK,
        PLAY_PREVIOUS,
        PLAY_NEXT
    }
}
