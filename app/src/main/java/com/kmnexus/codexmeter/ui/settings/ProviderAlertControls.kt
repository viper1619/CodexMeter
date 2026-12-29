package com.kmnexus.codexmeter.ui.settings

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.notification.AlertThresholds
import com.kmnexus.codexmeter.notification.ProviderAlerts
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme

private const val MAX_PERCENT = 100f

@Composable
internal fun ProviderAlertControls() {
    val context = LocalContext.current
    val alerts = remember(context) { ProviderAlerts(context) }
    for (name in listOf("Codex", "Antigravity")) {
        val id = name.lowercase()
        var values by remember(id) { mutableStateOf(alerts.thresholds(id)) }
        var resets by remember(id) { mutableStateOf(alerts.resets(id)) }
        fun update(next: AlertThresholds) {
            values = next
            alerts.save(id, next)
        }
        val critical = requireNotNull(values.critical)
        Text(name)
        ThresholdSlider(R.string.settings_threshold_caution, values.caution,
            (values.warning + 2f)..MAX_PERCENT, CodexMeterTheme.colors.warning) { update(values.copy(caution = it)) }
        ThresholdSlider(R.string.settings_threshold_warning, values.warning,
            (critical + 2f)..(values.caution - 2f), CodexMeterTheme.colors.danger) { update(values.copy(warning = it)) }
        ThresholdSlider(R.string.meter_critical, critical,
            1f..(values.warning - 2f), CodexMeterTheme.colors.danger) { update(values.copy(critical = it)) }
        var forecasts by remember(id) { mutableStateOf(alerts.forecasts(id)) }
        SwitchRow(R.string.meter_smart_title, R.string.meter_smart_description, forecasts, {
            forecasts = it
            alerts.setForecasts(id, it)
        })
        SwitchRow(R.string.meter_reset_title, R.string.meter_reset_description, resets, {
            resets = it
            alerts.setResets(id, it)
        })
    }
}
