package com.kmnexus.codexmeter.providers.antigravity

import com.kmnexus.codexmeter.data.secure.PayloadCipher
import com.kmnexus.codexmeter.data.secure.SecureSessionStore
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshotSource
import com.kmnexus.codexmeter.domain.refresh.QuotaError
import com.kmnexus.codexmeter.domain.refresh.RefreshTrigger
import com.kmnexus.codexmeter.refresh.ProviderRefreshResult
import com.kmnexus.codexmeter.refresh.RefreshProvider
import kotlinx.coroutines.CancellationException

class AntigravityRefreshProvider(
    private val sessionStore: SecureSessionStore,
    private val payloadCipher: PayloadCipher,
) : RefreshProvider {
    override suspend fun refresh(account: ProviderAccount, trigger: RefreshTrigger): ProviderRefreshResult {
        val session = sessionStore.load(account.providerId.value, account.localAccountId.value)
            ?: return ProviderRefreshResult.Failure(QuotaError.AuthRequired(null, "pairing_missing"))
        val source = when (trigger) {
            RefreshTrigger.Periodic -> QuotaSnapshotSource.BackgroundRefresh
            RefreshTrigger.AppOpen -> QuotaSnapshotSource.AppOpenRefresh
            RefreshTrigger.Widget -> QuotaSnapshotSource.WidgetRefresh
            else -> QuotaSnapshotSource.ManualRefresh
        }
        return try {
            val code = payloadCipher.decrypt(session.payloadCiphertext, session.payloadNonce).decodeToString()
            ProviderRefreshResult.Success(readCompanion(code, account, source))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ProviderRefreshResult.Failure(QuotaError.Network("companion_unavailable"))
        }
    }
}
