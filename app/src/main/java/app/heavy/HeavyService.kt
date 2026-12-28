package app.heavy

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import app.heavy.feeds.YouTubeShorts
import java.io.FileDescriptor
import java.io.PrintWriter
import kotlin.math.abs

class HeavyService : AccessibilityService(), DragOverlay.Listener {

    private val main = Handler(Looper.getMainLooper())
    private val check = Runnable { evaluate() }
    private var checkAt = 0L

    private var overlay: DragOverlay? = null
    private val params = LayoutParams(
        LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL or
            LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    )

    private var picture: PictureView? = null
    private val pictureParams = LayoutParams().apply {
        copyFrom(params)
        flags = flags or LayoutParams.FLAG_NOT_TOUCHABLE
    }
    private var feedWindow = -1
    private var capturing = false
    private val page = Rect()
    private val feedBounds = Rect()

    private val screen = Rect()
    private val area = Rect()
    private val other = Rect()
    private val covered = ArrayList<Rect>()

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = hide("screen off")
    }

    // --- Lifecycle ---

    override fun onServiceConnected() {
        instance = this
        Proof.state = "waiting for YouTube"
        for (p in arrayOf(params, pictureParams)) {
            p.gravity = Gravity.TOP or Gravity.LEFT
            if (Build.VERSION.SDK_INT >= 30) {
                p.fitInsetsTypes = 0
                p.layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        requestCheck(0)
    }

    override fun onInterrupt() = hide("interrupted")

    override fun onConfigurationChanged(newConfig: Configuration) {
        hide("rotating")
        requestCheck(SETTLE_MS)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        shutDown()
        return false
    }

    override fun onDestroy() {
        shutDown()
        super.onDestroy()
    }

    /** adb shell dumpsys activity service app.heavy/.HeavyService */
    override fun dump(fd: FileDescriptor, writer: PrintWriter, args: Array<String>) =
        writer.println(Proof.report())

    private fun shutDown() {
        hide("service off")
        main.removeCallbacksAndMessages(null)
        instance = null
    }

    // --- When to look at the screen ---

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        when (event.eventType) {
            // Any app: something opened, closed or moved. React quickly.
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> requestCheck(WINDOW_DELAY_MS)
            else -> {
                if (event.packageName != YouTubeShorts.PACKAGE) return
                if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) Proof.scrollEventsSinceSwipe++
                requestCheck(CONTENT_DELAY_MS)
            }
        }
    }

    /** At most one check is pending. An earlier one replaces a later one. */
    private fun requestCheck(delayMs: Long) {
        val at = SystemClock.uptimeMillis() + delayMs
        if (checkAt in 1..at) return
        checkAt = at
        main.removeCallbacks(check)
        main.postAtTime(check, at)
    }

    private fun evaluate() {
        checkAt = 0L
        val started = System.nanoTime()
        try {
            val problem = locate()
            if (problem == null) show() else hide(problem)
        } catch (e: RuntimeException) {
            // Windows and nodes can vanish while we look at them. Unsure means out of the way.
            hide("check failed: ${e.javaClass.simpleName}")
        }
        Proof.lastCheckMs = (System.nanoTime() - started) / 1_000_000f
    }

    /** Fills [area] with the part to cover, or returns why nothing may be covered. */
    private fun locate(): String? {
        readScreenSize()
        covered.clear()
        // Windows come front to back. Only the frontmost app window may be the feed.
        for (window in windows) {
            if (window.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            if (window.type == AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER) return "split screen"
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION || window.isInPictureInPictureMode) {
                window.getBoundsInScreen(other)
                covered.add(Rect(other))
                continue
            }
            val root = window.root ?: return "app window not readable"
            if (root.packageName != YouTubeShorts.PACKAGE) return "YouTube is not in front"
            YouTubeShorts.findPlayer(root, screen, page, area)?.let { return it }
            feedWindow = window.id
            window.getBoundsInScreen(feedBounds)
            shrinkToVideo()
            if (area.isEmpty) return "no room for the overlay"
            // Keyboard, notification shade, incoming call, lock screen, floating video.
            for (rect in covered) if (Rect.intersects(rect, area)) return "something is on top"
            return null
        }
        return "no app window"
    }

    /** Leaves the button column, the seek bar, the top bar and the back-gesture edges free. */
    private fun shrinkToVideo() {
        area.left = maxOf(area.left, screen.left + dp(EDGE_DP))
        area.right = minOf(area.right, screen.right - dp(BUTTONS_DP))
        area.top = maxOf(area.top, screen.top + dp(TOP_DP))
        area.bottom = minOf(area.bottom - dp(SEEK_DP), screen.bottom - dp(BOTTOM_DP))
    }

    @Suppress("DEPRECATION") // The replacement needs API 30.
    private fun readScreenSize() {
        val metrics = DisplayMetrics()
        getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(metrics)
        screen.set(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    // --- The overlay ---

    @SuppressLint("UnspecifiedRegisterReceiverFlag") // Screen off is sent only by the system.
    private fun show() {
        val current = overlay
        if (current != null && page == picture?.page && same(area.left, params.x) && same(area.top, params.y) &&
            same(area.width(), params.width) && same(area.height(), params.height)
        ) return
        params.x = area.left
        params.y = area.top
        params.width = area.width()
        params.height = area.height()
        val manager = getSystemService(WindowManager::class.java)
        if (current != null) hide("moved")
        pictureParams.x = page.left
        pictureParams.y = page.top
        pictureParams.width = page.width()
        pictureParams.height = page.height()
        params.flags = params.flags and LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        val view = DragOverlay(this, screen.height(), this)
        val pictureView = PictureView(this, Rect(page), view)
        // The picture goes in first, so that it lies below the layer that catches the finger.
        manager.addView(pictureView, pictureParams)
        picture = pictureView
        manager.addView(view, params)
        overlay = view
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        listenToAllApps(true)
        Proof.state = "active in Shorts"
        // An app that opened just before the filter was lifted sent no event. Look once more.
        requestCheck(SETTLE_MS)
    }

    private fun hide(reason: String) {
        Proof.state = "out of the way ($reason)"
        val manager = getSystemService(WindowManager::class.java)
        picture?.let {
            picture = null
            it.clear()
            manager.removeViewImmediate(it)
        }
        val view = overlay ?: return
        overlay = null
        main.removeCallbacks(restoreTouch)
        manager.removeViewImmediate(view)
        unregisterReceiver(screenOff)
        listenToAllApps(false)
    }

    private fun same(a: Int, b: Int) = abs(a - b) <= dp(4)

    /**
     * Android delivers no event at all when an app outside packageNames opens. So while the
     * overlay is up, and only then, the filter is lifted and window events of every app arrive.
     * They only trigger a check; nothing is read from them.
     */
    private fun listenToAllApps(all: Boolean) {
        val info = serviceInfo ?: return
        info.packageNames = if (all) null else arrayOf(YouTubeShorts.PACKAGE)
        serviceInfo = info
    }

    // --- The picture that moves with the finger ---

    override fun onFingerDown() = takePicture(retry = true)

    override fun onDragging() {
        picture?.invalidate()
    }

    /**
     * Android cancels every injected swipe while a real finger is down, so the video itself
     * cannot move during a drag. A picture of it moves instead. It lives in graphics memory
     * until the drag is over and is never saved or read.
     */
    private fun takePicture(retry: Boolean) {
        val view = picture ?: return
        if (Build.VERSION.SDK_INT < 34 || capturing || view.hasPicture) return
        val asked = SystemClock.uptimeMillis()
        capturing = true
        takeScreenshotOfWindow(feedWindow, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) {
                capturing = false
                val buffer = screenshot.hardwareBuffer
                val bitmap = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                buffer.close()
                Proof.lastPictureMs = SystemClock.uptimeMillis() - asked
                Proof.worstPictureMs = maxOf(Proof.worstPictureMs, Proof.lastPictureMs)
                if (bitmap == null) return
                // The finger may be gone again (a tap), or the feed may have closed.
                if (picture === view && overlay?.fingerDown == true) view.show(bitmap, feedBounds) else bitmap.recycle()
            }

            override fun onFailure(errorCode: Int) {
                capturing = false
                Proof.picturesFailed++
                // Android allows one picture per third of a second.
                if (retry && errorCode == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) {
                    main.postDelayed({ if (overlay?.fingerDown == true) takePicture(retry = false) }, PICTURE_RETRY_MS)
                }
            }
        })
    }

    // --- Sending touches to YouTube ---

    override fun onNext() {
        picture?.letGo()
        Proof.swipesSent++
        Proof.scrollEventsSinceSwipe = 0
        val view = overlay
        val started = SystemClock.uptimeMillis()
        swipe(SWIPE_FROM, SWIPE_TO) { finished ->
            // Cut off late, the swipe is already past half a page and the feed moves on by itself.
            if (finished || SystemClock.uptimeMillis() - started > SWIPE_MS * 2 / 3) {
                Proof.swipesFinished++
                Proof.swipes++
            } else {
                Proof.swipesCancelled++
                if (overlay === view) view?.refund()
            }
        }
    }

    override fun onPrevious() {
        picture?.letGo()
        Proof.backSwipes++
        swipe(SWIPE_TO, SWIPE_FROM) {}
    }

    /**
     * A short flick, always one page long, so a paging feed moves one video at most. It starts
     * in the uncovered button column. A touch belongs to the window it starts in, so the
     * overlay cannot catch it and never has to be switched off for a swipe.
     */
    private fun swipe(from: Float, to: Float, done: (Boolean) -> Unit) {
        val x = (area.right + screen.right - dp(EDGE_DP)) / 2f
        val path = Path().apply {
            moveTo(x, screen.height() * from)
            lineTo(x, screen.height() * to)
        }
        send(path, SWIPE_MS, done)
    }

    override fun onTap(x: Float, y: Float, liftedAt: Long) = passThrough(point(x, y), TAP_MS) { finished ->
        if (finished) {
            Proof.taps++
            Proof.lastTapDelayMs = SystemClock.uptimeMillis() - liftedAt
            Proof.worstTapDelayMs = maxOf(Proof.worstTapDelayMs, Proof.lastTapDelayMs)
        } else {
            Proof.tapsFailed++
        }
    }

    override fun onLongPress(x: Float, y: Float) = passThrough(point(x, y), LONG_PRESS_MS) {}

    override fun onSideways(x0: Float, y0: Float, x1: Float, y1: Float, durationMs: Long) {
        val path = Path().apply {
            moveTo(x0, y0)
            lineTo(maxOf(x1, 0f), maxOf(y1, 0f))
        }
        passThrough(path, durationMs.coerceIn(50, 500)) {}
    }

    private fun point(x: Float, y: Float) = Path().apply { moveTo(x, y) }

    /** Repeats a touch below the overlay, which is made untouchable for that moment. */
    private fun passThrough(path: Path, durationMs: Long, done: (Boolean) -> Unit) {
        val view = overlay ?: return
        setTouchable(view, false)
        sendBelow(view, path, durationMs, TRIES, done)
    }

    private fun sendBelow(view: DragOverlay, path: Path, durationMs: Long, tries: Int, done: (Boolean) -> Unit) {
        // If the system never answers, the overlay must still come back to a normal state.
        main.removeCallbacks(restoreTouch)
        main.postDelayed(restoreTouch, UNTOUCHABLE_DELAY_MS + durationMs + ANSWER_LIMIT_MS)
        view.caughtOwnTouch = false
        main.postDelayed({
            // If the overlay went away meanwhile, something else is on screen: drop the touch.
            if (overlay === view) send(path, durationMs) { finished ->
                when {
                    overlay !== view -> done(false)
                    // Android had not made the overlay untouchable yet. Our touch hit it instead.
                    view.caughtOwnTouch && tries > 1 -> sendBelow(view, path, durationMs, tries - 1, done)
                    else -> {
                        main.removeCallbacks(restoreTouch)
                        restoreTouch.run()
                        done(finished && !view.caughtOwnTouch)
                    }
                }
            }
        }, UNTOUCHABLE_DELAY_MS)
    }

    private val restoreTouch = Runnable { overlay?.let { setTouchable(it, true) } }

    private fun setTouchable(view: DragOverlay, touchable: Boolean) {
        view.passingThrough = !touchable
        params.flags = if (touchable) {
            params.flags and LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            params.flags or LayoutParams.FLAG_NOT_TOUCHABLE
        }
        getSystemService(WindowManager::class.java).updateViewLayout(view, params)
    }

    private fun send(path: Path, durationMs: Long, done: (Boolean) -> Unit) {
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        val callback = object : GestureResultCallback() {
            override fun onCompleted(description: GestureDescription) = done(true)
            override fun onCancelled(description: GestureDescription) = done(false)
        }
        if (!dispatchGesture(gesture, callback, main)) done(false)
    }

    companion object {
        /** Lets the main screen show the status and turn the service off. */
        var instance: HeavyService? = null
            private set

        private const val WINDOW_DELAY_MS = 50L
        private const val CONTENT_DELAY_MS = 300L
        private const val SETTLE_MS = 500L

        private const val EDGE_DP = 32
        private const val BUTTONS_DP = 76
        private const val TOP_DP = 96
        private const val SEEK_DP = 16
        private const val BOTTOM_DP = 48

        // Longer than half a page, so a paging feed moves on even if the phone stutters and
        // the flick's speed is lost. Up to one page it can still only move one video.
        private const val SWIPE_FROM = 0.85f
        private const val SWIPE_TO = 0.15f
        private const val SWIPE_MS = 150L
        private const val TAP_MS = 40L
        private const val LONG_PRESS_MS = 550L
        private const val TRIES = 3
        private const val PICTURE_RETRY_MS = 200L
        private const val UNTOUCHABLE_DELAY_MS = 32L
        private const val ANSWER_LIMIT_MS = 500L
    }
}
