package com.kmnexus.codexmeter.app

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.kmnexus.codexmeter.data.local.dao.QuotaSnapshotDao
import com.kmnexus.codexmeter.data.repository.toDomain
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshot
import com.kmnexus.codexmeter.domain.quota.QuotaWindow
import dev.viper.meter.shared.FORECAST_PAYLOAD
import dev.viper.meter.shared.HOUR
import dev.viper.meter.shared.PATH
import dev.viper.meter.shared.PAYLOAD
import dev.viper.meter.shared.Reading
import dev.viper.meter.shared.Sample
import dev.viper.meter.shared.burnRate
import dev.viper.meter.shared.weekly
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn

private const val HISTORY_MS = 24 * HOUR
private const val HISTORY_RETRY_MS = 60_000L
private const val WATCH_TIMEOUT_SECONDS = 30L
private const val WATCH_RETRY_MS = 300_000L

internal suspend fun QuotaSnapshotDao.readingsFor(snapshot: QuotaSnapshot): Map<String, Reading> {
    val fetched = snapshot.fetchedAt.toEpochMilli()
    val history = listForAccountSince(snapshot.providerId.value, snapshot.localAccountId.value, fetched - HISTORY_MS)
        .asReversed().filter { it.fetchedAt < fetched }.map { it.toDomain() }
    val provider = if (snapshot.providerId.value == "codex") "Codex" else "Antigravity"
    return buildMap {
        for (window in snapshot.windows) {
            val row = window.reading(provider, fetched) ?: continue
            val samples = window.samples(row, history)
            put(window.windowId.value, row.copy(hourly = burnRate(samples, row.weekly)))
        }
    }
}

private fun QuotaWindow.reading(provider: String, fetched: Long): Reading? {
    val id = windowId.value
    val label = when {
        id == "five_hour" -> "5h"
        id == "weekly" -> "Weekly"
        id.startsWith("antigravity_") -> {
            val period = if ("weekly" in id) "Weekly" else "5h"
            "${subLabel ?: "Gemini"} $period"
        }
        else -> null
    }
    val left = remainingPercent
    return if (availability.isPresentable && label != null && left != null) {
        Reading(provider, label, left, resetAt?.toEpochMilli() ?: 0, fetched)
    } else {
        null
    }
}

private fun QuotaWindow.samples(row: Reading, history: List<QuotaSnapshot>): List<Sample> = buildList {
    add(Sample(row.fetched, row.left, row.reset))
    for (previous in history) {
        val prior = previous.windows.find { it.windowId == windowId }
        val left = prior?.takeIf { it.resetAt == resetAt && it.availability.isPresentable }
            ?.remainingPercent ?: break
        add(Sample(previous.fetchedAt.toEpochMilli(), left, row.reset))
    }
}

class MeterFeed(context: Context, dao: QuotaSnapshotDao) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val accounts = dao.watchAccounts().map { entities ->
        entities.sortedByDescending { it.fetchedAt }.associate { entity ->
            val snapshot = entity.toDomain()
            snapshot.localAccountId to dao.readingsFor(snapshot).values.toList()
        }
    }.retryWhen { _, _ ->
        delay(HISTORY_RETRY_MS)
        true
    }.stateIn(scope, SharingStarted.Eagerly, null)

    val latest = accounts.filterNotNull().map { all ->
        all.values.filter { it.isNotEmpty() }.sortedByDescending { it.first().fetched }
            .distinctBy { it.first().provider }.flatten().sortedBy { it.provider + it.label }
    }.distinctUntilChanged()

    val homeAssistant = HomeAssistant(context, scope, latest)

    init {
        scope.launch {
            latest.collectLatest { readings ->
                val request = PutDataMapRequest.create(PATH)
                request.dataMap.putString(PAYLOAD, readings.joinToString("\n") { it.encode() })
                request.dataMap.putString(FORECAST_PAYLOAD, readings.joinToString("\n") { it.withRate() })
                while (isActive) {
                    try {
                        Tasks.await(Wearable.getDataClient(context).putDataItem(request.asPutDataRequest().setUrgent()),
                            WATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                        break
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        delay(WATCH_RETRY_MS)
                    }
                }
            }
        }
    }
}
