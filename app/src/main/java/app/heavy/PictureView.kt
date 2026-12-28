package app.heavy

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import android.view.View

/** Shows the picture of the video, shifted by as much as the drag has earned. */
@SuppressLint("ViewConstructor")
class PictureView(
    context: Context,
    /** The part of the screen that this view covers. */
    val page: Rect,
    private val overlay: DragOverlay,
) : View(context) {

    private var bitmap: Bitmap? = null
    private val gap = Paint().apply { color = Color.BLACK }
    private val source = Rect()
    private val target = Rect()
    private var shownAt = 0L
    private var letGoAt = 0L
    private var shift = 0f

    val flying get() = letGoAt != 0L
    val hasPicture get() = bitmap != null && letGoAt == 0L

    fun show(picture: Bitmap, windowBounds: Rect) {
        clear()
        source.set(page)
        source.offset(-windowBounds.left, -windowBounds.top)
        bitmap = picture
        shownAt = SystemClock.uptimeMillis()
        invalidate()
    }

    /** The real swipe is on its way: get out of its way. */
    fun letGo() {
        if (bitmap != null) letGoAt = SystemClock.uptimeMillis()
        invalidate()
    }

    fun clear() {
        bitmap?.recycle()
        bitmap = null
        letGoAt = 0L
        shift = 0f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val picture = bitmap ?: return
        val now = SystemClock.uptimeMillis()
        var gapAlpha = 255
        var y = shift
        if (flying) {
            // Fly on in the same direction, slowing down, then uncover the next video,
            // which by then is sliding into place underneath.
            val time = now - letGoAt
            val left = 1f - (time.toFloat() / FLY_MS).coerceAtMost(1f)
            val end = if (shift < 0f) -height else height
            y = end + (shift - end) * left * left
            gapAlpha = 255 - ((time - UNCOVER_AT_MS).coerceIn(0, UNCOVER_MS) * 255 / UNCOVER_MS).toInt()
        } else {
            // The picture arrives a moment after the finger. Catch up smoothly, not in a jump.
            shift = overlay.pictureShift() * ((now - shownAt).toFloat() / CATCH_UP_MS).coerceAtMost(1f)
            y = shift
        }
        if (gapAlpha == 0 || (!flying && !overlay.fingerDown && shift == 0f)) {
            post(clearLater)
            return
        }
        if (flying || shift != 0f) {
            gap.alpha = gapAlpha
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), gap)
            target.set(0, -y.toInt(), width, height - y.toInt())
            canvas.drawBitmap(picture, source, target, null)
        }
        postInvalidateOnAnimation()
    }

    private val clearLater = Runnable {
        val finished = letGoAt != 0L || (!overlay.fingerDown && overlay.pictureShift() == 0f)
        if (finished) clear()
    }

    private companion object {
        const val CATCH_UP_MS = 60L
        const val FLY_MS = 200L
        const val UNCOVER_AT_MS = 110L
        const val UNCOVER_MS = 100L
    }
}
