/*
     Copyright (C) 2023-2025 the risingOS-Revived Android Project
     Licensed under the Apache License, Version 2.0 (the "License");
     you may not use this file except in compliance with the License.
     You may obtain a copy of the License at
          http://www.apache.org/licenses/LICENSE-2.0
     Unless required by applicable law or agreed to in writing, software
     distributed under the License is distributed on an "AS IS" BASIS,
     WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
     See the License for the specific language governing permissions and
     limitations under the License.
*/
package com.android.systemui.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.DeviceIdleManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.util.Log
import android.widget.Toast
import androidx.annotation.StringRes
import com.android.internal.logging.nano.MetricsProto.MetricsEvent
import com.android.systemui.Dependency
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.settingslib.core.instrumentation.MetricsFeatureProvider
import java.lang.reflect.Method

class ActivityLauncherUtils(private val context: Context) {

    companion object {
        private const val PERSONALIZATIONS_ACTIVITY = "com.android.settings.Settings\$personalizationSettingsLayoutActivity"
        private const val SERVICE_PACKAGE = "org.omnirom.omnijaws"
        private const val TAG = "ActivityLauncherUtils"
        private const val STUDY_HELPER_TUTOR_PACKAGE = "com.bmobile.tutor"
        private const val STUDY_HELPER_SETTINGS_FRAGMENT =
            "com.bmobile.fragments.StudyHelperSettingsFragment"
        private const val SUB_SETTINGS_CLASS = "com.android.settings.SubSettings"
    }

    private val activityStarter: ActivityStarter? = Dependency.get(ActivityStarter::class.java)
    private val packageManager: PackageManager = context.packageManager

    fun getDefaultMusicPlayerPackage(): String {
        return MediaSessionSelector.getDefaultMusicPlayerPackage(context)
    }

