package com.kmnexus.codexmeter.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.CodexMeterApp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.app.PushStatus
import com.kmnexus.codexmeter.ui.components.LocalNetworkAccessPrompt
import com.kmnexus.codexmeter.ui.components.rememberLocalNetworkAccess
import kotlinx.coroutines.launch

@Composable
internal fun HomeAssistantCard() {
    val app = LocalContext.current.applicationContext as? CodexMeterApp ?: return
    val integration = app.meterFeed.homeAssistant
    val access = rememberLocalNetworkAccess()
    val state by integration.status.collectAsState()
    val code = remember { TextFieldState() }
    var invalid by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(code.text) { invalid = false }
    SettingsSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.meter_ha_title), style = MaterialTheme.typography.titleMedium)
            val message = when (state) {
                PushStatus.Off -> R.string.meter_ha_setup
                PushStatus.Connecting -> R.string.meter_ha_sending
                PushStatus.Connected -> R.string.meter_ha_received
                PushStatus.Unreachable -> R.string.meter_ha_unreachable
                PushStatus.PairAgain -> R.string.meter_ha_repair
            }
            if (!access.value) {
                LocalNetworkAccessPrompt(access)
                if (state == PushStatus.Off) return@Column
            } else {
                Text(stringResource(message), style = MaterialTheme.typography.bodyMedium)
            }
            if (state == PushStatus.Off) {
                OutlinedSecureTextField(
                    state = code,
                    textObfuscationMode = TextObfuscationMode.Hidden,
                    modifier = Modifier.fillMaxWidth(),
                    isError = invalid,
                    label = {
                        Text(stringResource(if (invalid) R.string.meter_ha_invalid else R.string.meter_ha_code))
                    },
                )
                Button(
                    enabled = code.text.isNotBlank(),
                    onClick = {
                        scope.launch {
                            invalid = !integration.connect(code.text.toString())
                            if (!invalid) code.clearText()
                        }
                    },
                ) { Text(stringResource(R.string.meter_ha_connect)) }
            } else {
                OutlinedButton(onClick = integration::disconnect) {
                    Text(stringResource(R.string.meter_ha_disconnect))
                }
            }
        }
    }
}
