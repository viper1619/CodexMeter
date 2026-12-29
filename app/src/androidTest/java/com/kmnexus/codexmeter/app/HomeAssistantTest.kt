package com.kmnexus.codexmeter.app

import androidx.test.platform.app.InstrumentationRegistry
import dev.viper.meter.shared.HOUR
import dev.viper.meter.shared.Reading
import org.junit.Assume.assumeNotNull
import org.junit.Test

class HomeAssistantTest {
    @Test fun encryptedPushToEmulatorHost() {
        val key = InstrumentationRegistry.getArguments().getString("fixtureKey")
        assumeNotNull(key)
        val now = System.currentTimeMillis()
        val target = Destination("10.0.2.2:$key")
        target.push(listOf(
            Reading("Codex", "Weekly", 48, now + 90 * HOUR, now, 1.0),
            Reading("Antigravity", "Gemini 5h", 99, now + 4 * HOUR, now),
            Reading("Antigravity", "Gemini Weekly", 51, now + 90 * HOUR, now - HOUR),
        ))
    }
}
