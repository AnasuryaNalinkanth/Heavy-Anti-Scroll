package app.heavy

/**
 * Tells from scroll events whether the feed moved on by a video. The apps report these events
 * differently, and differently per version: with positions, with distances, or with neither.
 */
class MoveCounter {
    private var events = 0
    private var distance = 0
    private var distanceKnown = false
    private var index = UNKNOWN
    private var settledIndex = UNKNOWN
    private var lastAt = 0L
    private var openedAt = 0L

    val pending get() = events > 0

    /** A feed was opened. The scroll events of opening it are not swipes. */
    fun open(now: Long) {
        reset()
        settledIndex = UNKNOWN
        openedAt = now
    }

    fun scrolled(now: Long, fromIndex: Int, itemCount: Int, deltaX: Int, deltaY: Int) {
        if (deltaX != 0 && deltaX != UNKNOWN && (deltaY == 0 || deltaY == UNKNOWN)) return
        events++
        lastAt = now
        if (itemCount > 0 && fromIndex >= 0) index = fromIndex
        if (deltaY != 0 && deltaY != UNKNOWN) {
            distance += deltaY
            distanceKnown = true
        }
    }

    /** Once the feed is still again: +1 for the next video, -1 for the previous one, else 0. */
    fun settle(now: Long, pageHeight: Int): Int {
        if (!pending || now - lastAt < QUIET_MS) return 0
        val opening = lastAt - openedAt < OPENING_MS
        val move = when {
            opening -> 0
            index != UNKNOWN && settledIndex != UNKNOWN && index != settledIndex ->
                if (index > settledIndex) 1 else -1
            distanceKnown -> if (distance > pageHeight / 20) 1 else if (distance < -pageHeight / 20) -1 else 0
            index != UNKNOWN -> 0
            else -> if (events >= 2) 1 else 0
        }
        if (index != UNKNOWN) settledIndex = index
        reset()
        return move
    }

    private fun reset() {
        events = 0
        distance = 0
        distanceKnown = false
        index = UNKNOWN
    }

    companion object {
        const val QUIET_MS = 350L
        const val OPENING_MS = 800L
        private const val UNKNOWN = -1
    }
}
