package com.kmnexus.codexmeter.app

import androidx.room.Room
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.runner.RunWith
import com.kmnexus.codexmeter.data.local.db.CodexMeterDatabase
import com.kmnexus.codexmeter.data.repository.toEntity
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.model.QuotaWindowId
import com.kmnexus.codexmeter.domain.model.SnapshotId
import com.kmnexus.codexmeter.domain.quota.CurrentQuotaStateFactory
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshot
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshotSource
import com.kmnexus.codexmeter.domain.quota.QuotaWindow
import com.kmnexus.codexmeter.domain.quota.QuotaWindowAvailability
import com.kmnexus.codexmeter.notification.NotificationRequest
import com.kmnexus.codexmeter.notification.NotificationSink
import com.kmnexus.codexmeter.notification.ProviderAlerts
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.temporal.ChronoUnit.HOURS
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35])
class ForecastAlertTest {
    @Test fun resetAlertsTrackDisabledWindowsAndOnlyPostAfterTheDeadlineOnce() {
        val context = RuntimeEnvironment.getApplication()
        val alerts = ProviderAlerts(context)
        val requests = mutableListOf<NotificationRequest>()
        val sink = NotificationSink { requests.add(it) }
        val now = Instant.parse("2026-07-01T12:00:00Z")
        val weekly = QuotaWindowId("weekly")
        val account = ProviderAccount.createNew(
            LocalAccountId(UUID.randomUUID().toString()), ProviderId("codex"), null, "Test", now,
        )
        fun observe(hour: Long, deadline: Long, enabled: Boolean = true) {
            val at = now.plus(hour, HOURS)
            val window = QuotaWindow(
                weekly, "weekly", 5, now.plus(deadline, HOURS), 604800, true, QuotaWindowAvailability.Available,
            )
            val snapshot = QuotaSnapshot(
                SnapshotId(at.toString()), account.providerId, account.localAccountId, null, at,
                QuotaSnapshotSource.ManualRefresh, null, listOf(window), null, null,
            )
            val state = CurrentQuotaStateFactory().create(account, snapshot, null, at)
            alerts.checkResets(state, if (enabled) setOf(weekly) else emptySet(), sink, at)
        }
        alerts.setResets("codex", true)
        observe(0, 168)
        observe(1, 169)
        observe(169, 337, enabled = false)
        observe(170, 337)
        assertEquals(0, requests.size)
        observe(337, 505)
        observe(338, 505)
        assertEquals(listOf("Codex weekly"), requests.single().title.formatArgs)
        assertEquals(listOf("95%"), requests.single().body.formatArgs)
    }

    @Test fun weeklyOnlyHistoryProducesOneWarningPerReset() {
        val context = RuntimeEnvironment.getApplication()
        val account = ProviderAccount.createNew(LocalAccountId(UUID.randomUUID().toString()),
            ProviderId("codex"), null, "Test", Instant.now())
        val db = Room.inMemoryDatabaseBuilder(context, CodexMeterDatabase::class.java).build()
        try {
            runBlocking {
                val dao = db.quotaSnapshotDao()
                val alerts = ProviderAlerts(context, dao)
                val requests = mutableListOf<NotificationRequest>()
                val sink = NotificationSink { requests.add(it) }
                val weekly = QuotaWindowId("weekly")
                val now = Instant.ofEpochMilli(System.currentTimeMillis())
                for (epoch in 0L..1L) {
                    val start = now.plus(168 * epoch, HOURS)
                    for (hour in listOf(0L, 3L, 6L, 7L)) {
                        val at = start.plus(hour, HOURS)
                        val window = QuotaWindow(weekly, "weekly", 30 + hour.toInt(), start.plus(168, HOURS),
                            604800, true, QuotaWindowAvailability.Available)
                        val snapshot = QuotaSnapshot(SnapshotId(at.toString()), account.providerId,
                            account.localAccountId, null, at, QuotaSnapshotSource.ManualRefresh,
                            null, listOf(window), null, null)
                        dao.insert(snapshot.toEntity())
                        val state = CurrentQuotaStateFactory().create(account, snapshot, null, at)
                        alerts.checkForecasts(state, emptySet(), sink, at)
                        assertEquals(epoch.toInt() + (if (hour > 6) 1 else 0), requests.size)
                        alerts.checkForecasts(state, setOf(weekly), sink, at)
                        assertEquals(epoch.toInt() + (if (hour >= 6) 1 else 0), requests.size)
                    }
                }
            }
        } finally {
            db.close()
        }
    }
}
