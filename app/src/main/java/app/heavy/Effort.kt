package app.heavy

/**
 * Collected drag effort, in screen heights. It drains by itself: nothing for a short
 * grace period, then down to zero, [DRAIN_END_MS] after the last upward movement.
 * The grace period matters: without it, heavy weights could never be reached, because
 * each lift of the finger between two drags would cost more than the next drag adds.
 */
class Effort {
    private var amount = 0f
    private var lastAddAt = 0L

    fun at(now: Long): Float {
        val idle = now - lastAddAt
        return when {
            idle <= GRACE_MS -> amount
            idle >= DRAIN_END_MS -> 0f
            else -> amount * (DRAIN_END_MS - idle) / (DRAIN_END_MS - GRACE_MS)
        }
    }

    fun add(screenHeights: Float, now: Long): Float {
        amount = at(now) + screenHeights
        lastAddAt = now
        return amount
    }

    fun set(screenHeights: Float, now: Long) {
        amount = screenHeights
        lastAddAt = now
    }

    companion object {
        const val GRACE_MS = 400L
        const val DRAIN_END_MS = 1500L
    }
}
