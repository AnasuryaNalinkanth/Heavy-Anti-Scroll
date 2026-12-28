package app.heavy.feeds

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import app.heavy.Feed
import app.heavy.Feed.Sight
import app.heavy.anyOver
import app.heavy.cutAbove
import app.heavy.fills
import app.heavy.largest

/** Last seen working on a phone on 2026-12-28. */
object YouTubeShorts : Feed {
    override val key = "youtube"
    override val name = "YouTube Shorts"
    override val packages = listOf("com.google.android.youtube")
    override val reportsSwipes = true

    private const val ID = "com.google.android.youtube:id/"

    /** Comments, description and menus. They slide over the player inside the same window. */
    private val PANELS = arrayOf(
        ID + "app_engagement_panel",
        ID + "engagement_panel_content",
        ID + "design_bottom_sheet",
        ID + "bottom_sheet_list",
    )

    override fun look(root: AccessibilityNodeInfo, screen: Rect, page: Rect, touch: Rect): Sight {
        root.largest(ID + "reel_recycler", page) ?: return Sight.ABSENT
        if (!page.intersect(screen) || !page.fills(screen)) return Sight.ABSENT
        root.cutAbove(ID + "pivot_bar", page)
        if (root.anyOver(page, PANELS)) return Sight.COVERED
        touch.set(page)
        root.cutAbove(ID + "reel_time_bar", touch)
        return Sight.CLEAR
    }
}
