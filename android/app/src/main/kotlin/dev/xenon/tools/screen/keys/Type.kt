package dev.xenon.tools.screen.keys

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT
import android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT
import android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import dev.xenon.devices.failure
import dev.xenon.tools.Tool
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import dev.xenon.tools.screen.read.centreNow
import org.json.JSONObject

class Type : Tool {
    override val name = "type"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val field = screen.focusedField()
        screen.cursor.type(field.centreNow())
        setText(field, textAfterTyping(field, args.getString("text"), args.optBoolean("clear")))
        return screen.settled().json()
    }

    // textAfterTyping adds the typed text to what the field holds. A password
    // field only shows dots, and a hint isn't text, so typing there replaces it.
    private fun textAfterTyping(field: AccessibilityNodeInfo, typed: String, clear: Boolean): String {
        if (clear || field.isPassword || AccessibilityNodeInfoCompat.wrap(field).isShowingHintText) return typed
        return field.text?.toString().orEmpty() + typed
    }

    // setText puts text in the field, with the cursor at its end as after typing.
    private fun setText(field: AccessibilityNodeInfo, text: String) {
        val set = field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) })
        if (!set) throw failure("tools.field_refused_text")
        val end = Bundle().apply {
            putInt(ACTION_ARGUMENT_SELECTION_START_INT, text.length)
            putInt(ACTION_ARGUMENT_SELECTION_END_INT, text.length)
        }
        field.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, end)
    }
}
