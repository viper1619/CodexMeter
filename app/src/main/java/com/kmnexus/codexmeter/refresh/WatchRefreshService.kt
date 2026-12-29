package com.kmnexus.codexmeter.refresh

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.WearableListenerService
import com.kmnexus.codexmeter.domain.refresh.RefreshTrigger
import dev.viper.meter.shared.REFRESH_PATH
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WatchRefreshService : WearableListenerService() {
    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray> {
        if (path != REFRESH_PATH || request.isNotEmpty()) return Tasks.forResult(byteArrayOf())
        val dependencies = applicationContext as QuotaRefreshDependenciesProvider
        val response = TaskCompletionSource<ByteArray>()
        CoroutineScope(Dispatchers.IO).launch {
            val status = try {
                val accounts = dependencies.activeQuotaRefreshAccounts()
                val results = MultiAccountRefreshRunner(dependencies.refreshCoordinator)
                    .refresh(accounts, RefreshTrigger.Manual)
                val failures = accounts.zip(results).filter { it.second is RefreshResult.Failure }
                when {
                    accounts.isEmpty() -> "Check accounts on phone"
                    failures.isEmpty() -> "Refreshed"
                    failures.size == results.size -> "Refresh failed"
                    else -> "Check " + failures.joinToString { it.first.providerId.value }
                }
            } catch (_: Exception) {
                "Refresh failed"
            }
            response.setResult(status.encodeToByteArray())
        }
        return response.task
    }
}
