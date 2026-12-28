package app.heavy

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration

/** The transparent layer over the video. It draws nothing and only listens to one finger. */
@SuppressLint("ViewConstructor")
class DragOverlay(
    context: Context,
    screenHeight: Int,
    private val listener: Listener,
) : View(context) {

    interface Listener {
        fun onTap(x: Float, y: Float, liftedAt: Long)
        fun onLongPress(x: Float, y: Float)
        fun onNext()
        fun onPrevious()
        fun onSideways(x0: Float, y0: Float, x1: Float, y1: Float, durationMs: Long)
    }

    /** While a tap is being passed on, a touch landing here is our own and must be ignored. */
    var passingThrough = false
    var caughtOwnTouch = false

    private val tracker = DragTracker(
        ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
        ViewConfiguration.getLongPressTimeout().toLong(),
        screenHeight.toFloat(),
    )

    fun refund() = tracker.refund(Proof.WEIGHT, SystemClock.uptimeMillis())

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
                    Proof.caughtOwnTouch++
                } else {
                    tracker.down(x, y, now)
                }
            MotionEvent.ACTION_MOVE ->
                if (tracker.move(x, y, now, Proof.WEIGHT)) {
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                }
            MotionEvent.ACTION_UP -> if (!passingThrough) lift(x, y, now)
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> tracker.cancel()
        }
        return true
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
            DragTracker.Outcome.NOTHING -> Proof.absorbed++
        }
    }
}
