package app.heavy

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** How heavy the feed is. All tuning happens here. */
object Weight {
    const val DEFAULT_FREE_SWIPES = 10

    /** After the free swipes, this many more bring the feed to a full stop. */
    const val DEFAULT_SWIPES_TO_STOP = 40

    /** How far the picture moves, in screen heights, by the time there is enough effort. */
    const val PICTURE_TRAVEL = 0.15f

    /** Above this effort the overlay also covers the buttons. Their taps are passed on. */
    const val COVER_ALL_ABOVE = 3f

    /** Effort for a free swipe, in the one case where the overlay has to count them. */
    const val FREE = 0.05f

    /** How far the picture still gives when nothing else moves it, so it feels heavy, not frozen. */
    private const val GIVE = 0.02f

    /**
     * Upward drag needed for one video, in screen heights, [n] swipes after the free ones.
     * It climbs evenly at first, then ever more steeply. At [swipesToStop] no drag is enough.
     */
    fun required(n: Float, swipesToStop: Int): Float {
        if (n >= swipesToStop) return Float.POSITIVE_INFINITY
        val part = max(n, 0f) / swipesToStop
        val even = PICTURE_TRAVEL + 0.04f * DEFAULT_SWIPES_TO_STOP * part
        return even / (1f - part * part * part)
    }

    /**
     * How far the picture has moved for this much effort. At first it follows the finger one to
     * one, later less and less. Past the required effort it has broken loose and follows one to
     * one again. At the full stop only a little give is left.
     */
    fun pictureShift(effort: Float, required: Float): Float {
        val travel = min(PICTURE_TRAVEL, required)
        if (effort > required) return travel + (effort - required)
        val pulled = effort / required * travel
        return max(pulled, min(effort, GIVE * (1f - exp(-3f * effort))))
    }
}
