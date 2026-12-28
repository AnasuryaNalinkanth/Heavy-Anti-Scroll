package app.heavy

import org.junit.Assert.assertEquals
import org.junit.Test

class MoveCounterTest {
    private val counter = MoveCounter().apply { open(0) }
    private var now = 5_000L

    private fun burst(vararg deltas: Int, index: Int = -1, count: Int = -1): Int {
        for (delta in deltas) {
            now += 100
            counter.scrolled(now, index, count, -1, delta)
        }
        assertEquals("not settled yet", 0, counter.settle(now + 100, 2000))
        now += MoveCounter.QUIET_MS
        return counter.settle(now, 2000)
    }

    @Test fun `many events of one swipe count once`() = assertEquals(1, burst(300, 600, 250, 40))
    @Test fun `going back is not a swipe forward`() = assertEquals(-1, burst(-300, -600))
    @Test fun `pulling and letting go counts nothing`() = assertEquals(0, burst(300, 200, -480))
    @Test fun `without distances, several events are a swipe and a single one is not`() {
        assertEquals(1, burst(-1, -1))
        assertEquals(0, burst(-1))
    }

    @Test fun `positions are used when the app reports them`() {
        burst(-1, index = 3, count = 9)
        assertEquals(1, burst(-1, index = 4, count = 9))
        assertEquals(0, burst(-1, -1, index = 4, count = 9))
        assertEquals(-1, burst(-1, index = 3, count = 9))
    }

    @Test fun `opening the feed and sideways scrolling count nothing`() {
        counter.open(now)
        assertEquals(0, burst(500, 500))
        counter.scrolled(now + 5_000, -1, -1, 400, 0)
        assertEquals(false, counter.pending)
    }
}
