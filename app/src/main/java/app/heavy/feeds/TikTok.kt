package app.heavy.feeds

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import app.heavy.Feed
import app.heavy.Feed.Sight
import app.heavy.cutAbove
import app.heavy.fills
import app.heavy.largest

/**
 * IDs from other projects' captures of TikTok 46.9 to 48.2, not yet from our own. Most other IDs
 * are scrambled anew in every version, the tab bar's too. Comments open in a window of their own.
 */
object TikTok : Feed {
    override val key = "tiktok"
    override val name = "TikTok"
    override val packages = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")

    // Some versions send no scroll events, so free swipes have to be counted by the overlay.
    override val reportsSwipes = false

    override fun look(root: AccessibilityNodeInfo, screen: Rect, page: Rect, touch: Rect): Sight {
        val id = "${root.packageName}:id/"
        if (root.largest(id + "view_rootview", touch) == null || !touch.fills(screen)) return Sight.ABSENT
        if (root.largest(id + "view_pager_layout_wrapper", page) == null) return Sight.ABSENT
        if (!page.intersect(screen) || !page.fills(screen)) return Sight.ABSENT
        touch.set(page)
        // The tab bar cannot be found by name. It lies in the last tenth of the screen.
        touch.bottom = minOf(touch.bottom, screen.bottom - screen.height() / 10)
        root.cutAbove(id + "video_seek_bar", touch)
        return Sight.CLEAR
    }
}
