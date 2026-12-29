package com.kmnexus.codexmeter.providers.antigravity

import com.kmnexus.codexmeter.core.network.PairingProtocol
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.model.QuotaWindowId
import com.kmnexus.codexmeter.domain.model.SnapshotId
import com.kmnexus.codexmeter.domain.quota.FIVE_HOUR_SECONDS
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshot
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshotSource
import com.kmnexus.codexmeter.domain.quota.QuotaWindow
import com.kmnexus.codexmeter.domain.quota.QuotaWindowAvailability
import com.kmnexus.codexmeter.domain.quota.WEEK_SECONDS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.DataInputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.time.Instant
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private const val COMPANION_PORT = 38_471
private const val RESPONSE_TIMEOUT_MS = 35_000
private const val RESPONSE_LIMIT_BYTES = 16_384
private const val MAX_CLOCK_SKEW_SECONDS = 300
private const val MAX_WINDOWS = 6
private const val FULL_PERCENT = 100

internal suspend fun readCompanion(code: String, account: ProviderAccount, source: QuotaSnapshotSource) =
    withContext(Dispatchers.IO) {
        val host = code.substringBefore(':')
        require(host.matches(Regex("[0-9.]{7,15}")))
        val address = InetAddress.getByName(host)
        require(address.isSiteLocalAddress)
        val key = Base64.getUrlDecoder().decode(code.substringAfter(':'))
        require(key.size == PairingProtocol.KEY_BYTES)
        val data = Socket().use { socket ->
            socket.connect(InetSocketAddress(address, COMPANION_PORT), PairingProtocol.CONNECT_TIMEOUT_MS)
            socket.soTimeout = RESPONSE_TIMEOUT_MS
            val input = DataInputStream(socket.getInputStream())
            val challenge = ByteArray(PairingProtocol.CHALLENGE_BYTES).also(input::readFully)
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            socket.getOutputStream().write(mac.doFinal(challenge))
            val iv = ByteArray(PairingProtocol.NONCE_BYTES).also(input::readFully)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(PairingProtocol.TAG_BITS, iv),
            )
            cipher.updateAAD(challenge)
            val bytes = ByteArray(RESPONSE_LIMIT_BYTES)
            var size = 0
            while (size < bytes.size) {
                val count = input.read(bytes, size, bytes.size - size)
                if (count < 0) break
                size += count
            }
            require(size < bytes.size)
            JSONObject(cipher.doFinal(bytes, 0, size).decodeToString())
        }
        val fetched = Instant.ofEpochMilli(data.getLong("fetched"))
        require(kotlin.math.abs(fetched.epochSecond - Instant.now().epochSecond) < MAX_CLOCK_SKEW_SECONDS)
        val rows = data.getJSONArray("rows")
        require(rows.length() in 1..MAX_WINDOWS)
        val windows = (0 until rows.length()).map { index ->
            val row = rows.getJSONObject(index)
            val model = row.getString("model").lowercase()
            require(model in setOf("gemini", "flash", "pro"))
            val weekly = row.getString("label") == "Weekly"
            val lane = if (weekly) "weekly" else "5h"
            val left = row.getInt("left")
            require(left in 0..FULL_PERCENT)
            QuotaWindow(
                windowId = QuotaWindowId("antigravity_${model}_${lane}_window"),
                titleKey = "antigravity_gemini_${lane}_window",
                usedPercent = FULL_PERCENT - left,
                resetAt = row.getLong("reset").takeIf { it > 0 }?.let(Instant::ofEpochMilli),
                limitWindowSeconds = if (weekly) WEEK_SECONDS else FIVE_HOUR_SECONDS,
                isPrimaryCandidate = !weekly,
                availability = if (left == 0) QuotaWindowAvailability.Depleted else QuotaWindowAvailability.Available,
                subLabel = row.getString("model"),
            )
        }
        QuotaSnapshot(SnapshotId(UUID.randomUUID().toString()), account.providerId, account.localAccountId,
            account.providerAccountId, fetched, source, null, windows, null, null)
    }
