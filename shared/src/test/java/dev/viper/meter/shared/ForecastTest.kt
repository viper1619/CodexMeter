package dev.viper.meter.shared

import org.junit.Assert.*
import org.junit.Test

class ForecastTest {
    private val now = 100 * HOUR
    private val reset = now + 4 * HOUR
    private val current = Sample(now, 60, reset)
    private val recent = Sample(now - HOUR / 4, 65, reset)
    private val prior = Sample(now - HOUR / 2, 70, reset)
    private val row = Reading("Codex", "5h", 60, reset, now, 20.0)

    @Test fun predictsFromElapsedTimeAndSeparatesWindows() {
        val history = listOf(current, recent, recent, prior)
        assertEquals(20.0, burnRate(history, false)!!, 0.0001)
        assertNull(burnRate(history, true))
        assertNull(burnRate(listOf(current, prior), false))
        assertNull(burnRate(listOf(current, recent, prior.copy(reset = now)), false))
        assertNull(burnRate(listOf(current, recent.copy(remaining = 59), prior), false))
        assertNull(burnRate(listOf(current, recent, prior.copy(time = now - 3 * HOUR)), false))
        assertEquals(now + 3 * HOUR, row.depletion())
        assertTrue(row.atRisk(now))
        assertFalse(row.atRisk(now + HOUR / 2))
        assertFalse(row.copy(reset = now + 3 * HOUR + 1000).atRisk(now))
        assertNull(row.copy(hourly = 0.0).depletion())
        assertNull(row.copy(reset = now + 3 * HOUR).depletion())
        assertNull(row.copy(left = 0).depletion())
    }

    @Test fun dailyDisplayAndWireCompatibility() {
        val history = listOf(current, recent, prior.copy(time = now - 12 * HOUR, remaining = 72))
        assertEquals(1.0, burnRate(history, true)!!, 0.0001)
        val weekly = row.copy(label = "Weekly", hourly = 1.0, reset = now + 72 * HOUR)
        assertEquals("24.0% / day", weekly.paceText())
        assertTrue(weekly.atRisk(now))
        assertEquals(weekly, Reading.decode(weekly.withRate()))
        assertNull(Reading.decode(weekly.encode())!!.hourly)
        assertNull(Reading.decode(weekly.encode() + "|NaN")!!.hourly)
    }
}
