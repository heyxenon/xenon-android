package dev.xenon.tools.screen.touch

import android.view.accessibility.AccessibilityNodeInfo
import dev.xenon.devices.failure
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
        val element = screen.element(args.getString("ref"))
        val before = screen.latest
        press(screen, element)
        val result = screen.looked("Tapped ${element.ref} “${element.label}”")
        // A look that failed read nothing new to compare.
        val after = screen.latest
        if (after !==
            before
        ) {
            result.put(
                "checked",
                if (after == before) "no visible change" else "the screen changed"
            )
        }
        return result
    }

    companion object {
        // press clicks the element through its own action, and touches its
        // centre only when it can't click, as a picture or a game's button may
        // not. An element that has gone, from the screen or with its window,
        // fails rather than touching where it was.
        fun press(screen: ScreenService, element: ScreenContent.Element) {
            screen.failIfPermissionPrompt(element = element)
            screen.acting()
            val node = element.node
            val inFrontWindow = node.windowId == screen.rootInActiveWindow?.windowId
            if (!inFrontWindow || !node.refresh() ||
                !node.isVisibleToUser
            ) {
                throw failure("tools.element_gone", "element" to element.ref)
            }
            val centre = node.centreNow()
            screen.cursor.tap(centre)
            val clicked = node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            if (!clicked) screen.tap(centre)
        }
    }
}
