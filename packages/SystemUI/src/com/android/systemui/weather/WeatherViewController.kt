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

package com.android.systemui.weather

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.text.TextUtils
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.android.internal.util.android.OmniJawsClient
import com.android.internal.util.android.OmniJawsClient.WeatherInfo
import com.android.systemui.res.R

/**
 * Centralizes OmniJaws observation and lockscreen weather secure-setting toggles for Willow.
 */
class WeatherViewController(
    private val context: Context,
    private val weatherIcon: ImageView?,
    private val weatherText: TextView?,
) : OmniJawsClient.OmniJawsObserver {

    private val client: OmniJawsClient = OmniJawsClient.get()
    private val handler = Handler(Looper.getMainLooper())

    private val settingsObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            applySettings()
        }
    }

    fun attach() {
        WEATHER_SETTING_KEYS.forEach { key ->
            context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(key),
                false,
                settingsObserver,
                UserHandle.USER_ALL,
            )
        }
        applySettings()
    }

    fun detach() {
        context.contentResolver.unregisterContentObserver(settingsObserver)
        client.removeObserver(context, this)
    }

    private fun applySettings() {
        val settings = readWeatherSettings()
        if (!settings.weatherEnabled) {
            hideViews()
            client.removeObserver(context, this)
            return
        }
        client.addObserver(context, this)
        updateWeather(settings)
    }

    override fun weatherUpdated() {
        updateWeather(readWeatherSettings())
    }

    override fun weatherError(errorReason: Int) {
        if (errorReason == OmniJawsClient.EXTRA_ERROR_DISABLED) {
            hideViews()
        }
    }

    private fun updateWeather(settings: WeatherSettings) {
        if (!settings.weatherEnabled) {
            hideViews()
            return
        }
        try {
            if (!client.isOmniJawsEnabled(context)) {
                hideViews()
                return
            }
            client.queryWeather(context)
            val info: WeatherInfo? = client.getWeatherInfo()
            if (info == null) {
                hideViews()
                return
            }

            weatherIcon?.let { icon ->
                val drawable = client.getWeatherConditionImage(context, info.conditionCode)
                if (drawable == null) {
                    icon.visibility = View.GONE
                } else {
                    icon.setImageDrawable(drawable)
                    icon.visibility = View.VISIBLE
                }
            }

            weatherText?.let { text ->
                val weatherLine = buildWeatherText(info, settings)
                if (TextUtils.isEmpty(weatherLine)) {
                    text.visibility = View.GONE
                } else {
                    text.text = weatherLine
                    text.isSelected = true
                    text.visibility = View.VISIBLE
                }
            }
        } catch (_: Exception) {
            hideViews()
        }
    }

    private fun hideViews() {
        weatherIcon?.visibility = View.GONE
        weatherText?.visibility = View.GONE
    }

    private fun buildWeatherText(info: WeatherInfo, settings: WeatherSettings): String {
        val units = info.tempUnits ?: ""
        val temp = info.temp ?: ""
        if (TextUtils.isEmpty(temp)) {
            return ""
        }

        val conditionText = getConditionText(info.condition ?: "")
        val locationText = if (settings.showWeatherLocation && !TextUtils.isEmpty(info.city)) {
            " • ${info.city}"
        } else {
            ""
        }
        val conditionDisplay = if (settings.showWeatherText && !TextUtils.isEmpty(conditionText)) {
            " • $conditionText"
        } else {
            ""
        }
        val windDisplay = if (settings.showWindInfo
            && !TextUtils.isEmpty(info.windSpeed)
            && !TextUtils.isEmpty(info.windUnits)
        ) {
            val pinWheel = info.pinWheel ?: ""
            " • ${info.windSpeed} ${info.windUnits} $pinWheel"
        } else {
            ""
        }
        val humidityDisplay = if (settings.showHumidityInfo && !TextUtils.isEmpty(info.humidity)) {
            " • ${info.humidity}"
        } else {
            ""
        }

        return "$temp$units$locationText$conditionDisplay$windDisplay$humidityDisplay"
    }

    private fun getConditionText(condition: String): String {
        if (TextUtils.isEmpty(condition)) {
            return ""
        }
        val locale = context.resources.configuration.locales[0]
        val isEnglish = locale.language.startsWith("en", ignoreCase = true)
        val lower = condition.lowercase()
        if (!isEnglish) {
            for ((key, value) in WEATHER_CONDITIONS) {
                if (lower.contains(key)) {
                    return context.resources.getString(value)
                }
            }
        }
        return condition.split(" ").joinToString(" ") { word ->
            word.replaceFirstChar { char -> char.uppercaseChar() }
        }
    }

    private fun readWeatherSettings(): WeatherSettings {
        return WeatherSettings(
            weatherEnabled = getSecureSetting(
                Settings.Secure.LOCK_SCREEN_WEATHER_ENABLED,
                defaultValue = 1,
            ),
            showWeatherLocation = getSecureSetting(
                Settings.Secure.LOCK_SCREEN_WEATHER_LOCATION,
                defaultValue = 1,
            ),
            showWeatherText = getSecureSetting(
                Settings.Secure.LOCK_SCREEN_WEATHER_TEXT,
                defaultValue = 1,
            ),
            showWindInfo = getSecureSetting(
                Settings.Secure.LOCK_SCREEN_WEATHER_WIND_INFO,
                defaultValue = 0,
            ),
            showHumidityInfo = getSecureSetting(
                Settings.Secure.LOCK_SCREEN_WEATHER_HUMIDITY_INFO,
                defaultValue = 0,
            ),
        )
    }

    private fun getSecureSetting(setting: String, defaultValue: Int): Boolean {
        return Settings.Secure.getIntForUser(
            context.contentResolver,
            setting,
            defaultValue,
            UserHandle.USER_CURRENT,
        ) != 0
    }

    private data class WeatherSettings(
        val weatherEnabled: Boolean,
        val showWeatherLocation: Boolean,
        val showWeatherText: Boolean,
        val showWindInfo: Boolean,
        val showHumidityInfo: Boolean,
    )

    companion object {
        private val WEATHER_SETTING_KEYS = listOf(
            Settings.Secure.LOCK_SCREEN_WEATHER_ENABLED,
            Settings.Secure.LOCK_SCREEN_WEATHER_LOCATION,
            Settings.Secure.LOCK_SCREEN_WEATHER_TEXT,
            Settings.Secure.LOCK_SCREEN_WEATHER_WIND_INFO,
            Settings.Secure.LOCK_SCREEN_WEATHER_HUMIDITY_INFO,
        )

        private val WEATHER_CONDITIONS = mapOf(
            "clouds" to R.string.weather_condition_clouds,
            "rain" to R.string.weather_condition_rain,
            "clear" to R.string.weather_condition_clear,
            "storm" to R.string.weather_condition_storm,
            "snow" to R.string.weather_condition_snow,
            "wind" to R.string.weather_condition_wind,
            "mist" to R.string.weather_condition_mist,
        )
    }
}
