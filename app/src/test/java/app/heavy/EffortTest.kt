package app.heavy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EffortTest {
    private val effort = Effort()

    @Test fun `effort adds up while dragging`() {
        effort.add(0.3f, 1000)
        assertEquals(0.5f, effort.add(0.2f, 1100), 1e-4f)
    }

    @Test fun `a short pause between drags costs nothing`() {
        effort.add(0.5f, 1000)
        assertEquals(0.5f, effort.at(1000 + Effort.GRACE_MS), 1e-4f)
    }

    @Test fun `half way through the drain, half is left`() {
        effort.add(0.6f, 1000)
        val middle = (Effort.GRACE_MS + Effort.DRAIN_END_MS) / 2
        assertEquals(0.3f, effort.at(1000 + middle), 1e-4f)
    }

    @Test fun `everything is gone after 1,5 seconds`() {
        effort.add(3f, 1000)
        assertEquals(0f, effort.at(2500), 0f)
        assertEquals(0f, effort.at(100_000), 0f)
    }

    @Test fun `the heaviest weight can be reached with steady dragging`() {
        var now = 0L
        var total = 0f
        repeat(10) {
            total = effort.add(0.35f, now)
            now += 390
        }
        assertTrue(total >= 3f)
    }
}
