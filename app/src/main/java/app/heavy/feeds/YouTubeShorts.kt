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

    /** Things at the bottom that must stay uncovered. */
    private val BOTTOM_BARS = arrayOf(ID + "reel_time_bar", ID + "pivot_bar")

    /** Comments, description and menus. They slide over the player inside the same window. */
    private val PANELS = arrayOf(
        ID + "app_engagement_panel",
        ID + "engagement_panel_content",
        ID + "design_bottom_sheet",
        ID + "bottom_sheet_list",
    )

    /**
     * Fills [out] with the player's area above the bottom bars and returns null,
     * or returns the reason why Heavy must stay out of the way.
     */
    fun findPlayer(root: AccessibilityNodeInfo, screen: Rect, out: Rect): String? {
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
        for (id in BOTTOM_BARS) {
            if (largestVisible(root, id, bounds) && bounds.top > out.centerY() && bounds.top < out.bottom) {
                out.bottom = bounds.top
            }
        }
        return null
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
