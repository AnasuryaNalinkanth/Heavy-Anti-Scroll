package app.heavy

/**
 * Step 1 only: the fixed weight, and counters shown on the main screen so the proof can be
 * judged without a computer. Kept in memory, never saved, and holds no screen content.
 */
object Proof {
    /** Upward drag needed per video, in screen heights. */
    const val WEIGHT = 0.8f

    var state = "service not started"
    var absorbed = 0
    var swipesSent = 0
    var swipesFinished = 0
    var swipesCancelled = 0
    var backSwipes = 0
    var taps = 0
    var tapsFailed = 0
    var caughtOwnTouch = 0
    var lastTapDelayMs = 0L
    var worstTapDelayMs = 0L
    var scrollEventsSinceSwipe = 0
    var lastCheckMs = 0f

    fun report() = """
        State: $state
        Weight: $WEIGHT screen heights per video
        Drags absorbed: $absorbed
        Swipes sent / finished / cancelled: $swipesSent / $swipesFinished / $swipesCancelled
        Swipes back: $backSwipes
        Taps passed on / failed: $taps / $tapsFailed
        Added tap delay, last / worst: $lastTapDelayMs / $worstTapDelayMs ms
        Own touches caught by mistake: $caughtOwnTouch
        Scroll events after the last swipe: $scrollEventsSinceSwipe
        Last layout check: $lastCheckMs ms
    """.trimIndent()
}
