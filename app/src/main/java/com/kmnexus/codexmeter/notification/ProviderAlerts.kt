package com.kmnexus.codexmeter.notification

import android.app.PendingIntent
import android.content.Context
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.model.QuotaWindowId
import com.kmnexus.codexmeter.domain.quota.CurrentQuotaState
import com.kmnexus.codexmeter.domain.quota.CurrentQuotaStatus
import java.time.Instant

class ProviderAlerts(context: Context) {
    private val prefs = context.getSharedPreferences("provider_alerts", Context.MODE_PRIVATE)

    fun thresholds(id: String) = AlertThresholds(
        caution = prefs.getInt("$id.caution", 25),
        warning = prefs.getInt("$id.warning", 10),
        critical = prefs.getInt("$id.critical", 5),
    )

    fun save(id: String, values: AlertThresholds) {
        prefs.edit().putInt("$id.caution", values.caution).putInt("$id.warning", values.warning)
            .putInt("$id.critical", requireNotNull(values.critical)).apply()
    }

    fun resets(id: String) = prefs.getBoolean("$id.reset", false)
    fun setResets(id: String, enabled: Boolean) = prefs.edit().putBoolean("$id.reset", enabled).apply()

    @Synchronized
    fun checkResets(state: CurrentQuotaState, enabled: Set<QuotaWindowId>, sink: NotificationSink, now: Instant) {
        val snapshot = state.snapshot ?: return
        if (state.status != CurrentQuotaStatus.Fresh) return
        val id = snapshot.providerId.value
        for (window in snapshot.windows) {
            val end = window.resetAt?.epochSecond ?: continue
            val remaining = window.remainingPercent ?: continue
            val key = "${snapshot.localAccountId.value}.${window.windowId.value}"
            val previous = prefs.getLong(key, 0)
            if (end <= now.epochSecond || end <= previous) continue
            prefs.edit().putLong(key, end).apply()
            if (!resets(id) || previous == 0L || previous > snapshot.fetchedAt.epochSecond || window.windowId !in enabled) continue
            val name = if (id == "codex") "Codex" else "Antigravity"
            val period = if (window.limitWindowSeconds == 604800) "weekly" else "5h"
            sink.post(NotificationRequest(
                notificationId = 60000 + Math.floorMod(key.hashCode(), 10000),
                channelId = NotificationChannels.QUOTA_ALERTS_CHANNEL_ID,
                title = NotificationText(R.string.meter_reset_message, listOf("$name $period")),
                body = NotificationText(R.string.meter_reset_body, listOf("$remaining%")),
                pendingIntent = NotificationPendingIntentMetadata(21, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
                ongoing = false,
            ))
        }
    }
}
