package dev.viper.meter

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.edit
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.*
import dev.viper.meter.shared.*
import kotlinx.coroutines.flow.MutableStateFlow

val updates = MutableStateFlow(0)

fun Context.readings() = getSharedPreferences("meter", 0).getString(PAYLOAD, "").orEmpty()
    .lines().mapNotNull(Reading::decode)

fun Context.save(item: DataItem) {
    if (item.uri.path != PATH) return
    val map = DataMapItem.fromDataItem(item).dataMap
    val payload = map.getString(FORECAST_PAYLOAD) ?: map.getString(PAYLOAD) ?: return
    val prefs = getSharedPreferences("meter", 0)
    if (prefs.getString(PAYLOAD, null) == payload) return
    prefs.edit { putString(PAYLOAD, payload) }
    updates.value++
    TileService.getUpdater(this).requestUpdate(MeterTile::class.java)
    val labels = readings().map { it.label }.toSet()
    val sources = mapOf(FiveHour::class.java to "5h", Weekly::class.java to "Weekly",
        GeminiShort::class.java to "Gemini 5h", GeminiWeek::class.java to "Gemini Weekly",
        Pro::class.java to "Pro 5h", Flash::class.java to "Flash 5h", Reset::class.java to null)
    sources.forEach { (service, label) ->
        val component = ComponentName(this, service)
        val enabled = if (label == null) readings().any { it.reset > 0 } else label in labels
        val state = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        if (packageManager.getComponentEnabledSetting(component) != state) {
            packageManager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
        }
        if (enabled) ComplicationDataSourceUpdateRequester.create(this, component).requestUpdateAll()
    }
}

class Sync : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        events.filter { it.type == DataEvent.TYPE_CHANGED }.forEach { save(it.dataItem) }
    }
}
