package dev.xenon.tools.notices

import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import dev.xenon.tools.Tool
import dev.xenon.tools.calendar.localTime
import org.json.JSONArray
import org.json.JSONObject

class ReadNotices(private val context: Context) : Tool {
    override val name = "read_notices"
    override val needs = listOf(NoticeListener.access(context))

    override fun run(args: JSONObject): JSONObject {
        val all = checkNotNull(NoticeListener.connected).activeNotifications
        val notices = JSONArray()
        for (sbn in all) {
            if (sbn.packageName == context.packageName || sbn.summarizes(all)) continue
            notices.put(describe(sbn))
        }
        return JSONObject().put("notices", notices)
    }

    // describe gives one notice in the words of the tool's description.
    private fun describe(sbn: StatusBarNotification): JSONObject {
        val notice = sbn.notification
        val title = notice.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        var text = notice.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        // A notice drawn with its own layout, such as Clock's timer, leaves the
        // title and text empty; the layout holds its words instead.
        if (title.isEmpty() && text.isEmpty()) text = layoutWords(notice).joinToString(" · ")
        return JSONObject()
            .put("key", sbn.key)
            .put("app", context.appName(sbn.packageName))
            .put("from", notice.sender ?: title)
            .put("title", title)
            .put("text", text)
            .put("kind", notice.kind)
            .put("can_reply", notice.replyAction != null)
            .put("when", localTime(sbn.postTime))
    }

    // layoutWords draws the notice's own layout, as the notification shade
    // would, and reads the words shown in it.
    private fun layoutWords(notice: Notification): List<String> {
        @Suppress("DEPRECATION") // still where a notice keeps its own layout
        val layout = notice.contentView ?: return emptyList()
        // Another app's layout can fail to draw in xenon; then it has no words.
        val drawn =
            runCatching { layout.apply(context, FrameLayout(context)) }.getOrNull()
                ?: return emptyList()
        return wordsIn(drawn).distinct()
    }

    private fun wordsIn(view: View): List<String> {
        if (view.visibility != View.VISIBLE) return emptyList()
        if (view is TextView) return listOfNotNull(view.text.toString().trim().ifEmpty { null })
        if (view !is ViewGroup) return emptyList()
        return (0 until view.childCount).flatMap { wordsIn(view.getChildAt(it)) }
    }
}

// appName is the app's name, or its package for one that has gone.
fun Context.appName(app: String): String = try {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(app, 0)).toString()
} catch (_: PackageManager.NameNotFoundException) {
    app
}

private val kinds = mapOf(
    Notification.CATEGORY_MESSAGE to "message",
    Notification.CATEGORY_CALL to "call",
    Notification.CATEGORY_MISSED_CALL to "missed",
    Notification.CATEGORY_EMAIL to "email",
    Notification.CATEGORY_EVENT to "event",
    Notification.CATEGORY_ALARM to "alarm",
    Notification.CATEGORY_REMINDER to "reminder"
)

// kind is what the notice is about, from its category; a chat or a reply box makes it a message.
val Notification.kind: String
    get() = kinds[category] ?: if (chatStyle != null || replyAction != null) "message" else "other"

// sender is who a chat's last message is from, or the conversation's name, when the app says.
val Notification.sender: String?
    get() = chatStyle?.messages?.lastOrNull()?.person?.name?.toString()
        ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()

private val Notification.chatStyle get() =
    NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(
        this
    )

// summarizes is true for a group's summary, which repeats the notices under it.
fun StatusBarNotification.summarizes(all: Array<out StatusBarNotification>) =
    NotificationCompat.isGroupSummary(notification) &&
        all.any { it !== this && it.groupKey == groupKey }
