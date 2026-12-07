package dev.xenon.tools.screen.keys

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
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
        val typed = args.getString("text")
        val clear = args.optBoolean("clear")
        val whole = if (clear) typed else field.held() + typed
        if (!field.trySetText(whole) && !screen.keyboardTypes(typed, clear, field.held().length) && !screen.pastes(field, typed, clear)) {
            throw failure("tools.field_refused_text")
        }
        return screen.settled().json()
    }
}

// keyboardTypes types through the keyboard's own connection to the field,
// which reaches fields that refuse ACTION_SET_TEXT. Android 13 gives it to
// accessibility services.
private fun ScreenService.keyboardTypes(text: String, clear: Boolean, held: Int): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    val connection = inputMethod?.takeIf { it.currentInputStarted }?.currentInputConnection ?: return false
    if (clear) connection.performContextMenuAction(android.R.id.selectAll) else connection.setSelection(held, held)
    connection.commitText(text, 1, null)
    return true
}

// pastes pastes through the clipboard, for fields with neither, before Android 13.
private fun ScreenService.pastes(field: AccessibilityNodeInfo, text: String, clear: Boolean): Boolean {
    if (clear) field.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection(0, field.held().length))
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(text, text))
    return field.performAction(AccessibilityNodeInfo.ACTION_PASTE)
}

// held is the text the field holds. A password field only shows dots, and a
// hint isn't text, so neither counts.
fun AccessibilityNodeInfo.held(): String {
    if (isPassword || AccessibilityNodeInfoCompat.wrap(this).isShowingHintText) return ""
    return text?.toString().orEmpty()
}

// setText puts text in the field, with the cursor at its end as after typing.
fun AccessibilityNodeInfo.setText(text: String) {
    if (!trySetText(text)) throw failure("tools.field_refused_text")
}

private fun AccessibilityNodeInfo.trySetText(text: String): Boolean {
    val set = performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) })
    if (set) performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection(text.length, text.length))
    return set
}

private fun selection(start: Int, end: Int) = Bundle().apply {
    putInt(ACTION_ARGUMENT_SELECTION_START_INT, start)
    putInt(ACTION_ARGUMENT_SELECTION_END_INT, end)
}
