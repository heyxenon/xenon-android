package dev.xenon.plugins

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import dev.xenon.Notices
import dev.xenon.XenonApp
import dev.xenon.noticeIn
import dev.xenon.openXenon
import dev.xenon.said
import dev.xenon.shared.R
import dev.xenon.showsIn
import org.json.JSONArray
import org.json.JSONObject

// PluginNotice shows the notices Go asks for with "notify", with their
// buttons and reply box, and tells Go the person's answer.
object PluginNotice {
    private const val CHANNEL = "plugins"
    private const val PLUGIN = "plugin"
    private const val NOTICE = "notice"
    private const val BUTTON = "button"
    private const val TEXT = "text"

    // Each notice is told apart by its id as the tag, so many can show at once.
    // Its words may be Go's, and a button goes back to Go as Go wrote it.
    // It reports false when Android wouldn't show it, so Go can say why.
    fun show(context: Context, notice: JSONObject): Boolean {
        val id = notice.getString("id")
        val plugin = notice.optString("plugin")
        val notices = context.getSystemService(NotificationManager::class.java)
        val text = context.said(notice.optString("text"))
        val shown =
            context.noticeIn(
                CHANNEL,
                context.getString(R.string.plugins_title),
                NotificationManagerCompat.IMPORTANCE_DEFAULT
            )
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.said(notice.getString("title")))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(context.openXenon())
                .setAutoCancel(true)
        val buttons = notice.optJSONArray("buttons") ?: JSONArray()
        for (i in 0 until buttons.length()) {
            val button = buttons.getString(i)
            val press = answered(context, plugin, id, i).putExtra(BUTTON, button)
            shown.addAction(
                NotificationCompat.Action.Builder(
                    0,
                    context.said(button),
                    broadcast(context, press, PendingIntent.FLAG_IMMUTABLE)
                ).build()
            )
        }
        notice.optString("reply").ifEmpty { null }?.let { hint ->
            shown.addAction(
                replyAction(
                    context,
                    answered(context, plugin, id, buttons.length()),
                    context.said(hint)
                )
            )
        }
        if (!context.showsIn(CHANNEL)) return false
        notices.notify(id, Notices.PLUGIN, shown.build())
        return true
    }

    // Mutable, as Android adds the typed text to it.
    private fun replyAction(
        context: Context,
        reply: Intent,
        hint: String
    ): NotificationCompat.Action {
        val mutable = if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.S
        ) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        val box = RemoteInput.Builder(TEXT).setLabel(hint).build()
        return NotificationCompat.Action.Builder(
            0,
            context.getString(R.string.plugins_reply),
            broadcast(context, reply, mutable)
        )
            .addRemoteInput(box)
            .build()
    }

    // Each action's intent has its own data, the notice and the action's place, or Android hands every one the same intent.
    private fun answered(context: Context, plugin: String, id: String, action: Int) =
        Intent(context, Answered::class.java)
            .setData(Uri.fromParts("xenon", "$id/$action", null))
            .putExtra(PLUGIN, plugin)
            .putExtra(NOTICE, id)

    private fun broadcast(context: Context, intent: Intent, flags: Int) =
        PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or flags)

    // Answered hears a button pressed or a reply typed, and tells Go even for
    // a notice no plugin posted, such as a drafted reply's Send.
    class Answered : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val plugin = intent.getStringExtra(PLUGIN).orEmpty()
            val id = intent.getStringExtra(NOTICE).orEmpty()
            context.getSystemService(NotificationManager::class.java).cancel(id, Notices.PLUGIN)
            val answer = JSONObject().put("plugin", plugin).put("notice", id)
            intent.getStringExtra(BUTTON)?.let { answer.put("button", it) }
            RemoteInput.getResultsFromIntent(intent)?.getCharSequence(TEXT)?.let {
                answer.put("text", it.toString())
            }
            XenonApp.app.plugins.answer(answer)
        }
    }
}
