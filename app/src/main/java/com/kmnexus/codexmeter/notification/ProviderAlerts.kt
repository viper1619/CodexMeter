package com.kmnexus.codexmeter.notification

import android.app.PendingIntent
import android.content.Context
import androidx.core.content.edit
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.app.readingsFor
import com.kmnexus.codexmeter.data.local.dao.QuotaSnapshotDao
import com.kmnexus.codexmeter.domain.model.QuotaWindowId
import com.kmnexus.codexmeter.domain.quota.CurrentQuotaState
import com.kmnexus.codexmeter.domain.quota.CurrentQuotaStatus
import com.kmnexus.codexmeter.domain.quota.QuotaWindow
import com.kmnexus.codexmeter.domain.quota.WEEK_SECONDS
import dev.viper.meter.shared.Reading
import dev.viper.meter.shared.atRisk
import dev.viper.meter.shared.depletion
import dev.viper.meter.shared.duration
import java.time.Instant

class ProviderAlerts(context: Context, private val history: QuotaSnapshotDao? = null) {
    private val prefs = context.getSharedPreferences("provider_alerts", Context.MODE_PRIVATE)

    fun thresholds(id: String) = AlertThresholds(
        caution = prefs.getInt("$id.caution", CAUTION),
        warning = prefs.getInt("$id.warning", WARNING),
        critical = prefs.getInt("$id.critical", CRITICAL),
    )

    fun save(id: String, values: AlertThresholds) {
        prefs.edit {
            putInt("$id.caution", values.caution)
            putInt("$id.warning", values.warning)
            putInt("$id.critical", requireNotNull(values.critical))
        }
    }

    fun resets(id: String) = prefs.getBoolean("$id.reset", false)
    fun setResets(id: String, enabled: Boolean) = prefs.edit { putBoolean("$id.reset", enabled) }

    fun forecasts(id: String) = prefs.getBoolean("$id.forecast", true)
    fun setForecasts(id: String, enabled: Boolean) = prefs.edit { putBoolean("$id.forecast", enabled) }

    suspend fun checkForecasts(
        state: CurrentQuotaState,
        enabled: Set<QuotaWindowId>,
        sink: NotificationSink,
        now: Instant,
    ) {
        val snapshot = state.freshSnapshot() ?: return
        val provider = snapshot.providerId.value
        if (history == null || !forecasts(provider) || enabled.isEmpty()) return
        val readings = history.readingsFor(snapshot)
        val caution = thresholds(provider).caution
        val nowMs = now.toEpochMilli()
        for (window in enabled) {
            val row = readings[window.value] ?: continue
            if (row.left > caution && row.atRisk(nowMs)) {
                val key = "pace.${snapshot.localAccountId.value}.${window.value}"
                postForecastOnce(key, row, nowMs, sink)
            }
        }
    }

    @Synchronized
    private fun postForecastOnce(key: String, row: Reading, nowMs: Long, sink: NotificationSink) {
        val depletion = row.depletion() ?: return
        if (prefs.getLong(key, 0L) != row.reset) {
            sink.post(ProviderAlertRequests.forecast(key, row, nowMs, depletion))
            prefs.edit { putLong(key, row.reset) }
        }
    }

    @Synchronized
    fun checkResets(state: CurrentQuotaState, enabled: Set<QuotaWindowId>, sink: NotificationSink, now: Instant) {
        val snapshot = state.freshSnapshot() ?: return
        val provider = snapshot.providerId.value
        for (window in snapshot.windows) {
            val key = "${snapshot.localAccountId.value}.${window.windowId.value}"
            val confirmed = recordReset(key, window, snapshot.fetchedAt, now)
            if (confirmed && resets(provider) && window.windowId in enabled) {
                sink.post(ProviderAlertRequests.reset(provider, window, key))
            }
        }
    }

    private fun recordReset(key: String, window: QuotaWindow, fetched: Instant, now: Instant): Boolean {
        val previous = prefs.getLong(key, 0L)
        val end = window.resetAt?.epochSecond ?: return false
        val advanced = window.remainingPercent != null && end > now.epochSecond && end > previous
        if (advanced) prefs.edit { putLong(key, end) }
        return advanced && previous != 0L && previous <= fetched.epochSecond
    }

    private companion object {
        const val CAUTION = 25
        const val WARNING = 10
        const val CRITICAL = 5
    }
}

private fun CurrentQuotaState.freshSnapshot() = snapshot?.takeIf { status == CurrentQuotaStatus.Fresh }

private object ProviderAlertRequests {
    private const val FORECAST_TIMEOUT_MS = 1_800_000L
    private const val RESET_BASE = 60_000
    private const val FORECAST_BASE = 70_000
    private const val ID_RANGE = 10_000
    private const val HOME_REQUEST = 21
    private val homeIntent = NotificationPendingIntentMetadata(
        HOME_REQUEST,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun forecast(key: String, row: Reading, nowMs: Long, depletion: Long): NotificationRequest {
        val until = duration(depletion - nowMs)
        return NotificationRequest(
            notificationId = FORECAST_BASE + Math.floorMod(key.hashCode(), ID_RANGE),
            channelId = NotificationChannels.QUOTA_ALERTS_CHANNEL_ID,
            title = NotificationText(R.string.meter_pace_title, listOf(row.provider, row.label)),
            body = NotificationText(R.string.meter_pace_body, listOf(row.left, until)),
            pendingIntent = homeIntent,
            ongoing = false,
            timeoutAfterMillis = minOf(FORECAST_TIMEOUT_MS, row.reset - nowMs),
        )
    }

    fun reset(provider: String, window: QuotaWindow, key: String): NotificationRequest {
        val name = if (provider == "codex") "Codex" else "Antigravity"
        val period = if (window.limitWindowSeconds == WEEK_SECONDS) "weekly" else "5h"
        return NotificationRequest(
            notificationId = RESET_BASE + Math.floorMod(key.hashCode(), ID_RANGE),
            channelId = NotificationChannels.QUOTA_ALERTS_CHANNEL_ID,
            title = NotificationText(R.string.meter_reset_message, listOf("$name $period")),
            body = NotificationText(R.string.meter_reset_body, listOf("${window.remainingPercent}%")),
            pendingIntent = homeIntent,
            ongoing = false,
        )
    }
}
