package dev.xenon.tools

import android.view.accessibility.AccessibilityNodeInfo
import dev.xenon.accessibility.ScreenAccess
import dev.xenon.accessibility.ScreenService
import org.json.JSONObject

class Tap : Tool {
    override val name = "tap"
    override val needs = listOf(ScreenAccess)

    // run clicks the element through its own action, and touches its centre
    // only when it can't click, as a picture or a game's button may not.
    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val element = screen.element(args.getString("ref"))
        val clicked = element.node.isClickable && element.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (!clicked) screen.tap(element.centre)
        return screen.settled().json()
    }
}
