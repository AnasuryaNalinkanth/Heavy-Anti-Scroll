package app.heavy.feeds

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * How to recognise the Shorts player. YouTube updates will break this file first.
 * The IDs come from other projects' captures of YouTube 21.4x to 21.50, not from our own.
 */
object YouTubeShorts {
    const val PACKAGE = "com.google.android.youtube"

    private const val ID = "$PACKAGE:id/"
    private const val PLAYER = ID + "reel_recycler"

    private const val SEEK_BAR = ID + "reel_time_bar"
    private const val PIVOT_BAR = ID + "pivot_bar"

    /** Comments, description and menus. They slide over the player inside the same window. */
    private val PANELS = arrayOf(
        ID + "app_engagement_panel",
        ID + "engagement_panel_content",
        ID + "design_bottom_sheet",
        ID + "bottom_sheet_list",
    )

    /**
     * Fills [page] with the area that moves when you swipe, and [out] with the part of it above
     * the seek bar, and returns null,
     * or returns the reason why Heavy must stay out of the way.
     */
    fun findPlayer(root: AccessibilityNodeInfo, screen: Rect, page: Rect, out: Rect): String? {
        if (!largestVisible(root, PLAYER, out)) return "no Shorts player"
        if (!out.intersect(screen)) return "player is off screen"
        if (out.width() < screen.width() * 0.9f || out.height() < screen.height() * 0.6f) {
            return "player is too small"
        }
        val bounds = Rect()
        for (id in PANELS) {
            // A closed panel can stay in the layout with little or no height.
            if (largestVisible(root, id, bounds) && bounds.intersect(out) &&
                bounds.height() > screen.height() * 0.1f
            ) return "a panel is open"
        }
        cutAbove(root, PIVOT_BAR, out)
        page.set(out)
        cutAbove(root, SEEK_BAR, out)
        return null
    }

    private fun cutAbove(root: AccessibilityNodeInfo, id: String, area: Rect) {
        val bounds = Rect()
        if (largestVisible(root, id, bounds) && bounds.top > area.centerY() && bounds.top < area.bottom) {
            area.bottom = bounds.top
        }
    }

    private fun largestVisible(root: AccessibilityNodeInfo, id: String, out: Rect): Boolean {
        out.setEmpty()
        val bounds = Rect()
        for (node in root.findAccessibilityNodeInfosByViewId(id)) {
            if (!node.isVisibleToUser) continue
            node.getBoundsInScreen(bounds)
            if (bounds.height() > out.height()) out.set(bounds)
        }
        return !out.isEmpty
    }
}
