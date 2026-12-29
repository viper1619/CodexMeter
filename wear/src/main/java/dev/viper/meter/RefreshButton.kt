package dev.viper.meter

import android.content.Context
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.*
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import dev.viper.meter.shared.REFRESH_PATH
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*

private suspend fun refreshPhone(context: Context): String = withContext(Dispatchers.IO) {
    try {
        val nodes = Tasks.await(Wearable.getNodeClient(context).connectedNodes, 5, TimeUnit.SECONDS)
        val phone = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
            ?: return@withContext "Phone offline"
        val request = Wearable.getMessageClient(context).sendRequest(phone.id, REFRESH_PATH, byteArrayOf())
        Tasks.await(request, 50, TimeUnit.SECONDS).decodeToString().ifBlank { "Check phone app" }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        "Check phone app"
    }
}

@Composable
internal fun RefreshButton(scroll: ScrollState) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    CompactChip(
        onClick = {
            busy = true
            result = ""
            scope.launch {
                result = refreshPhone(context)
                busy = false
            }
        },
        enabled = !busy,
        label = { Text(if (busy) "Refreshing…" else "Refresh", fontSize = 13.sp) },
        colors = ChipDefaults.secondaryChipColors(),
    )
    if (result.isNotEmpty()) {
        Text(result, fontSize = 12.sp, textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 30.dp))
        LaunchedEffect(result) {
            withFrameNanos { }
            scroll.animateScrollTo(scroll.maxValue)
        }
    }
}
