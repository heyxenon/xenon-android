package dev.xenon.tools.screen.keys

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_DPAD_CENTER
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_DPAD_DOWN
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_DPAD_LEFT
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_DPAD_RIGHT
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_DPAD_UP
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME
import android.content.Context
import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import dev.xenon.tools.Tool
import dev.xenon.tools.media.pressMediaKey
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import dev.xenon.tools.screen.read.withPicture
import org.json.JSONObject

// Press presses a TV's remote buttons, in order.
class Press(private val context: Context) : Tool {
    override val name = "press"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val keys = args.getJSONArray("keys")
        for (i in 0 until keys.length()) press(screen, keys.getString(i))
        if (args.optBoolean("quick")) return JSONObject()
        return screen.withPicture(screen.settled())
    }

    private fun press(screen: ScreenService, key: String) {
        when (key) {
            "back" -> global(screen, GLOBAL_ACTION_BACK, key)
            "home" -> global(screen, GLOBAL_ACTION_HOME, key)
            "up", "down", "left", "right", "center", "select" -> arrow(screen, key)
            "play_pause" -> context.pressMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            "play" -> context.pressMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            "pause" -> context.pressMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
            "delete" -> deleteLast(screen)
            else -> error("xenon can't press $key on this TV.")
        }
    }

    private fun global(screen: ScreenService, action: Int, key: String) {
        check(screen.performGlobalAction(action)) { "The TV refused the $key button." }
    }

    // Android 13 presses the arrows itself; before it, focus moves the way the arrow points.
    private fun arrow(screen: ScreenService, key: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return global(screen, arrows.getValue(key), key)
        val focused = screen.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: error("Nothing on the TV's screen has focus.")
        val moved = if (key == "center" || key == "select") {
            focused.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } else {
            focused.focusSearch(directions.getValue(key))?.performAction(AccessibilityNodeInfo.ACTION_FOCUS) == true
        }
        check(moved) { "Nothing is $key of the focus." }
    }

    // deleteLast removes the character before the cursor, as delete does while typing.
    private fun deleteLast(screen: ScreenService) {
        val field = screen.focusedField()
        check(!field.isPassword) { "xenon can't see a password's characters: type it again with clear." }
        field.setText(field.held().dropLast(1))
    }

    private companion object {
        val arrows = mapOf(
            "up" to GLOBAL_ACTION_DPAD_UP,
            "down" to GLOBAL_ACTION_DPAD_DOWN,
            "left" to GLOBAL_ACTION_DPAD_LEFT,
            "right" to GLOBAL_ACTION_DPAD_RIGHT,
            "center" to GLOBAL_ACTION_DPAD_CENTER,
            "select" to GLOBAL_ACTION_DPAD_CENTER,
        )
        val directions = mapOf("up" to View.FOCUS_UP, "down" to View.FOCUS_DOWN, "left" to View.FOCUS_LEFT, "right" to View.FOCUS_RIGHT)
    }
}
