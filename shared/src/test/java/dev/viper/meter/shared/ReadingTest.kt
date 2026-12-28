package dev.viper.meter.shared

import org.junit.Assert.*
import org.junit.Test

class ReadingTest {
    @Test fun roundTripAndExpiry() {
        val row = Reading("Antigravity", "Gemini 5h", 0, 3600000, 0)
        assertEquals(row, Reading.decode(row.encode()))
        assertTrue(row.stale(1800000))
        assertFalse(row.expired(3599999))
        assertTrue(row.expired(3600000))
        assertFalse(row.copy(reset = 0).expired(3600000))
        assertNull(Reading.decode("Codex|5h|101|0|0"))
    }
}
