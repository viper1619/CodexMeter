package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.CodexMeterApp
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import dev.viper.meter.shared.*
import kotlinx.coroutines.delay

@Composable
internal fun HomePaceCard(account: LocalAccountId?) {
    val app = LocalContext.current.applicationContext as? CodexMeterApp ?: return
    val accounts by app.meterFeed.accounts.collectAsState()
    val rows = accounts?.get(account ?: return).orEmpty()
    if (rows.isEmpty()) return
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(60000)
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
                    Text(row.outlook(now), style = MaterialTheme.typography.bodySmall,
                        color = if (row.atRisk(now)) CodexMeterTheme.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
