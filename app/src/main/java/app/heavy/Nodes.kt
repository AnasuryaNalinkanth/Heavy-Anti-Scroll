package app.heavy

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** The largest visible node with this view ID, with its place on screen in [bounds]. */
fun AccessibilityNodeInfo.largest(id: String, bounds: Rect): AccessibilityNodeInfo? {
    bounds.setEmpty()
    var found: AccessibilityNodeInfo? = null
    val place = Rect()
    for (node in findAccessibilityNodeInfosByViewId(id)) {
        if (!node.isVisibleToUser) continue
        node.getBoundsInScreen(place)
        if (place.height() > bounds.height()) {
            bounds.set(place)
            found = node
        }
    }
    return found
}

/** A player fills most of the screen. Previews and small windows do not. */
fun Rect.fills(screen: Rect) = width() >= screen.width() * 0.9f && height() >= screen.height() * 0.6f

/** Is a node with one of these IDs lying over [page]? Closed panels can stay with little height. */
fun AccessibilityNodeInfo.anyOver(page: Rect, ids: Array<String>): Boolean {
    val bounds = Rect()
    return ids.any { largest(it, bounds) != null && bounds.intersect(page) && bounds.height() > page.height() / 10 }
}

/** Ends [area] above the node with this ID, if it is in the lower half. */
fun AccessibilityNodeInfo.cutAbove(id: String, area: Rect) {
    val bounds = Rect()
    if (largest(id, bounds) != null && bounds.top > area.centerY() && bounds.top < area.bottom) area.bottom = bounds.top
}
