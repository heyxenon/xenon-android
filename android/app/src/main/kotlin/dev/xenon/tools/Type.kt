package dev.xenon.tools

import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT
import android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT
import android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE
import androidx.core.os.bundleOf
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import dev.xenon.accessibility.ScreenAccess
import dev.xenon.accessibility.ScreenService
import org.json.JSONObject

class Type : Tool {
    override val name = "type"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val field = focusedField(screen)
        setText(field, textAfterTyping(field, args.getString("text"), args.optBoolean("clear")))
        return screen.settled().json()
    }

    private fun focusedField(screen: ScreenService): AccessibilityNodeInfo {
        val field = screen.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (field == null || !field.isEditable) error("No text field is focused. Tap one first.")
        return field
    }

    // textAfterTyping adds the typed text to what the field holds. A password
    // field only shows dots, and a hint isn't text, so typing there replaces it.
    private fun textAfterTyping(field: AccessibilityNodeInfo, typed: String, clear: Boolean): String {
        if (clear || field.isPassword || AccessibilityNodeInfoCompat.wrap(field).isShowingHintText) return typed
        return field.text?.toString().orEmpty() + typed
    }

    // setText puts text in the field, with the cursor at its end as after typing.
    private fun setText(field: AccessibilityNodeInfo, text: String) {
        val set = field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundleOf(ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE to text))
        check(set) { "The field refused the text." }
        val end = bundleOf(ACTION_ARGUMENT_SELECTION_START_INT to text.length, ACTION_ARGUMENT_SELECTION_END_INT to text.length)
        field.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, end)
    }
}