    fun getInstalledMusicApp(): String {
        val defaultPackage = getDefaultMusicPlayerPackage()
        if (defaultPackage.isNotEmpty()
                && packageManager.getLaunchIntentForPackage(defaultPackage) != null) {
            return defaultPackage
        }
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_MUSIC)
        }
        val musicApps = packageManager.queryIntentActivities(intent, 0)
        return musicApps.firstOrNull()?.activityInfo?.packageName.orEmpty()
    }

    fun launchAppIfAvailable(launchIntent: Intent, @StringRes appTypeResId: Int) {
        val apps = packageManager.queryIntentActivities(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)
        if (apps.isNotEmpty()) {
            activityStarter?.startActivity(launchIntent, true)
        } else {
            showNoDefaultAppFoundToast(appTypeResId)
        }
    }

    fun launchVoiceAssistant() {
        val dim = context.getSystemService(DeviceIdleManager::class.java)
        dim?.endIdle("voice-search")
        val voiceIntent = Intent(RecognizerIntent.ACTION_VOICE_SEARCH_HANDS_FREE).apply {
            putExtra(RecognizerIntent.EXTRA_SECURE, true)
        }
        activityStarter?.startActivity(voiceIntent, true)
    }

    fun launchCamera() {
        val launchIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        launchAppIfAvailable(launchIntent, R.string.camera)
    }

    fun launchTimer() {
        val launchIntent = Intent(AlarmClock.ACTION_SET_TIMER)
        launchAppIfAvailable(launchIntent, R.string.clock_timer)
    }

    fun launchCalculator() {
        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_CALCULATOR)
        }
        launchAppIfAvailable(launchIntent, R.string.calculator)
    }

    /**
     * Prefer launching a vendor calculator; fallback to generic calculator/GCalc.
     */
    fun launchCalculatorVendor() {
        val preferredPackages = listOf(
            "net.youapps.calculatoryou",
            "com.marktka.calculator",
            "com.oneplus.calculator",
            "com.coloros.calculator",
            "com.oplus.calculator",
            "com.samsung.android.calculator",
            "com.miui.calculator",
            "com.google.android.calculator"
        )
        for (pkg in preferredPackages) {
            val pi = packageManager.getLaunchIntentForPackage(pkg)
            if (pi != null) {
                activityStarter?.startActivity(pi, true)
                return
            }
        }
        // Fallback to category-based resolution
        launchCalculator()
    }

    /** Opens Settings → Study Helper when BMobile Tutor is installed. */
    fun launchStudyHelperPage() {
        if (!isStudyHelperInstalled()) {
            Toast.makeText(
                context,
                context.getString(R.string.study_helper_not_installed),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        val intent =
            Intent(Intent.ACTION_MAIN).apply {
                component = ComponentName("com.android.settings", SUB_SETTINGS_CLASS)
                putExtra(":settings:show_fragment", STUDY_HELPER_SETTINGS_FRAGMENT)
                putExtra(":settings:show_fragment_title", context.getString(R.string.study_helper))
                putExtra(
                    MetricsFeatureProvider.EXTRA_SOURCE_METRICS_CATEGORY,
                    MetricsEvent.CUSTOM_SETTINGS,
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        activityStarter?.startActivity(intent, true)
    }

    fun isStudyHelperInstalled(): Boolean =
        try {
            packageManager.getPackageInfo(STUDY_HELPER_TUTOR_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

    fun launchSettingsComponent(className: String) {
        val intent = if (className == PERSONALIZATIONS_ACTIVITY) {
            Intent(Intent.ACTION_MAIN)
        } else {
            Intent().setComponent(ComponentName("com.android.settings", className))
        }
        activityStarter?.startActivity(intent, true)
    }

    fun launchSoundSettings() {
        val intent = Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)
        activityStarter?.startActivity(intent, true)
    }


    fun launchWallpaperAndStyle() {
        val intent = Intent().apply {
            setClassName("com.android.settings", "com.android.settings.Settings\$WallpaperSettingsActivity")
        }
        activityStarter?.startActivity(intent, true)
    }

    fun launchOnTheGoMode() {
        val intent = Intent().apply {
            setClassName("com.android.settings", "com.android.settings.Settings\$OnTheGoModeActivity")
        }
        activityStarter?.startActivity(intent, true)
    }

    fun launchSecurityAndPrivacySettings() {
        // Open Running Services in Developer Options
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            putExtra(":settings:show_fragment", "com.android.settings.applications.RunningServices")
            putExtra(":settings:show_fragment_title", "Running services")
        }
        activityStarter?.startActivity(intent, true)
    }

    fun launchWeatherApp() {
        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
            setClassName(SERVICE_PACKAGE, "$SERVICE_PACKAGE.WeatherActivity")
        }
        launchAppIfAvailable(launchIntent, R.string.omnijaws_weather)
    }

    fun launchWalletApp() {
        val launchIntent = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.walletnfcrel")?.apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        if (launchIntent != null) {
            launchAppIfAvailable(launchIntent, R.string.google_wallet)
        } else {
            showNoDefaultAppFoundToast(R.string.google_wallet)
        }
    }

    fun launchMediaPlayerApp(packageName: String) {
        launchMediaPlayerForPackage(packageName)
    }

    fun launchMediaPlayerApp() {
        launchMediaPlayerForPackage(getActiveMediaPackage())
    }

    private fun launchMediaPlayerForPackage(primaryPackage: String) {
        val candidates =
            listOf(
                    primaryPackage,
                    MediaSessionSelector.getDefaultMusicPlayerPackage(context),
                    getInstalledMusicApp(),
                )
                .filter { it.isNotEmpty() }
                .distinct()
        for (pkg in candidates) {
            val launchIntent = packageManager.getLaunchIntentForPackage(pkg) ?: continue
            activityStarter?.startActivity(launchIntent, true)
            return
        }
    }

    fun launchCustomApp(packageName: String) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        launchIntent?.let {
            activityStarter?.startActivity(it, true)
        }
    }

    fun getActiveMediaPackage(): String {
        val activeVolumeApp = getActiveVolumeApp()
        if (activeVolumeApp.isNotEmpty()) {
            return activeVolumeApp
        }
        val preferredPackage = MediaSessionSelector.getPreferredPackage(context)
        if (preferredPackage.isNotEmpty()
                && packageManager.getLaunchIntentForPackage(preferredPackage) != null) {
            return preferredPackage
        }
        return getInstalledMusicApp()
    }

    fun startSettingsActivity() {
        val settingsIntent = Intent(android.provider.Settings.ACTION_SETTINGS)
        activityStarter?.startActivity(settingsIntent, true)
    }

    fun startIntent(intent: Intent) {
        activityStarter?.startActivity(intent, true)
    }

    fun launchQrScanner() {
        try {
            val qrScannerComponent = context.resources.getString(
                com.android.internal.R.string.config_defaultQrCodeComponent
            )
            val intent = if (qrScannerComponent.isNotEmpty()) {
                Intent().apply {
                    component = ComponentName.unflattenFromString(qrScannerComponent)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent().apply {
                    component = ComponentName(
                        "com.google.android.googlequicksearchbox",
                        "com.google.android.apps.search.lens.LensActivity"
                    )
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            startIntent(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to launch QR Scanner", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showNoDefaultAppFoundToast(@StringRes appTypeResId: Int) {
        Toast.makeText(context, context.getString(appTypeResId) + " not found", Toast.LENGTH_SHORT).show()
    }

    private fun getActiveVolumeApp(): String {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val appVolumes = getAppVolumes(audioManager)
        for (av in appVolumes) {
            try {
                val isActiveMethod = av.javaClass.getMethod("isActive")
                val isActive = isActiveMethod.invoke(av) as Boolean
                if (isActive) {
                    val packageNameField = av.javaClass.getField("packageName")
                    return packageNameField.get(av) as String
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error accessing AppVolume methods", e)
            }
        }
        return ""
    }

    private fun getAppVolumes(audioManager: AudioManager): List<Any> {
        try {
            val method = AudioManager::class.java.getDeclaredMethod("listAppVolumes")
            method.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            return method.invoke(audioManager) as List<Any>
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get app volumes", e)
            return emptyList()
        }
    }
}
