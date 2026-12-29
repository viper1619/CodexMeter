package com.kmnexus.codexmeter.ui.settings

import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.core.i18n.AppLocaleController
import com.kmnexus.codexmeter.domain.settings.LanguagePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Robolectric SDK 36 currently requires Java 21, while this project is pinned to Java 17.
@Config(sdk = [35])
class SettingsAboutCopyTest {
    @Test
    fun `english about copy avoids mvp and provider-specific emphasis`() {
        val context = AppLocaleController.localizedContext(
            context = RuntimeEnvironment.getApplication(),
            preference = LanguagePreference.English,
        )

        val version = context.getString(R.string.settings_about_version_format, "0.1.0", "MVP")
        val dataSource = context.getString(R.string.settings_about_data_source)
        val privacy = context.getString(R.string.settings_about_privacy)

        assertEquals("CodexMeter 0.1.0", version)
        assertEquals("Quota readings come from provider APIs or the paired PC companion.", dataSource)
        assertEquals(
            "Sign-in credentials stay on the device where you signed in. " +
                "Paired watches and Home Assistant receive quota readings and forecasts.",
            privacy,
        )
        assertFalse(dataSource.contains("OpenAI", ignoreCase = true))
        assertFalse(privacy.contains("token usage", ignoreCase = true))
    }

    @Test
    fun `english about copy exposes github repository link`() {
        val context = AppLocaleController.localizedContext(
            context = RuntimeEnvironment.getApplication(),
            preference = LanguagePreference.English,
        )

        assertEquals("GitHub repository", context.getString(R.string.settings_about_repository_label))
        assertEquals("Open GitHub repository", context.getString(R.string.settings_about_repository_content_description))
    }

    @Test
    fun `simplified chinese about copy avoids mvp and provider-specific emphasis`() {
        val context = AppLocaleController.localizedContext(
            context = RuntimeEnvironment.getApplication(),
            preference = LanguagePreference.SimplifiedChinese,
        )

        val version = context.getString(R.string.settings_about_version_format, "0.1.0", "MVP")
        val dataSource = context.getString(R.string.settings_about_data_source)
        val privacy = context.getString(R.string.settings_about_privacy)

        assertEquals("CodexMeter 0.1.0", version)
        assertEquals("额度数据来自供应商 API 或已配对的电脑端应用。", dataSource)
        assertEquals(
            "登录凭据保存在登录设备本地。已配对的手表和 Home Assistant 会收到额度数据和预测。",
            privacy,
        )
        assertFalse(dataSource.contains("OpenAI", ignoreCase = true))
        assertFalse(privacy.contains("token", ignoreCase = true))
        assertTrue(privacy.contains("本地"))
    }

    @Test
    fun `simplified chinese about copy exposes github repository link`() {
        val context = AppLocaleController.localizedContext(
            context = RuntimeEnvironment.getApplication(),
            preference = LanguagePreference.SimplifiedChinese,
        )

        assertEquals("GitHub 仓库", context.getString(R.string.settings_about_repository_label))
        assertEquals("打开 GitHub 仓库", context.getString(R.string.settings_about_repository_content_description))
    }
}
