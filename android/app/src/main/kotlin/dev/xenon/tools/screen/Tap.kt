package dev.xenon.tools.screen

import android.graphics.PointF
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import dev.xenon.tools.Tool
import org.json.JSONObject

class Tap : Tool {
    override val name = "tap"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val target = args.getString("ref")
        press(screen, target, screen.element(target))
        return screen.settled().json()
    }

    companion object {
        // press clicks the element through its own action, and touches its
        // centre only when it can't click, as a picture or a game's button may
        // not. An element that has gone, from the screen or with its window,
        // fails rather than touching where it was.
        fun press(screen: ScreenService, target: String, element: ScreenContent.Element) {
            screen.failIfPermissionPrompt(element = element)
            val node = element.node
            val inFrontWindow = node.windowId == screen.rootInActiveWindow?.windowId
            if (!inFrontWindow || !node.refresh() || !node.isVisibleToUser) error("$target is gone. Read the screen again.")
            val clicked = node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            if (!clicked) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                screen.tap(PointF(bounds.exactCenterX(), bounds.exactCenterY()))
            }
        }
    }
}
