package dev.xenon.tools.notices

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import dev.xenon.tools.Tool
import java.time.Duration
import org.json.JSONObject

class ActOnNotice(private val context: Context) : Tool {
    override val name = "act_on_notice"
    override val needs = listOf(NoticeListener.access(context))

    override fun run(args: JSONObject): JSONObject {
        val listener = checkNotNull(NoticeListener.connected)
        val key = args.getString("key")
        val notice =
            listener.activeNotifications.firstOrNull { it.key == key }?.notification
                ?: error("That notice is gone.")
        when (args.getString("do")) {
            "reply" -> reply(
                notice,
                args.optString("text").ifEmpty { error("A reply needs its text.") }
            )

            "press" -> press(
                notice,
                args.optString("button").ifEmpty { error("Pressing needs the button's words.") }
            )

            "dismiss" -> listener.cancelNotification(key)

            "snooze" ->
                if (Build.VERSION.SDK_INT <
                    Build.VERSION_CODES.O
                ) {
                    error("Snoozing needs Android 8.")
                } else {
                    listener.snoozeNotification(
                        key,
                        Duration.ofMinutes(args.optLong("minutes", 30)).toMillis()
                    )
                }
        }
        return JSONObject()
    }

    // reply fills the notice's reply box with text and sends it, as the app
    // would from its own reply button.
    private fun reply(notice: Notification, text: String) {
        val action = notice.replyAction ?: error("That notice has no reply box.")
        val boxes = action.replyBoxes.toTypedArray()
        val typed = Bundle()
        for (box in boxes) typed.putCharSequence(box.resultKey, text)
        val filled = Intent()
        RemoteInput.addResultsToIntent(boxes, filled, typed)
        action.actionIntent.send(context, 0, filled)
    }

    // press presses the notice's button with those words.
    private fun press(notice: Notification, button: String) {
        val action =
            notice.actions.orEmpty().firstOrNull {
                it.title.toString().equals(button, ignoreCase = true)
            }
                ?: error("That notice has no button “$button”.")
        action.actionIntent.send()
    }
}
