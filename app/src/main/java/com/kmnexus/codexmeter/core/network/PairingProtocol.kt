package com.kmnexus.codexmeter.core.network

internal object PairingProtocol {
    const val KEY_BYTES = 32
    const val CHALLENGE_BYTES = 32
    const val NONCE_BYTES = 12
    const val TAG_BITS = 128
    const val CONNECT_TIMEOUT_MS = 4_000
}
