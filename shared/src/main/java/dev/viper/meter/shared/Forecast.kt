package dev.viper.meter.shared

import java.util.Locale
import kotlin.math.roundToLong

const val HOUR = 3_600_000L
const val REFRESH_PATH = "/usage/refresh"

data class Sample(val time: Long, val remaining: Int, val reset: Long)

// Use a contiguous series for one account, window and reset. Newest sample first.
fun burnRate(samples: List<Sample>, weekly: Boolean): Double? {
    val last = samples.firstOrNull() ?: return null
    if (last.reset <= last.time || last.remaining !in 0..100) return null
    val horizon = if (weekly) 24 * HOUR else 2 * HOUR
    val minimum = if (weekly) 6 * HOUR else HOUR / 2
    var first = last
    var count = 1
    for (sample in samples.drop(1)) {
        if (sample.reset != last.reset || last.time - sample.time > horizon) break
        if (sample.time >= first.time) continue
        if (sample.remaining !in first.remaining..100) break
        first = sample
        count++
    }
    val elapsed = last.time - first.time
    if (count < 3 || elapsed < minimum) return null
    return (first.remaining - last.remaining).toDouble() * HOUR / elapsed
}

val Reading.weekly get() = label.endsWith("Weekly")

fun Reading.paceText(): String? = hourly?.let {
    val rate = if (weekly) it * 24 else it
    val unit = if (weekly) "day" else "hour"
    String.format(Locale.US, "%.1f%% / %s", rate, unit)
}

fun Reading.depletion(): Long? {
    val rate = hourly ?: return null
    if (rate <= 0 || left == 0 || reset <= fetched) return null
    val hours = left / rate
    if (hours >= (reset - fetched).toDouble() / HOUR) return null
    return fetched + (hours * HOUR).roundToLong()
}

fun Reading.atRisk(now: Long): Boolean {
    val end = depletion() ?: return false
    return now >= fetched && !stale(now) && now < end && reset - end >= if (weekly) 6 * HOUR else HOUR / 4
}

fun duration(ms: Long): String {
    val minutes = (ms.coerceAtLeast(0) + 59999) / 60000
    return when {
        minutes >= 1440 -> "${minutes / 1440}d ${minutes / 60 % 24}h"
        minutes >= 60 -> "${minutes / 60}h ${minutes % 60}m"
        else -> "${minutes}m"
    }
}

fun Reading.outlook(now: Long): String {
    val end = depletion()
    return when {
        expired(now) || stale(now) -> "Refresh for forecast"
        left == 0 -> "Allowance used"
        reset == 0L -> "Reset time unavailable"
        hourly == null -> "Gathering history"
        end == null -> "On track to reset"
        end <= now -> "Refresh for forecast"
        else -> "May run out in " + duration(end - now)
    }
}
