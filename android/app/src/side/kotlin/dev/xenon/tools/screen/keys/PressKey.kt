package dev.xenon.tools.screen.keys

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import dev.xenon.devices.failure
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
        return screen.looked("Pressed $key")
    }

    private fun pressSystemKey(screen: ScreenService, key: String) {
        val action = systemKeys[key] ?: throw failure("tools.keys_allowed")
        if (!screen.performGlobalAction(action)) throw failure("tools.key_refused", "key" to key)
    }

    // pressEnter sends the focused field's enter action, such as send or search.
    private fun pressEnter(screen: ScreenService) {
        screen.acting()
        if (Build.VERSION.SDK_INT <
            Build.VERSION_CODES.R
        ) {
            throw failure("tools.enter_needs_android_11")
        }
        if (!screen.focusedField().performAction(AccessibilityAction.ACTION_IME_ENTER.id)) {
            throw failure(
                "tools.no_enter_action"
            )
        }
    }

    private companion object {
        val systemKeys =
            mapOf(
                "back" to GLOBAL_ACTION_BACK,
                "home" to GLOBAL_ACTION_HOME,
                "recents" to GLOBAL_ACTION_RECENTS
            )
    }
}
