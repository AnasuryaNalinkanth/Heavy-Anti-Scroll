package app.heavy

import kotlin.math.abs
import kotlin.math.hypot

/** Turns one finger's movements into an [Outcome]. Pure logic, no Android classes. */
class DragTracker(
    private val touchSlop: Float,
    private val longPressMs: Long,
    private val screenHeight: Float,
) {
    enum class Outcome { NOTHING, TAP, LONG_PRESS, NEXT, PREVIOUS, SIDEWAYS }
    private enum class Mode { IDLE, UNDECIDED, UP, DOWN, SIDEWAYS }

    private val effort = Effort()
    private var mode = Mode.IDLE
    private var lastY = 0f

    /** Enough effort was reached and the finger has not lifted yet. */
    private var ready = false
    private var total = 0f
    private var back = 0f

    var startX = 0f; private set
    var startY = 0f; private set
    var startAt = 0L; private set

    fun down(x: Float, y: Float, now: Long) {
        mode = Mode.UNDECIDED
        ready = false
        back = 0f
        startX = x
        startY = y
        startAt = now
        lastY = y
    }

    /** Returns true once per drag, at the moment there is enough effort. */
    fun move(x: Float, y: Float, now: Long, required: Float): Boolean {
        if (mode == Mode.UNDECIDED && hypot(x - startX, y - startY) > touchSlop) {
            mode = when {
                abs(x - startX) > abs(y - startY) -> Mode.SIDEWAYS
                y < startY -> Mode.UP
                else -> Mode.DOWN
            }
        }
        if (mode == Mode.DOWN) back = (y - startY) / screenHeight
        if (mode != Mode.UP) return false
        val up = lastY - y
        lastY = y
        if (up <= 0f) return false
        total = effort.add(up / screenHeight, now)
        if (ready || total < required) return false
        ready = true
        return true
    }

    val fingerDown get() = mode != Mode.IDLE

    /** Where the picture belongs now, in screen heights above its normal place. */
    fun pictureShift(now: Long, required: Float): Float = when {
        mode == Mode.DOWN -> -back.coerceAtLeast(0f)
        ready -> Weight.pictureShift(total, required) // Broken loose: it waits for the finger to lift.
        else -> Weight.pictureShift(effort.at(now), required)
    }

    /** How much of the needed effort is there, from 0 to 1 and beyond. */
    fun progress(now: Long, required: Float) = effort.at(now) / required

    fun up(now: Long): Outcome {
        val outcome = when (mode) {
            Mode.UNDECIDED -> if (now - startAt < longPressMs) Outcome.TAP else Outcome.LONG_PRESS
            Mode.UP -> if (ready) Outcome.NEXT else Outcome.NOTHING
            Mode.DOWN -> Outcome.PREVIOUS
            Mode.SIDEWAYS -> Outcome.SIDEWAYS
            Mode.IDLE -> Outcome.NOTHING
        }
        // One lift spends all the effort, so it can never advance two videos.
        if (outcome == Outcome.NEXT || outcome == Outcome.PREVIOUS) effort.set(0f, now)
        cancel()
        return outcome
    }

    fun cancel() {
        mode = Mode.IDLE
        ready = false
    }

    /** The swipe could not be delivered: give the effort back, so the next small drag sends it. */
    fun refund(required: Float, now: Long) = effort.set(required, now)
}
