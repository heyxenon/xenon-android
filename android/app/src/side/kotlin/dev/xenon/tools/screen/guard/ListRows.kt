package dev.xenon.tools.screen.guard

import android.graphics.PointF
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import dev.xenon.tools.screen.ScreenService
import dev.xenon.tools.screen.read.ScreenContent

// Android takes fingers that stay on one tappable row of a list that only
// scrolls up and down as a tap on that row, however they move on it, so a
// sideways swipe or a pinch there would open the row. failIfTapsRow fails
// such a gesture instead.
// points are where the gesture touches: a swipe's ends, a pinch's centre.
fun ScreenService.failIfTapsRow(gesture: String, points: List<PointF>) {
    // Elements come parents first, so the last match is the innermost row.
    val row =
        read().elements.values.lastOrNull { "invoke" in it.actions && it.covers(points) } ?: return
    if (inUpDownList(row.node)) {
        error(
            "A $gesture there would tap “${row.label}”, as that list only scrolls up and down."
        )
    }
}

private fun ScreenContent.Element.covers(points: List<PointF>): Boolean {
    val bounds = Rect()
    node.getBoundsInScreen(bounds)
    return points.all { bounds.contains(it.x.toInt(), it.y.toInt()) }
}

// inUpDownList is whether the node sits in a list that scrolls up or down but
// not sideways.
private fun inUpDownList(node: AccessibilityNodeInfo): Boolean {
    var parent = node.parent
    while (parent != null) {
        val actions = parent.actionList.map { it.id }
        val upDown =
            AccessibilityAction.ACTION_SCROLL_UP.id in actions ||
                AccessibilityAction.ACTION_SCROLL_DOWN.id in actions
        val sideways =
            AccessibilityAction.ACTION_SCROLL_LEFT.id in actions ||
                AccessibilityAction.ACTION_SCROLL_RIGHT.id in actions
        if (upDown && !sideways) return true
        parent = parent.parent
    }
    return false
}
