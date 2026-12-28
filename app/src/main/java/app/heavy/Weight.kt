package app.heavy

import kotlin.math.min

/** How heavy the feed is after [n] swipes. All tuning happens here. */
object Weight {
    /** The heaviest it gets, in screen heights of dragging. Change this to make it lighter or endless. */
    const val MAX = 3.0f

    /** How far the picture moves, in screen heights, by the time there is enough effort. */
    const val PICTURE_TRAVEL = 0.15f

    /** Upward drag needed for one video, in screen heights. */
    fun required(n: Int): Float = min(PICTURE_TRAVEL + 0.04f * n, MAX)

    /**
     * How far the picture has moved for this much effort. At n = 0 it follows the finger one to
     * one. At n = 20 it moves about a sixth as far. Past the required effort it has broken
     * loose and follows one to one again.
     */
    fun pictureShift(effort: Float, required: Float): Float =
        if (effort <= required) effort / required * PICTURE_TRAVEL
        else PICTURE_TRAVEL + (effort - required)
}
