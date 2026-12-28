package com.kmnexus.codexmeter.app

import android.content.Context
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.kmnexus.codexmeter.data.local.db.CodexMeterDatabase
import com.kmnexus.codexmeter.data.repository.toDomain
import dev.viper.meter.shared.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.onEach
import com.google.android.gms.tasks.Tasks

internal fun syncWatch(context: Context, database: CodexMeterDatabase) {
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        database.quotaSnapshotDao().watchAccounts().onEach { accounts ->
            val readings = accounts.map { it.toDomain() }.sortedByDescending { it.fetchedAt }
                .distinctBy { it.providerId }.flatMap { snapshot ->
                    val codex = snapshot.providerId.value == "codex"
                    snapshot.windows.mapNotNull { window ->
                        val id = window.windowId.value
                        val label = when {
                            id == "five_hour" -> "5h"
                            id == "weekly" -> "Weekly"
                            id.startsWith("antigravity_") -> {
                                val period = if ("weekly" in id) "Weekly" else "5h"
                                "${window.subLabel ?: "Gemini"} $period"
                            }
                            else -> return@mapNotNull null
                        }
                        Reading(if (codex) "Codex" else "Antigravity", label,
                            window.remainingPercent ?: return@mapNotNull null,
                            window.resetAt?.toEpochMilli() ?: 0, snapshot.fetchedAt.toEpochMilli())
                    }
                }.sortedBy { it.provider + it.label }
            val request = PutDataMapRequest.create(PATH)
            request.dataMap.putString(PAYLOAD, readings.joinToString("\n") { it.encode() })
            Tasks.await(Wearable.getDataClient(context).putDataItem(request.asPutDataRequest().setUrgent()),
                30, java.util.concurrent.TimeUnit.SECONDS)
        }.retryWhen { error, attempt ->
            if (error !is Exception || attempt >= 3) return@retryWhen false
            delay(60000)
            true
        }.collect {}
    }
}
