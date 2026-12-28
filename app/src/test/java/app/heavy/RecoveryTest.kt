package app.heavy

import org.junit.Assert.assertEquals
import org.junit.Test

class RecoveryTest {
    private val minute = 60_000L
    private val left = Moment(wallMs = 1_000 * minute, sinceBootMs = 500 * minute, boot = 7)

    @Test fun `one swipe lighter per minute away`() {
        assertEquals(15f, Recovery.recover(20f, 5 * minute, 1f), 1e-3f)
        assertEquals(17.5f, Recovery.recover(20f, 5 * minute, 0.5f), 1e-3f)
    }

    @Test fun `never lighter than nothing`() = assertEquals(0f, Recovery.recover(3f, 1_000 * minute, 1f), 0f)

    @Test fun `changing the clock does nothing without a reboot`() {
        val now = Moment(wallMs = 90_000 * minute, sinceBootMs = 503 * minute, boot = 7)
        assertEquals(3 * minute, Recovery.awayMs(left, now))
        assertEquals(3 * minute, Recovery.awayMs(left, now.copy(wallMs = 0)))
    }

    @Test fun `a reboot does not reset, and the time switched off counts`() {
        val now = Moment(wallMs = 1_010 * minute, sinceBootMs = 2 * minute, boot = 8)
        assertEquals(10 * minute, Recovery.awayMs(left, now))
        assertEquals(10f, Recovery.recover(20f, Recovery.awayMs(left, now), 1f), 1e-3f)
    }

    @Test fun `a clock set back across a reboot still counts the time since boot`() {
        val now = Moment(wallMs = 10 * minute, sinceBootMs = 4 * minute, boot = 8)
        assertEquals(4 * minute, Recovery.awayMs(left, now))
    }
}
