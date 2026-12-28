package app.heavy

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import app.heavy.feeds.InstagramReels
import app.heavy.feeds.TikTok
import app.heavy.feeds.YouTubeShorts

/** One app's rules for recognising its feed. Each app has its own file, because updates break them. */
interface Feed {
    val key: String
    val name: String
    val packages: List<String>

    /** Does the app send scroll events, from which free swipes can be counted without an overlay? */
    val reportsSwipes: Boolean

    /**
     * Looks for the feed's player. If it is there, fills [page] with the area that moves when
     * you swipe and [touch] with the part of it where a drag means scrolling.
     */
    fun look(root: AccessibilityNodeInfo, screen: Rect, page: Rect, touch: Rect): Sight

    enum class Sight { ABSENT, COVERED, CLEAR }

    companion object {
        val ALL = listOf(YouTubeShorts, InstagramReels, TikTok)
    }
}
