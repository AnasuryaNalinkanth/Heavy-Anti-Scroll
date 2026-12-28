package app.heavy

import app.heavy.DragTracker.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DragTrackerTest {
    private val tracker = DragTracker(touchSlop = 20f, longPressMs = 400, screenHeight = 1000f)
    private var now = 10_000L
    private var ticks = 0

    private fun drag(fromY: Float, toY: Float, toX: Float = 500f): Outcome {
        tracker.down(500f, fromY, now)
        for (step in 1..10) {
            now += 15
            val part = step / 10f
            if (tracker.move(500f + (toX - 500f) * part, fromY + (toY - fromY) * part, now, 0.8f)) ticks++
        }
        return tracker.up(now)
    }

    @Test fun `small swipes are absorbed`() {
        assertEquals(Outcome.NOTHING, drag(800f, 500f))
        assertEquals(0, ticks)
    }

    @Test fun `enough drags in a row advance once, then start from zero`() {
        assertEquals(Outcome.NOTHING, drag(800f, 400f))
        now += 200
        assertEquals(Outcome.NEXT, drag(800f, 390f))
        now += 200
        assertEquals(Outcome.NOTHING, drag(800f, 400f))
        assertEquals(1, ticks)
    }

    @Test fun `one very long drag still advances only once`() {
        assertEquals(Outcome.NEXT, drag(2900f, 100f))
        assertEquals(1, ticks)
        assertEquals(Outcome.NOTHING, tracker.up(now))
    }

    @Test fun `a long rest between drags loses the effort`() {
        drag(800f, 400f)
        now += 1500
        assertEquals(Outcome.NOTHING, drag(800f, 390f))
    }

    @Test fun `swiping back is free`() = assertEquals(Outcome.PREVIOUS, drag(300f, 500f))

    @Test fun `sideways is not effort`() = assertEquals(Outcome.SIDEWAYS, drag(500f, 520f, toX = 100f))

    @Test fun `short touch is a tap and long touch is a long press`() {
        tracker.down(500f, 500f, 0)
        assertFalse(tracker.move(505f, 505f, 50, 0.8f))
        assertEquals(Outcome.TAP, tracker.up(80))
        tracker.down(500f, 500f, 1000)
        assertEquals(Outcome.LONG_PRESS, tracker.up(1500))
    }

    @Test fun `a second finger cancels`() {
        tracker.down(500f, 900f, 0)
        assertTrue(tracker.move(500f, 50f, 100, 0.8f))
        tracker.cancel()
        assertEquals(Outcome.NOTHING, tracker.up(120))
    }

    @Test fun `a refunded swipe goes out with the next small drag`() {
        tracker.refund(0.8f, now)
        assertEquals(Outcome.NEXT, drag(800f, 750f))
    }
}
