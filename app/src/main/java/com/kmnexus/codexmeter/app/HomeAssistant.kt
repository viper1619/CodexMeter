package com.kmnexus.codexmeter.app

import android.content.Context
import androidx.core.content.edit
import com.kmnexus.codexmeter.core.network.PairingProtocol
import com.kmnexus.codexmeter.data.secure.AesGcmPayloadCipher
import com.kmnexus.codexmeter.data.secure.AndroidKeystoreSecretKeyProvider
import dev.viper.meter.shared.Reading
import dev.viper.meter.shared.atRisk
import dev.viper.meter.shared.depletion
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import org.json.JSONObject

private const val HOME_ASSISTANT_PORT = 38_472
private const val RESPONSE_TIMEOUT_MS = 5_000
private const val PUSH_RETRY_MS = 300_000L
private const val ACK_BYTES = 2 + PairingProtocol.TAG_BITS / Byte.SIZE_BITS

enum class PushStatus { Off, Connecting, Connected, Unreachable, PairAgain }

class HomeAssistant(context: Context, scope: CoroutineScope, readings: Flow<List<Reading>>) {
    private val prefs = context.getSharedPreferences("ha_meter", Context.MODE_PRIVATE)
    private val storage = AesGcmPayloadCipher(AndroidKeystoreSecretKeyProvider("codexmeter_ha"))
    private val saved = MutableStateFlow(prefs.getString("pair", null))
    private val state = MutableStateFlow(if (saved.value == null) PushStatus.Off else PushStatus.Connecting)
    val status = state.asStateFlow()

    init {
        scope.launch {
            combine(saved, readings) { config, rows -> config to rows }.collectLatest { (config, rows) ->
                if (config == null) {
                    state.value = PushStatus.Off
                    return@collectLatest
                }
                val target = try {
                    val bytes = Base64.getDecoder().decode(config)
                    val raw = storage.decrypt(
                        bytes.copyOfRange(PairingProtocol.NONCE_BYTES, bytes.size),
                        bytes.copyOfRange(0, PairingProtocol.NONCE_BYTES),
                    )
                    Destination(raw.decodeToString())
                } catch (_: Exception) {
                    state.value = PushStatus.PairAgain
                    return@collectLatest
                }
                while (currentCoroutineContext().isActive) {
                    state.value = PushStatus.Connecting
                    try {
                        target.push(rows)
                        ensureActive()
                        state.value = PushStatus.Connected
                        break
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        state.value = PushStatus.Unreachable
                        delay(PUSH_RETRY_MS)
                    }
                }
            }
        }
    }

    suspend fun connect(code: String): Boolean = withContext(Dispatchers.IO) {
        val clean = code.trim()
        try {
            Destination(clean)
            val encrypted = storage.encrypt(clean.encodeToByteArray())
            val encoded = Base64.getEncoder().encodeToString(encrypted.nonce + encrypted.ciphertext)
            prefs.edit { putString("pair", encoded) }
            saved.value = encoded
            true
        } catch (_: Exception) {
            false
        }
    }

    fun disconnect() {
        prefs.edit { remove("pair") }
        saved.value = null
        state.value = PushStatus.Off
    }
}

internal class Destination(code: String) {
    private val host = code.substringBefore(':')
    private val key = SecretKeySpec(Base64.getUrlDecoder().decode(code.substringAfter(':')), "AES")
    private val address: InetAddress

    init {
        require(host.matches(Regex("[0-9.]{7,15}")) && key.encoded.size == PairingProtocol.KEY_BYTES)
        address = InetAddress.getByName(host)
        require(address.hostAddress == host && address.isSiteLocalAddress)
    }

    fun push(rows: List<Reading>) {
        val now = System.currentTimeMillis()
        val body = JSONArray()
        for (row in rows) {
            if (row.expired(now) || row.stale(now)) continue
            body.put(JSONObject()
                .put("provider", row.provider)
                .put("window", row.label)
                .put("remaining", row.left)
                .put("reset", row.reset.takeIf { it > 0 })
                .put("updated", row.fetched)
                .put("hourly", row.hourly)
                .put("depletion", row.depletion()?.takeIf { it > now })
                .put("risk", row.atRisk(now)))
        }
        Socket().use { socket ->
            socket.connect(InetSocketAddress(address, HOME_ASSISTANT_PORT), PairingProtocol.CONNECT_TIMEOUT_MS)
            socket.soTimeout = RESPONSE_TIMEOUT_MS
            val input = DataInputStream(socket.getInputStream())
            val challenge = ByteArray(PairingProtocol.CHALLENGE_BYTES).also(input::readFully)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.updateAAD(challenge)
            val packet = cipher.iv + cipher.doFinal(body.toString().encodeToByteArray())
            val output = DataOutputStream(socket.getOutputStream())
            output.writeInt(packet.size)
            output.write(packet)
            val iv = ByteArray(PairingProtocol.NONCE_BYTES).also(input::readFully)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(PairingProtocol.TAG_BITS, iv))
            cipher.updateAAD(challenge)
            val ack = ByteArray(ACK_BYTES).also(input::readFully)
            require(cipher.doFinal(ack).decodeToString() == "OK")
        }
    }
}
