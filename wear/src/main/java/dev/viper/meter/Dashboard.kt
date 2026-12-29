package dev.viper.meter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import com.google.android.gms.wearable.Wearable
import dev.viper.meter.shared.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class Dashboard : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        Wearable.getDataClient(this).dataItems.addOnSuccessListener { items ->
            try { items.forEach { save(it) } } finally { items.release() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val revision by updates.collectAsState()
            val data = remember(revision) { readings() }
            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) {
                while (true) {
                    now = System.currentTimeMillis()
                    delay(15000)
                }
            }
            val groups = data.groupBy { it.provider }.toSortedMap(reverseOrder()).values.toList()
            val pager = rememberPagerState { groups.size + 1 }
            val scope = rememberCoroutineScope()
            HorizontalPager(pager, Modifier.fillMaxSize().background(Color.Black)) { page ->
                val detail = page > 0
                val shown = if (detail) groups.getOrNull(page - 1)?.let { listOf(it) }.orEmpty() else groups
                val scroll = rememberScrollState()
                Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(top = 19.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                    if (groups.isEmpty()) Text("Connect Codex or\nAntigravity in the\nphone app", color = Color.White, textAlign = TextAlign.Center)
                    shown.forEachIndexed { index, rows ->
                        val provider = rows.first().provider
                        val tint = if (provider == "Codex") Color(0xFF69EDC9) else Color(0xFF91B7FF)
                        Column(Modifier.clickable { scope.launch { pager.animateScrollToPage(if (detail) 0 else index + 1) } },
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(provider, fontSize = 13.sp, color = tint, fontWeight = FontWeight.Bold)
                            if (detail) rows.forEach { row ->
                                Gauge(row, tint, now, true)
                                if (row.reset > now) Text("Resets in " + duration(row.reset - now), color = Color.LightGray, fontSize = 12.sp)
                                if (!row.expired(now) && !row.stale(now)) row.paceText()?.let {
                                    Text(it, color = tint, fontSize = 13.sp)
                                }
                                Text(row.outlook(now), color = if (row.atRisk(now)) Color(0xFFFFCE68) else Color.LightGray,
                                    fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 8.dp))
                            } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                rows.take(2).forEach { Gauge(it, tint, now, false) }
                            }
                            val age = now - rows.first().fetched
                            if (detail || rows.first().stale(now)) Text(
                                (if (rows.first().stale(now)) "Stale · " else "") + duration(age) + " ago",
                                fontSize = 11.sp, color = Color.LightGray)
                        }
                    }
                    RefreshButton(scroll)
                }
            }
        }
    }
}

@Composable
private fun Gauge(row: Reading, tint: Color, now: Long, detail: Boolean) {
    val expired = row.expired(now)
    val color = when {
        expired || row.stale(now) -> Color.Gray
        row.left <= 10 -> Color(0xFFFF816E)
        row.left <= 25 -> Color(0xFFFFCE68)
        else -> tint
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(if (detail) 66.dp else 42.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(3.dp)) {
                val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(Color(0xFF252B32), style = stroke)
                if (!expired) drawArc(color, -90f, row.left * 3.6f, false, style = stroke)
            }
            Text(if (expired) "—" else "${row.left}%", color = Color.White, fontSize = if (detail) 17.sp else 12.sp)
        }
        Text(if (expired) "Refresh" else row.label.removePrefix("Gemini "), fontSize = 11.sp, color = Color.LightGray)
    }
}
