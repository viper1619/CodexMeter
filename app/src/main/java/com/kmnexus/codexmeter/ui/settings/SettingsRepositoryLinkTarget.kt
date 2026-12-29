package com.kmnexus.codexmeter.ui.settings

import android.content.Intent
import androidx.core.net.toUri

internal object SettingsRepositoryLinkTarget {
    private const val REPOSITORY_URL = "https://github.com/viper1619/CodexMeter"

    fun openIntent(): Intent = Intent(Intent.ACTION_VIEW, REPOSITORY_URL.toUri())
}
