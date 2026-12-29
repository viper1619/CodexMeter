package com.kmnexus.codexmeter.providers.antigravity.auth

import com.kmnexus.codexmeter.data.secure.PayloadCipher
import com.kmnexus.codexmeter.data.secure.ProviderSessionEnvelope
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshotSource
import com.kmnexus.codexmeter.providers.SessionImporter
import com.kmnexus.codexmeter.providers.ValidatedSessionImport
import com.kmnexus.codexmeter.providers.antigravity.readCompanion
import kotlinx.coroutines.CancellationException
import java.time.Clock

class AntigravitySessionImporter(
    private val payloadCipher: PayloadCipher,
    private val clock: Clock = Clock.systemUTC(),
) : SessionImporter {
    override suspend fun importFromApiKey(
        apiKey: String,
        account: ProviderAccount,
        apiBaseUrl: String?,
    ): Result<ValidatedSessionImport> = try {
        val code = apiKey.trim()
        val snapshot = readCompanion(code, account, QuotaSnapshotSource.ApiKeyImport)
        val encrypted = payloadCipher.encrypt(code.encodeToByteArray())
        val now = clock.instant().toString()
        val envelope = ProviderSessionEnvelope(
            providerId = account.providerId.value,
            localAccountId = account.localAccountId.value,
            providerAccountId = account.providerAccountId?.value,
            schemaVersion = 1,
            payloadCiphertext = encrypted.ciphertext,
            payloadNonce = encrypted.nonce,
            createdAt = now,
            updatedAt = now,
        )
        Result.success(ValidatedSessionImport(snapshot, envelope))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        Result.failure(IllegalStateException("Check the pairing code, PC companion and Wi-Fi connection."))
    }

    override suspend fun importFromOAuthPkce(
        code: String,
        verifier: String,
        redirectUri: String,
        account: ProviderAccount,
    ) =
        Result.failure<ValidatedSessionImport>(UnsupportedOperationException("Use PC pairing"))

    override suspend fun importFromCookie(cookieJson: String, account: ProviderAccount) =
        Result.failure<ValidatedSessionImport>(UnsupportedOperationException("Use PC pairing"))
}
