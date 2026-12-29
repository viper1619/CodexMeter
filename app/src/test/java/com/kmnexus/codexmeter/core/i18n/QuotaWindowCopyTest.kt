package com.kmnexus.codexmeter.core.i18n

import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.settings.LanguagePreference
import com.kmnexus.codexmeter.ui.quota.quotaWindowLabelRes
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Robolectric SDK 36 currently requires Java 21, while this project is pinned to Java 17.
@Config(sdk = [35])
class QuotaWindowCopyTest {
    @Test
    fun `english quota window labels include quota consistently`() {
        val context = AppLocaleController.localizedContext(
            context = RuntimeEnvironment.getApplication(),
            preference = LanguagePreference.English,
        )

        assertEquals("5h quota", context.getString(quotaWindowLabelRes("five_hour", 5 * 60 * 60)))
        assertEquals("7-day quota", context.getString(quotaWindowLabelRes("weekly", 7 * 24 * 60 * 60)))
        assertEquals("5h quota", context.getString(R.string.account_quota_five_hour_label))
        assertEquals("7-day quota", context.getString(R.string.account_quota_weekly_label))
        assertEquals("5h quota", context.getString(R.string.settings_primary_window_five_hour))
        assertEquals("7-day quota", context.getString(R.string.settings_primary_window_weekly))
    }

    @Test
    fun `simplified chinese quota window labels include quota consistently`() {
        val context = AppLocaleController.localizedContext(
            context = RuntimeEnvironment.getApplication(),
            preference = LanguagePreference.SimplifiedChinese,
        )

        assertEquals("5小时额度", context.getString(quotaWindowLabelRes("five_hour", 5 * 60 * 60)))
        assertEquals("7天额度", context.getString(quotaWindowLabelRes("weekly", 7 * 24 * 60 * 60)))
        assertEquals("5小时额度", context.getString(R.string.account_quota_five_hour_label))
        assertEquals("7天额度", context.getString(R.string.account_quota_weekly_label))
        assertEquals("5小时额度", context.getString(R.string.settings_primary_window_five_hour))
        assertEquals("7天额度", context.getString(R.string.settings_primary_window_weekly))
    }
}
