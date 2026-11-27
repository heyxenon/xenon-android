package dev.xenon.tools.screen.touch

import android.view.accessibility.AccessibilityNodeInfo
import dev.xenon.tools.Tool
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import dev.xenon.tools.screen.guard.failIfPermissionPrompt
import dev.xenon.tools.screen.read.ScreenContent
import dev.xenon.tools.screen.read.centreNow
import org.json.JSONObject

class Tap : Tool {
    override val name = "tap"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        press(screen, screen.element(args.getString("ref")))
        return screen.settled().json()
    }

    companion object {
        // press clicks the element through its own action, and touches its
        // centre only when it can't click, as a picture or a game's button may
        // not. An element that has gone, from the screen or with its window,
        // fails rather than touching where it was.
        fun press(screen: ScreenService, element: ScreenContent.Element) {
            screen.failIfPermissionPrompt(element = element)
            val node = element.node
            val inFrontWindow = node.windowId == screen.rootInActiveWindow?.windowId
            if (!inFrontWindow || !node.refresh() || !node.isVisibleToUser) error("${element.ref} is gone. Read the screen again.")
            val centre = node.centreNow()
            screen.cursor.tap(centre)
            val clicked = node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            if (!clicked) screen.tap(centre)
        }
    }
}
