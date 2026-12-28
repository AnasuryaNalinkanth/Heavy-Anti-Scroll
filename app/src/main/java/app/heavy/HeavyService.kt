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
import android.os.Process
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import java.io.FileDescriptor
import java.io.PrintWriter
import kotlin.math.abs

class HeavyService : AccessibilityService(), DragOverlay.Listener {

    private val main = Handler(Looper.getMainLooper())
    private val check = Runnable { evaluate() }
    private var checkAt = 0L

    private lateinit var store: Store
    private var feeds = emptyList<Feed>()

    /** The feed that is open. It stays set while comments or a menu cover the video. */
    private var feed: Feed? = null
    private val counter = MoveCounter()
    private var countedAt = 0L
    private var enteredAt = 0L
    private var cpuAtEntry = 0L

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
        override fun onReceive(context: Context, intent: Intent) = leaveFeed("screen off")
    }

    // --- Lifecycle ---

    override fun onServiceConnected() {
        instance = this
        store = Store(this)
        applySettings()
        for (p in arrayOf(params, pictureParams)) {
            p.gravity = Gravity.TOP or Gravity.LEFT
            if (Build.VERSION.SDK_INT >= 30) {
                p.fitInsetsTypes = 0
                p.layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        requestCheck(0)
    }

    /** The main screen calls this after every change. */
    fun applySettings() {
        leaveFeed("waiting for a feed")
        feeds = Feed.ALL.filter(store::isOn)
        listenTo(allApps = false)
    }

    fun weight() = store.weight(feed != null)

    override fun onInterrupt() = leaveFeed("interrupted")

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
        writer.println("    Weight: ${weight()} of ${store.freeSwipes + store.swipesToStop}, today ${store.today()}\n" + Stats.report())

    private fun shutDown() {
        leaveFeed("service off")
        main.removeCallbacksAndMessages(null)
        instance = null
    }

    // --- When to look at the screen ---

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        when (event.eventType) {
            // Any app: something opened, closed or moved. React quickly.
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> requestCheck(WINDOW_DELAY_MS)
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                val open = feed ?: return requestCheck(CONTENT_DELAY_MS)
                if (event.packageName?.toString() !in open.packages) return
                val now = SystemClock.uptimeMillis()
                // Instagram keeps a hidden copy of its pager, which also reports scrolling.
                if (overlay == null && event.source?.isVisibleToUser == false) return
                counter.scrolled(now, event.fromIndex, event.itemCount, event.scrollDeltaX, event.scrollDeltaY)
                requestCheck(MoveCounter.QUIET_MS + 50)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val open = feed
                if (open != null && event.packageName?.toString() !in open.packages) return
                // Progress bars and captions change all the time. Only new or removed parts matter.
                val types = event.contentChangeTypes
                if (types == AccessibilityEvent.CONTENT_CHANGE_TYPE_UNDEFINED || types and STRUCTURE != 0) {
                    requestCheck(CONTENT_DELAY_MS)
                }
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
            val found = locate()
            when (sight) {
                Feed.Sight.ABSENT -> leaveFeed(reason)
                Feed.Sight.COVERED -> hide(reason)
                Feed.Sight.CLEAR -> if (found != null) inFeed(found)
            }
        } catch (e: RuntimeException) {
            // Windows and nodes can vanish while we look at them. Unsure means out of the way.
            hide("check failed: ${e.javaClass.simpleName}")
        }
        Stats.checks++
        Stats.worstCheckMs = maxOf(Stats.worstCheckMs, (System.nanoTime() - started) / 1_000_000f)
    }

    /** What the last [locate] saw, and why. */
    private var sight = Feed.Sight.ABSENT
    private var reason = ""

    private fun see(what: Feed.Sight, why: String): Feed? {
        sight = what
        reason = why
        return null
    }

    /** Returns the feed that can be covered, with [page] and [area] filled in, or null. */
    private fun locate(): Feed? {
        readScreenSize()
        covered.clear()
        // Windows come front to back. Only the frontmost app may be the feed.
        for (window in windows) {
            if (window.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            if (window.type == AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER) {
                return see(Feed.Sight.ABSENT, "split screen")
            }
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION || window.isInPictureInPictureMode) {
                window.getBoundsInScreen(other)
                covered.add(Rect(other))
                continue
            }
            val root = window.root ?: return see(Feed.Sight.ABSENT, "app window not readable")
            val app = root.packageName?.toString()
            val found = feeds.find { app in it.packages }
            if (found == null) return see(Feed.Sight.ABSENT, "no feed app in front")
            when (found.look(root, screen, page, area)) {
                Feed.Sight.ABSENT -> return see(Feed.Sight.ABSENT, "no video feed in ${found.name}")
                Feed.Sight.COVERED -> return see(Feed.Sight.COVERED, "a panel is open in ${found.name}")
                Feed.Sight.CLEAR -> Unit
            }
            feedWindow = window.id
            window.getBoundsInScreen(feedBounds)
            shrinkToVideo()
            covered.forEach(::makeRoomFor)
            if (area.isEmpty) return see(Feed.Sight.ABSENT, "no room for the overlay")
            // Keyboard, notification shade, incoming call, lock screen, floating video.
            // Small floating things, such as an edge handle, must not open a way around Heavy.
            for (rect in covered) {
                if (rect.width() * rect.height() < screen.width() * screen.height() / SMALL_PART) continue
                if (Rect.intersects(rect, area)) return see(Feed.Sight.COVERED, "something is on top")
            }
            sight = Feed.Sight.CLEAR
            return found
        }
        return see(Feed.Sight.ABSENT, "no app window")
    }

    // --- In and out of a feed ---

    @SuppressLint("UnspecifiedRegisterReceiverFlag") // Screen off is sent only by the system.
    private fun inFeed(found: Feed) {
        val now = SystemClock.uptimeMillis()
        if (feed != found) {
            leaveFeed("changing feeds")
            feed = found
            store.enterFeed()
            counter.open(now)
            enteredAt = now
            cpuAtEntry = Process.getElapsedCpuTime()
            registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
            listenTo(allApps = true)
            // An app that opened just before the filter was lifted sent no event. Look once more.
            requestCheck(SETTLE_MS)
        }
        if (counter.pending) {
            val move = counter.settle(now, page.height())
            if (move != 0) Stats.movesSeen++
            if (counter.pending) requestCheck(MoveCounter.QUIET_MS)
            // With the overlay up, swipes are counted when they are sent.
            if (overlay == null) {
                if (move > 0) {
                    if (store.beyondFree() >= 0f) Stats.movesMissed++
                    store.countSwipe()
                    countedAt = now
                } else if (move < 0 && now - countedAt < UNDO_MS) {
                    store.uncountSwipe() // Pulled, held and let go: it slid back, so it was no swipe.
                    countedAt = 0L
                }
            }
        }
        if (store.beyondFree() < 0f && found.reportsSwipes) {
            hide("${found.name}, free swipes")
        } else {
            show(found)
        }
    }

    private fun leaveFeed(why: String) {
        hide(why)
        if (feed == null) return
        feed = null
        store.stillInFeed() // The time away starts now.
        Stats.feedMs += SystemClock.uptimeMillis() - enteredAt
        Stats.feedCpuMs += Process.getElapsedCpuTime() - cpuAtEntry
        unregisterReceiver(screenOff)
        listenTo(allApps = false)
    }

    /** Leaves the button column, the seek bar, the top bar and the back-gesture edges free. */
    private fun shrinkToVideo() {
        // Close to the full stop the buttons and the top bar are covered as well, or a drag that
        // starts there would still scroll. Taps on them are passed on like any other.
        val all = store.nearlyStopped()
        area.left = maxOf(area.left, screen.left + dp(if (all) THIN_EDGE_DP else EDGE_DP))
        area.right = minOf(area.right, screen.right - dp(if (all) THIN_EDGE_DP else BUTTONS_DP))
        area.top = maxOf(area.top, screen.top + dp(if (all) STATUS_BAR_DP else TOP_DP))
        // Swipes forward start in the gap above the seek bar. At the full stop none are sent.
        val gap = if (store.required().isInfinite()) 0 else dp(SEEK_DP)
        area.bottom = minOf(area.bottom - gap, screen.bottom - dp(BOTTOM_DP))
    }

    /**
     * The status bar, a notification that pops up or a call banner only takes a strip at the top,
     * and its height differs per phone. The overlay goes below it instead of giving up.
     */
    private fun makeRoomFor(strip: Rect) {
        if (strip.top <= screen.top && strip.bottom <= screen.height() / 4) area.top = maxOf(area.top, strip.bottom)
        if (strip.bottom >= screen.bottom && strip.top >= screen.height() * 3 / 4) area.bottom = minOf(area.bottom, strip.top)
    }

    @Suppress("DEPRECATION") // The replacement needs API 30.
    private fun readScreenSize() {
        val metrics = DisplayMetrics()
        getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(metrics)
        screen.set(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    // --- The overlay ---

    private fun show(found: Feed) {
        val current = overlay
        current?.required = store.required()
        if (current != null && page == picture?.page && same(area.left, params.x) && same(area.top, params.y) &&
            same(area.width(), params.width) && same(area.height(), params.height)
        ) return
        if (current != null && (current.fingerDown || picture?.flying == true)) return requestCheck(SETTLE_MS)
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
        view.required = store.required()
        Stats.state = "active in ${found.name}"
    }

    private fun hide(why: String) {
        Stats.state = "out of the way ($why)"
        val manager = getSystemService(WindowManager::class.java)
        picture?.let {
            picture = null
            it.clear()
            manager.removeViewImmediate(it)
        }
        val view = overlay ?: return
        overlay = null
        Stats.steppedAside.merge(why, 1, Int::plus)
        main.removeCallbacks(restoreTouch)
        manager.removeViewImmediate(view)
    }

    private fun same(a: Int, b: Int) = abs(a - b) <= dp(4)

    /**
     * Android delivers no event at all when an app outside packageNames opens. So while a feed is
     * open, and only then, the filter is lifted and window events of every app arrive. They only
     * trigger a check; nothing is read from them.
     */
    private fun listenTo(allApps: Boolean) {
        val info = serviceInfo ?: return
        info.packageNames = when {
            allApps -> null
            // An empty list would mean every app, so with all switches off Heavy listens to itself.
            feeds.isEmpty() -> arrayOf(packageName)
            else -> feeds.flatMap { it.packages }.toTypedArray()
        }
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
                Stats.lastPictureMs = SystemClock.uptimeMillis() - asked
                Stats.worstPictureMs = maxOf(Stats.worstPictureMs, Stats.lastPictureMs)
                if (bitmap == null) return
                // The finger may be gone again (a tap), or the feed may have closed.
                if (picture === view && overlay?.fingerDown == true) view.show(bitmap, feedBounds) else bitmap.recycle()
            }

            override fun onFailure(errorCode: Int) {
                capturing = false
                Stats.picturesFailed++
                // Android allows one picture per third of a second.
                if (retry && errorCode == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) {
                    main.postDelayed({ if (overlay?.fingerDown == true) takePicture(retry = false) }, PICTURE_RETRY_MS)
                }
            }
        })
    }

    // --- Sending touches to the app below ---

    override fun onNext() {
        picture?.letGo()
        Stats.swipesSent++
        val view = overlay
        swipe(SWIPE_FROM, SWIPE_TO) { finished ->
            if (finished) {
                store.countSwipe()
                overlay?.required = store.required()
                requestCheck(SETTLE_MS)
            } else {
                Stats.swipesCancelled++
                if (overlay === view) view?.refund()
            }
        }
    }

    override fun onPrevious() {
        picture?.letGo()
        swipe(SWIPE_TO, SWIPE_FROM) {}
    }

    /**
     * A short flick, never longer than a page, so a paging feed moves one video at most. A touch
     * belongs to the window it starts in. So it starts beside the overlay, in the button column,
     * and the overlay can stay in place and keep catching the finger. When the column is covered
     * as well, a swipe forward starts in the narrow gap above the seek bar. Swiping back has no
     * such gap and is passed through like a tap.
     */
    private fun swipe(from: Float, to: Float, done: (Boolean) -> Unit) {
        val x = screen.right - dp((BUTTONS_DP + EDGE_DP) / 2).toFloat()
        val columnCovered = x < params.x + params.width
        val forward = from > to
        val start = if (columnCovered && forward) {
            params.y + params.height + dp(SEEK_DP) / 2f
        } else {
            page.top + page.height() * from
        }
        val path = Path().apply {
            moveTo(x, start)
            lineTo(x, page.top + page.height() * to)
        }
        if (columnCovered && !forward) passThrough(path, SWIPE_MS, done) else send(path, SWIPE_MS, done)
    }

    override fun onTap(x: Float, y: Float, liftedAt: Long) = passThrough(point(x, y), TAP_MS) { finished ->
        if (finished) {
            Stats.taps++
            Stats.lastTapDelayMs = SystemClock.uptimeMillis() - liftedAt
            Stats.worstTapDelayMs = maxOf(Stats.worstTapDelayMs, Stats.lastTapDelayMs)
        } else {
            Stats.tapsFailed++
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
        val started = SystemClock.uptimeMillis()
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        val callback = object : GestureResultCallback() {
            override fun onCompleted(description: GestureDescription) = done(true)

            // Cut off late, a swipe is already past half a page and the feed moves on by itself.
            override fun onCancelled(description: GestureDescription) =
                done(durationMs == SWIPE_MS && SystemClock.uptimeMillis() - started > LATE_MS)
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
        private const val UNDO_MS = 2500L

        private const val STRUCTURE = AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE or
            AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED or
            AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED

        /** Windows smaller than this part of the screen do not count as covering the video. */
        private const val SMALL_PART = 25

        private const val EDGE_DP = 32
        private const val THIN_EDGE_DP = 12
        private const val STATUS_BAR_DP = 40
        private const val BUTTONS_DP = 76
        private const val TOP_DP = 96
        private const val SEEK_DP = 16
        private const val BOTTOM_DP = 48

        // Longer than half a page, so a paging feed moves on even if the phone stutters and
        // the flick's speed is lost. Up to one page it can still only move one video.
        private const val SWIPE_FROM = 0.85f
        private const val SWIPE_TO = 0.15f
        private const val SWIPE_MS = 150L
        private const val LATE_MS = 130L
        private const val TAP_MS = 40L
        private const val LONG_PRESS_MS = 550L
        private const val TRIES = 3
        private const val PICTURE_RETRY_MS = 200L
        private const val UNTOUCHABLE_DELAY_MS = 32L
        private const val ANSWER_LIMIT_MS = 500L
    }
}
