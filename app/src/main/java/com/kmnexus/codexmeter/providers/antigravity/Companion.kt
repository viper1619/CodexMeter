package com.kmnexus.codexmeter.providers.antigravity

import com.kmnexus.codexmeter.domain.model.*
import com.kmnexus.codexmeter.domain.quota.*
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

internal suspend fun readCompanion(code: String, account: ProviderAccount, source: QuotaSnapshotSource) =
    withContext(Dispatchers.IO) {
        val host = code.substringBefore(':')
        require(host.matches(Regex("[0-9.]{7,15}")))
        val address = InetAddress.getByName(host)
        require(address.isSiteLocalAddress)
        val key = Base64.getUrlDecoder().decode(code.substringAfter(':'))
        require(key.size == 32)
        val data = Socket().use { socket ->
            socket.connect(InetSocketAddress(address, 38471), 4000)
            socket.soTimeout = 35000
            val input = DataInputStream(socket.getInputStream())
            val challenge = ByteArray(32).also(input::readFully)
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            socket.getOutputStream().write(mac.doFinal(challenge))
            val iv = ByteArray(12).also(input::readFully)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD(challenge)
            val bytes = ByteArray(16384)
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
        require(kotlin.math.abs(fetched.epochSecond - Instant.now().epochSecond) < 300)
        val rows = data.getJSONArray("rows")
        require(rows.length() in 1..6)
        val windows = (0 until rows.length()).map { index ->
            val row = rows.getJSONObject(index)
            val model = row.getString("model").lowercase()
            require(model in setOf("gemini", "flash", "pro"))
            val weekly = row.getString("label") == "Weekly"
            val lane = if (weekly) "weekly" else "5h"
            val left = row.getInt("left")
            require(left in 0..100)
            QuotaWindow(
                windowId = QuotaWindowId("antigravity_${model}_${lane}_window"),
                titleKey = "antigravity_gemini_${lane}_window",
                usedPercent = 100 - left,
                resetAt = row.getLong("reset").takeIf { it > 0 }?.let(Instant::ofEpochMilli),
                limitWindowSeconds = if (weekly) 604800 else 18000,
                isPrimaryCandidate = !weekly,
                availability = if (left == 0) QuotaWindowAvailability.Depleted else QuotaWindowAvailability.Available,
                subLabel = row.getString("model"),
            )
        }
        QuotaSnapshot(SnapshotId(UUID.randomUUID().toString()), account.providerId, account.localAccountId,
            account.providerAccountId, fetched, source, null, windows, null, null)
    }
