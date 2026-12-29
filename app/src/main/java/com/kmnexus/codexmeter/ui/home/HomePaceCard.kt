package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.CodexMeterApp
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import dev.viper.meter.shared.atRisk
import dev.viper.meter.shared.outlook
import dev.viper.meter.shared.paceText
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.minutes

@Composable
internal fun HomePaceCard(account: LocalAccountId?) {
    val app = LocalContext.current.applicationContext as? CodexMeterApp ?: return
    val accounts by app.meterFeed.accounts.collectAsState()
    val rows = account?.let { accounts?.get(it) }.orEmpty()
    if (rows.isEmpty()) return
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1.minutes)
        }
    }
    HomeSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Usage pace", style = MaterialTheme.typography.titleMedium)
            rows.forEach { row ->
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(row.label, style = MaterialTheme.typography.labelLarge)
                        if (!row.stale(now) && !row.expired(now)) row.paceText()?.let {
                            Text(it, style = MaterialTheme.typography.labelLarge, color = CodexMeterTheme.colors.accent)
                        }
                    }
                    Text(
                        row.outlook(now),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (row.atRisk(now)) {
                            CodexMeterTheme.colors.warning
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}
