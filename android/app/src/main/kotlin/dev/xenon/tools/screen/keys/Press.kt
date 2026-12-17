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
import dev.xenon.devices.failure
import dev.xenon.tools.Tool
import dev.xenon.tools.media.pressMediaKey
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import org.json.JSONObject

// Press presses a TV's remote buttons, in order.
class Press(private val context: Context) : Tool {
    override val name = "press"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val keys = args.getJSONArray("keys")
        for (i in 0 until keys.length()) {
            // Each press lands on the screen the one before left, not mid-change.
            if (i > 0) Thread.sleep(BETWEEN_KEYS_MS)
            press(screen, keys.getString(i))
        }
        val did = "Pressed ${(0 until keys.length()).joinToString(", ") { keys.getString(it) }}"
        if (args.optBoolean("quick")) return JSONObject().put("did", did)
        return screen.looked(did)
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
            else -> throw failure("tools.not_a_button", "key" to key)
        }
    }

    private fun global(screen: ScreenService, action: Int, key: String) {
        if (!screen.performGlobalAction(action)) throw failure("tools.button_refused", "key" to key)
    }

    // Android 13 presses the arrows itself; before it, as on Fire TV, focus moves the way the arrow points.
    private fun arrow(screen: ScreenService, key: String) {
        if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.TIRAMISU
        ) {
            return global(screen, arrows.getValue(key), key)
        }
        val focused =
            screen.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: throw failure("tools.nothing_focused")
        try {
            if (key == "center" || key == "select") {
                if (!focused.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    throw failure(
                        "tools.cant_select"
                    )
                }
            } else {
                moveFocus(focused, key)
            }
        } finally {
            recycle(focused)
        }
    }

    private fun moveFocus(focused: AccessibilityNodeInfo, key: String) {
        val next = focused.focusSearch(directions.getValue(key))
        try {
            if (next == null || !next.isFocusable) throw failure("tools.focus_stuck", "key" to key)
            if (!next.performAction(AccessibilityNodeInfo.ACTION_FOCUS)) {
                throw failure(
                    "tools.focus_refused",
                    "key" to key
                )
            }
        } finally {
            next?.let(::recycle)
        }
    }

    // Before Android 10 a node read from the screen goes back to Android's pool, or the pool runs dry.
    @Suppress("DEPRECATION")
    private fun recycle(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) node.recycle()
    }

    // deleteLast removes the character before the cursor, as delete does while typing.
    private fun deleteLast(screen: ScreenService) {
        val field = screen.focusedField()
        if (field.isPassword) throw failure("tools.password_hidden")
        field.setText(field.held().dropLast(1))
    }

    private companion object {
        val arrows = mapOf(
            "up" to GLOBAL_ACTION_DPAD_UP,
            "down" to GLOBAL_ACTION_DPAD_DOWN,
            "left" to GLOBAL_ACTION_DPAD_LEFT,
            "right" to GLOBAL_ACTION_DPAD_RIGHT,
            "center" to GLOBAL_ACTION_DPAD_CENTER,
            "select" to GLOBAL_ACTION_DPAD_CENTER
        )
        const val BETWEEN_KEYS_MS = 150L
        val directions =
            mapOf(
                "up" to View.FOCUS_UP,
                "down" to View.FOCUS_DOWN,
                "left" to View.FOCUS_LEFT,
                "right" to View.FOCUS_RIGHT
            )
    }
}
