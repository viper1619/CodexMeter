package com.kmnexus.codexmeter.ui.settings

import android.content.Intent
import android.provider.Settings

internal object SettingsBatteryOptimizationTarget {
    fun settingsIntent(): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}
