package dev.xenon.tools.screen.keys

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import dev.xenon.tools.Tool
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import org.json.JSONObject

class PressKey : Tool {
    override val name = "press_key"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val key = args.getString("key")
        screen.cursor.key(key)
        if (key == "enter") pressEnter(screen) else pressSystemKey(screen, key)
        return screen.settled().json()
    }

    private fun pressSystemKey(screen: ScreenService, key: String) {
        val action = systemKeys[key] ?: error("The key is back, home, recents or enter.")
        check(screen.performGlobalAction(action)) { "The phone refused the $key key." }
    }

    // pressEnter sends the focused field's enter action, such as send or search.
    private fun pressEnter(screen: ScreenService) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) error("Enter needs Android 11 or newer.")
        check(screen.focusedField().performAction(AccessibilityAction.ACTION_IME_ENTER.id)) { "The field has no enter action." }
    }

    private companion object {
        val systemKeys = mapOf("back" to GLOBAL_ACTION_BACK, "home" to GLOBAL_ACTION_HOME, "recents" to GLOBAL_ACTION_RECENTS)
    }
}
