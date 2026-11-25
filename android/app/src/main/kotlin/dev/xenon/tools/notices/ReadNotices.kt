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

    private val kinds = mapOf(
        Notification.CATEGORY_MESSAGE to "message",
        Notification.CATEGORY_CALL to "call",
        Notification.CATEGORY_MISSED_CALL to "missed",
        Notification.CATEGORY_EMAIL to "email",
        Notification.CATEGORY_EVENT to "event",
        Notification.CATEGORY_ALARM to "alarm",
        Notification.CATEGORY_REMINDER to "reminder",
    )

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
        val chat = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notice)
        val sender = chat?.messages?.lastOrNull()?.person?.name
        val canReply = notice.replyAction != null
        val kind = when {
            notice.category in kinds -> kinds.getValue(notice.category)
            chat != null || canReply -> "message"
            else -> "other"
        }
        return JSONObject()
            .put("key", sbn.key)
            .put("app", appName(sbn.packageName))
            .put("from", sender ?: title)
            .put("title", title)
            .put("text", text)
            .put("kind", kind)
            .put("can_reply", canReply)
            .put("when", localTime(sbn.postTime))
    }

    // layoutWords draws the notice's own layout, as the notification shade
    // would, and reads the words shown in it.
    private fun layoutWords(notice: Notification): List<String> {
        @Suppress("DEPRECATION") // still where a notice keeps its own layout
        val layout = notice.contentView ?: return emptyList()
        // Another app's layout can fail to draw in xenon; then it has no words.
        val drawn = runCatching { layout.apply(context, FrameLayout(context)) }.getOrNull() ?: return emptyList()
        return wordsIn(drawn).distinct()
    }

    private fun wordsIn(view: View): List<String> {
        if (view.visibility != View.VISIBLE) return emptyList()
        if (view is TextView) return listOfNotNull(view.text.toString().trim().ifEmpty { null })
        if (view !is ViewGroup) return emptyList()
        return (0 until view.childCount).flatMap { wordsIn(view.getChildAt(it)) }
    }

    // appName is the app's name. Apps outside the launcher stay hidden from
    // xenon, so those go by their package.
    private fun appName(app: String): String {
        val packages = context.packageManager
        return try {
            packages.getApplicationLabel(packages.getApplicationInfo(app, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            app
        }
    }

    // summarizes is true for a group's summary, which repeats the notices under it.
    private fun StatusBarNotification.summarizes(all: Array<StatusBarNotification>) =
        NotificationCompat.isGroupSummary(notification) && all.any { it !== this && it.groupKey == groupKey }
}
