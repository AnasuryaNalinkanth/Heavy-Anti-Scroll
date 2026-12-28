package app.heavy

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.view.animation.OvershootInterpolator
import kotlin.math.min

/**
 * An iron ball on a line. The heavier the feeds, the bigger the ball and the deeper the line
 * sags. At the full stop it lies on the floor.
 */
class WeightView(context: Context) : View(context) {
    private var part = 0f
    private var animator: ValueAnimator? = null
    private val density = resources.displayMetrics.density

    private val ball = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.iron) }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5 * density
        strokeCap = Paint.Cap.ROUND
        color = context.getColor(R.color.heavy)
    }
    private val floor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
        color = context.getColor(R.color.line)
    }
    private val path = Path()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO // The text below says the same.
    }

    /** 0 is weightless, 1 is the full stop. */
    fun set(target: Float) {
        animator?.cancel()
        if (target == part) return
        animator = ValueAnimator.ofFloat(part, target).apply {
            duration = 700
            interpolator = OvershootInterpolator(1.2f)
            addUpdateListener {
                part = (it.animatedValue as Float).coerceIn(0f, 1f)
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val middle = width / 2f
        val ground = height - floor.strokeWidth
        val radius = min(width, height) * (0.09f + 0.13f * part)
        val rest = height * 0.3f
        // The line's lowest point is where the ball touches it.
        val low = rest + (ground - line.strokeWidth - rest) * part

        canvas.drawLine(0f, ground, width.toFloat(), ground, floor)
        val inset = line.strokeWidth
        path.rewind()
        path.moveTo(inset, rest)
        path.cubicTo(width * 0.22f, rest, middle - radius * 1.5f, low, middle, low)
        path.cubicTo(middle + radius * 1.5f, low, width * 0.78f, rest, width - inset, rest)
        canvas.drawPath(path, line)
        canvas.drawCircle(middle, low - line.strokeWidth / 2 - radius, radius, ball)
    }
}
