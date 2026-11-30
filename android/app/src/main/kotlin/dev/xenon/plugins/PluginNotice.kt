package dev.xenon.plugins

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import dev.xenon.Notices
import dev.xenon.XenonApp
import dev.xenon.openXenon
import dev.xenon.said
import dev.xenon.shared.R
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONArray
import org.json.JSONObject

// PluginNotice shows the notices Go's event "notify" carries, with their
// buttons and reply box, and tells Go the person's answer.
object PluginNotice {
    private const val CHANNEL = "plugins"
    private const val PLUGIN = "plugin"
    private const val NOTICE = "notice"
    private const val BUTTON = "button"
    private const val TEXT = "text"

    // Each action needs its own request code, or Android hands every one the same intent:
    // each notice takes the next block of codes, one per button and one for the reply.
    // Counting starts from the clock, so notices left from before xenon restarted keep theirs.
    private const val ACTIONS = 4 // Go allows 3 buttons, and the reply box
    private val noticesShown = AtomicInteger((System.currentTimeMillis() / 1000).toInt())

    // Each notice is told apart by its id as the tag, so many can show at once.
    // Its words may be Go's, and a button goes back to Go as Go wrote it.
    fun show(context: Context, body: String) {
        val notice = JSONObject(body)
        val id = notice.getString("id")
        val plugin = notice.optString("plugin")
        val notices = context.getSystemService(NotificationManager::class.java)
        notices.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.plugins_title), NotificationManager.IMPORTANCE_DEFAULT))
        val first = noticesShown.getAndIncrement() * ACTIONS
        val text = context.said(notice.optString("text"))
        val shown = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.said(notice.getString("title")))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(context.openXenon())
            .setAutoCancel(true)
        val buttons = notice.optJSONArray("buttons") ?: JSONArray()
        for (i in 0 until buttons.length()) {
            val button = buttons.getString(i)
            val press = answered(context, plugin, id).putExtra(BUTTON, button)
            shown.addAction(Notification.Action.Builder(null, context.said(button), broadcast(context, first + i, press, PendingIntent.FLAG_IMMUTABLE)).build())
        }
        notice.optString("reply").ifEmpty { null }?.let { hint ->
            shown.addAction(replyAction(context, first + buttons.length(), answered(context, plugin, id), context.said(hint)))
        }
        notices.notify(id, Notices.PLUGIN, shown.build())
    }

    // Mutable, as Android adds the typed text to it.
    private fun replyAction(context: Context, code: Int, reply: Intent, hint: String): Notification.Action {
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val box = RemoteInput.Builder(TEXT).setLabel(hint).build()
        return Notification.Action.Builder(null, context.getString(R.string.plugins_reply), broadcast(context, code, reply, mutable))
            .addRemoteInput(box)
            .build()
    }

    private fun answered(context: Context, plugin: String, id: String) =
        Intent(context, Answered::class.java).putExtra(PLUGIN, plugin).putExtra(NOTICE, id)

    private fun broadcast(context: Context, code: Int, intent: Intent, flags: Int) =
        PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or flags)

    // Answered hears a button pressed or a reply typed, and tells Go even for
    // a notice no plugin posted, such as a drafted reply's Send.
    class Answered : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val plugin = intent.getStringExtra(PLUGIN).orEmpty()
            val id = intent.getStringExtra(NOTICE).orEmpty()
            context.getSystemService(NotificationManager::class.java).cancel(id, Notices.PLUGIN)
            val answer = JSONObject().put("plugin", plugin).put("notice", id)
            intent.getStringExtra(BUTTON)?.let { answer.put("button", it) }
            RemoteInput.getResultsFromIntent(intent)?.getCharSequence(TEXT)?.let { answer.put("text", it.toString()) }
            XenonApp.app.plugins.answer(answer)
        }
    }
}
