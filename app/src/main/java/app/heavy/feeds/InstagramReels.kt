package app.heavy.feeds

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import app.heavy.Feed
import app.heavy.Feed.Sight
import app.heavy.anyOver
import app.heavy.cutAbove
import app.heavy.fills
import app.heavy.largest

/**
 * IDs from other projects' captures of Instagram 440 to 458, not yet from our own. The pager
 * also exists, hidden, on most other screens, so it only counts when it is visible and large.
 * Stories use another viewer (reel_viewer_root) and are not matched.
 */
object InstagramReels : Feed {
    override val key = "instagram"
    override val name = "Instagram Reels"
    override val packages = listOf("com.instagram.android")
    override val reportsSwipes = true

    private const val ID = "com.instagram.android:id/"

    /** Comments, sharing and menus. They slide over the player inside the same window. */
    private val PANELS = arrayOf(
        ID + "bottom_sheet_container",
        ID + "direct_private_share_container_view",
        ID + "action_sheet_container",
    )

    override fun look(root: AccessibilityNodeInfo, screen: Rect, page: Rect, touch: Rect): Sight {
        if (root.largest(ID + "clips_viewer_view_pager", page) == null) return Sight.ABSENT
        if (!page.intersect(screen) || !page.fills(screen)) return Sight.ABSENT
        root.cutAbove(ID + "tab_bar", page)
        if (root.anyOver(page, PANELS)) return Sight.COVERED
        touch.set(page)
        root.cutAbove(ID + "scrubber", touch)
        root.cutAbove(ID + "reply_bar_container", touch) // A reel opened from a chat.
        return Sight.CLEAR
    }
}
