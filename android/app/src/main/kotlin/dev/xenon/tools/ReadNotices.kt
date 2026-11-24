package dev.xenon.tools

import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import dev.xenon.notices.NoticeListener
import dev.xenon.notices.replyAction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.json.JSONArray
import org.json.JSONObject

class ReadNotices(private val context: Context) : Tool {
    override val name = "read_notices"
    override val needs = listOf(NoticeListener.access)

    // Times read as the calendar tools give them, 2026-11-02 15:30.
    private val timeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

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
            .put("text", notice.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty())
            .put("kind", kind)
            .put("can_reply", canReply)
            .put("when", timeFormat.format(Instant.ofEpochMilli(sbn.postTime).atZone(ZoneId.systemDefault())))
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
