package com.kmnexus.codexmeter.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.CodexMeterApp
import com.kmnexus.codexmeter.app.PushStatus
import kotlinx.coroutines.launch

@Composable
internal fun HomeAssistantCard() {
    val app = LocalContext.current.applicationContext as? CodexMeterApp ?: return
    val integration = app.meterFeed.homeAssistant
    val state by integration.status.collectAsState()
    var code by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    SettingsSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Home Assistant", style = MaterialTheme.typography.titleMedium)
            Text(when (state) {
                PushStatus.Off -> "Add CodexMeter in Home Assistant, then paste its pairing code to share quota and forecast data."
                PushStatus.Connecting -> "Sending readings…"
                PushStatus.Connected -> "Latest transfer received by Home Assistant"
                PushStatus.Unreachable -> "Check the pairing code and local network. Retrying automatically."
                PushStatus.PairAgain -> "Disconnect and pair again."
            }, style = MaterialTheme.typography.bodyMedium)
            if (state == PushStatus.Off) {
                OutlinedTextField(value = code, onValueChange = { code = it; invalid = false },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true,
                    modifier = Modifier.fillMaxWidth(), isError = invalid,
                    label = { Text(if (invalid) "Check the address and key" else "Home Assistant pairing code") })
                Button(enabled = code.isNotBlank(), onClick = {
                    scope.launch {
                        invalid = !integration.connect(code)
                        if (!invalid) code = ""
                    }
                }) { Text("Connect") }
            } else {
                OutlinedButton(onClick = integration::disconnect) { Text("Disconnect") }
            }
        }
    }
}
