package com.kmnexus.codexmeter.providers.antigravity

import androidx.test.platform.app.InstrumentationRegistry
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshotSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeNotNull
import org.junit.Test
import java.time.Instant

class CompanionTest {
    @Test fun pairedEmulatorReadsOnlyGemini() {
        val key = InstrumentationRegistry.getArguments().getString("fixtureKey")
        assumeNotNull(key)
        val account = ProviderAccount.createNew(LocalAccountId("fixture"), ProviderId("antigravity"),
            null, "Gemini", Instant.now())
        val snapshot = runBlocking {
            readCompanion("10.0.2.2:$key", account, QuotaSnapshotSource.ManualRefresh)
        }
        assertEquals(setOf(18000, 604800), snapshot.windows.map { it.limitWindowSeconds }.toSet())
        assertEquals(listOf(28, 81), snapshot.windows.map { it.remainingPercent }.sortedBy { it })
    }
}
