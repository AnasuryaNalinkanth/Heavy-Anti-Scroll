package app.heavy

/** Counters for judging Heavy on a real phone. In memory only, and nothing about the content. */
object Stats {
    var state = "service not started"
    var absorbed = 0
    var swipesSent = 0
    var swipesCancelled = 0
    var movesSeen = 0

    /** Videos that went by while Heavy was out of the way although the feed was heavy. */
    var movesMissed = 0

    /** Why the overlay was removed, and how often. */
    val steppedAside = sortedMapOf<String, Int>()
    var taps = 0
    var tapsFailed = 0
    var caughtOwnTouch = 0
    var lastTapDelayMs = 0L
    var worstTapDelayMs = 0L
    var lastPictureMs = 0L
    var worstPictureMs = 0L
    var picturesFailed = 0
    var checks = 0
    var worstCheckMs = 0f
    var feedMs = 0L
    var feedCpuMs = 0L

    fun report() = """
        State: $state
        Drags absorbed: $absorbed
        Swipes sent / cut off: $swipesSent / $swipesCancelled, moves seen: $movesSeen, missed: $movesMissed
        Stepped aside: ${steppedAside.entries.joinToString { "${it.key} ${it.value}" }.ifEmpty { "never" }}
        Taps passed on / failed: $taps / $tapsFailed
        Added tap delay, last / worst: $lastTapDelayMs / $worstTapDelayMs ms
        Own touches caught by mistake: $caughtOwnTouch
        Picture ready after, last / worst: $lastPictureMs / $worstPictureMs ms, failed: $picturesFailed
        Layout checks: $checks, slowest ${"%.1f".format(worstCheckMs)} ms
        Time in feeds: ${feedMs / 1000} s, processor use ${"%.1f".format(if (feedMs == 0L) 0f else feedCpuMs * 100f / feedMs)}% of one core
    """.trimIndent()
}
