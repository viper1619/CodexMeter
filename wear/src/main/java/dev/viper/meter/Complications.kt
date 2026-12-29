package dev.viper.meter

import android.app.PendingIntent
import android.content.Intent
import androidx.wear.watchface.complications.data.*
import androidx.wear.watchface.complications.datasource.*
import dev.viper.meter.shared.Reading
import dev.viper.meter.shared.duration

class FiveHour : MeterSource("Codex", "5h")
class Weekly : MeterSource("Codex", "Weekly")
class GeminiShort : MeterSource("Antigravity", "Gemini 5h")
class GeminiWeek : MeterSource("Antigravity", "Gemini Weekly")
class Flash : MeterSource("Antigravity", "Flash 5h")
class Pro : MeterSource("Antigravity", "Pro 5h")
class Reset : MeterSource("", "Reset")

abstract class MeterSource(private val provider: String, private val label: String) : ComplicationDataSourceService() {
    private fun plain(value: String) = PlainComplicationText.Builder(value).build()

    override fun onComplicationRequest(request: ComplicationRequest, listener: ComplicationRequestListener) {
        val now = System.currentTimeMillis()
        val live = readings().filterNot { it.expired(now) || it.stale(now) }
        val row = if (provider.isEmpty()) live.filter { it.reset > now }.minByOrNull { it.reset }
            else live.firstOrNull { it.provider == provider && it.label == label }
        listener.onComplicationData(row?.let { build(request.complicationType, it, now) } ?: NoDataComplicationData())
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData =
        build(type, Reading(provider, label, 72, 3600000, 0), 0)

    private fun build(type: ComplicationType, row: Reading, now: Long): ComplicationData {
        val tap = PendingIntent.getActivity(this, 0, Intent(this, Dashboard::class.java), PendingIntent.FLAG_IMMUTABLE)
        val text = plain(if (provider.isEmpty()) duration(row.reset - now).replace(" ", "") else "${row.left}%")
        val description = plain("${row.provider} ${row.label} ${row.left}% left")
        val until = minOf(row.fetched + 1800000, row.reset.takeIf { it > 0 } ?: Long.MAX_VALUE)
        val range = if (now == 0L) TimeRange.ALWAYS else TimeRange.before(java.time.Instant.ofEpochMilli(until))
        return if (type == ComplicationType.RANGED_VALUE) {
            RangedValueComplicationData.Builder(row.left.toFloat(), 0f, 100f, description)
                .setText(text).setTapAction(tap).setValidTimeRange(range).build()
        } else {
            ShortTextComplicationData.Builder(text, description).setTapAction(tap).setValidTimeRange(range).build()
        }
    }
}
