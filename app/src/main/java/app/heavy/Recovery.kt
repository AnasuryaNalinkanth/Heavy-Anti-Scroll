package app.heavy

import kotlin.math.max

/** A moment, on clocks that survive different things. */
data class Moment(
    /** Wall clock. Survives a reboot, but the user or the network can change it. */
    val wallMs: Long,
    /** Time since boot, sleep included. Nobody can change it, but a reboot restarts it. */
    val sinceBootMs: Long,
    /** Goes up with every boot. */
    val boot: Int,
)

/** Works out recovery from two moments. Nothing runs in between. */
object Recovery {
    fun awayMs(left: Moment, now: Moment): Long =
        if (left.boot == now.boot) {
            max(0L, now.sinceBootMs - left.sinceBootMs)
        } else {
            // Only the wall clock spans a reboot. If it was set back, at least the time since
            // this boot has passed for certain.
            max(now.wallMs - left.wallMs, now.sinceBootMs)
        }

    fun recover(weight: Float, awayMs: Long, swipesPerMinute: Float): Float =
        max(0f, weight - awayMs / 60_000f * swipesPerMinute)
}
