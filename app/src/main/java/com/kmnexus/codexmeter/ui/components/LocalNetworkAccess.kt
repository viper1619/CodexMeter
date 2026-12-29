package com.kmnexus.codexmeter.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kmnexus.codexmeter.R

internal fun Context.hasLocalNetworkAccess(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN ||
        checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

@Composable
internal fun rememberLocalNetworkAccess(): MutableState<Boolean> {
    val context = LocalContext.current
    val access = remember(context) { mutableStateOf(context.hasLocalNetworkAccess()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        access.value = context.hasLocalNetworkAccess()
    }
    return access
}

@Composable
internal fun LocalNetworkAccessPrompt(access: MutableState<Boolean>) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN || access.value) return
    val context = LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        access.value = granted
        denied = !granted
    }
    Column {
        Text(stringResource(if (denied) R.string.meter_lan_denied else R.string.meter_lan_reason))
        OutlinedButton(onClick = {
            if (denied) {
                val uri = "package:${context.packageName}".toUri()
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
            } else {
                permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            }
        }) {
            Text(stringResource(if (denied) R.string.meter_lan_settings else R.string.meter_lan_allow))
        }
    }
}
