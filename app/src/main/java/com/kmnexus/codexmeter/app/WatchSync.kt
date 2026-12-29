package com.kmnexus.codexmeter.app

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.kmnexus.codexmeter.data.local.dao.QuotaSnapshotDao
import com.kmnexus.codexmeter.data.repository.toDomain
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshot
import dev.viper.meter.shared.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal suspend fun QuotaSnapshotDao.readingsFor(snapshot: QuotaSnapshot): Map<String, Reading> {
    val fetched = snapshot.fetchedAt.toEpochMilli()
    val history = listForAccountSince(snapshot.providerId.value, snapshot.localAccountId.value, fetched - 24 * HOUR)
        .asReversed().filter { it.fetchedAt < fetched }.map { it.toDomain() }
    val provider = if (snapshot.providerId.value == "codex") "Codex" else "Antigravity"
    return buildMap {
        for (window in snapshot.windows) {
            val id = window.windowId.value
            val label = when {
                id == "five_hour" -> "5h"
                id == "weekly" -> "Weekly"
                id.startsWith("antigravity_") -> {
                    val period = if ("weekly" in id) "Weekly" else "5h"
                    "${window.subLabel ?: "Gemini"} $period"
                }
                else -> continue
            }
            if (!window.availability.isPresentable) continue
            val row = Reading(provider, label, window.remainingPercent ?: continue, window.resetAt?.toEpochMilli() ?: 0, fetched)
            val samples = mutableListOf(Sample(fetched, row.left, row.reset))
            for (previous in history) {
                val prior = previous.windows.find { it.windowId == window.windowId } ?: break
                if (prior.resetAt != window.resetAt || !prior.availability.isPresentable) break
                samples.add(Sample(previous.fetchedAt.toEpochMilli(), prior.remainingPercent ?: break, row.reset))
            }
            put(id, row.copy(hourly = burnRate(samples, row.weekly)))
        }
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
        delay(60000)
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
                            30, TimeUnit.SECONDS)
                        break
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        delay(300000)
                    }
                }
            }
        }
    }
}
