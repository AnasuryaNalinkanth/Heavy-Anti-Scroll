package app.heavy

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration

/** The transparent layer over the video. It draws nothing and only listens to one finger. */
@SuppressLint("ViewConstructor")
class DragOverlay(
    context: Context,
    private val screenHeight: Int,
    private val listener: Listener,
) : View(context) {

    interface Listener {
        fun onFingerDown()
        fun onDragging()
        fun onTap(x: Float, y: Float, liftedAt: Long)
        fun onLongPress(x: Float, y: Float)
        fun onNext()
        fun onPrevious()
        fun onSideways(x0: Float, y0: Float, x1: Float, y1: Float, durationMs: Long)
    }

    /** Effort for one video, in screen heights. Infinite at the full stop. */
    var required = Weight.FREE

    /** While a tap is being passed on, a touch landing here is our own and must be ignored. */
    var passingThrough = false
    var caughtOwnTouch = false

    private val tracker = DragTracker(
        ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
        ViewConfiguration.getLongPressTimeout().toLong(),
        screenHeight.toFloat(),
    )
    private var ticks = 0

    val fingerDown get() = tracker.fingerDown

    /** In pixels, upwards. */
    fun pictureShift(): Float = tracker.pictureShift(SystemClock.uptimeMillis(), required) * screenHeight

    fun refund() = tracker.refund(required, SystemClock.uptimeMillis())

    // Not for screen readers: Heavy hides nothing and the app below stays reachable.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.rawX
        val y = event.rawY
        val now = event.eventTime
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN ->
                if (passingThrough) {
                    caughtOwnTouch = true
                    Stats.caughtOwnTouch++
                } else {
                    tracker.down(x, y, now)
                    ticks = ticksAt(now)
                    listener.onFingerDown()
                }
            MotionEvent.ACTION_MOVE -> drag(x, y, now)
            MotionEvent.ACTION_UP -> if (!passingThrough) lift(x, y, now)
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> tracker.cancel()
        }
        return true
    }

    private fun drag(x: Float, y: Float, now: Long) {
        if (tracker.move(x, y, now, required)) {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        } else {
            val reached = ticksAt(now)
            if (reached > ticks) performHapticFeedback(tickAt(reached))
            ticks = reached
        }
        listener.onDragging()
    }

    /** At the full stop there is one dull tick per pull instead of steps towards a goal. */
    private fun ticksAt(now: Long) =
        if (required.isInfinite()) (if (tracker.effort(now) > STOP_TICK_AT) STOPPED else 0)
        else (tracker.effort(now) / required * TICKS).toInt().coerceAtMost(TICKS - 1)

    private fun tickAt(reached: Int) = when {
        reached == STOPPED -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.VIRTUAL_KEY
        reached <= TICKS / 2 -> HapticFeedbackConstants.CLOCK_TICK
        else -> HapticFeedbackConstants.VIRTUAL_KEY
    }

    private fun lift(x: Float, y: Float, now: Long) {
        val x0 = tracker.startX
        val y0 = tracker.startY
        when (tracker.up(now)) {
            DragTracker.Outcome.TAP -> listener.onTap(x0, y0, now)
            DragTracker.Outcome.LONG_PRESS -> listener.onLongPress(x0, y0)
            DragTracker.Outcome.NEXT -> listener.onNext()
            DragTracker.Outcome.PREVIOUS -> listener.onPrevious()
            DragTracker.Outcome.SIDEWAYS -> listener.onSideways(x0, y0, x, y, now - tracker.startAt)
            DragTracker.Outcome.NOTHING -> Stats.absorbed++
        }
    }

    private companion object {
        /** Ticks on the way to one video, light at first. The last one is the strong one. */
        const val TICKS = 5
        const val STOPPED = 100
        const val STOP_TICK_AT = 0.1f
    }
}
