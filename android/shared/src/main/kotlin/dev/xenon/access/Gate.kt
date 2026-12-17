package dev.xenon.access

import android.app.Activity
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import dev.xenon.Notices
import dev.xenon.noticeIn
import dev.xenon.shared.R
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

// NeedCard is Go's "Needs your OK" card: id names it in the answer, accesses
// are the app's for the one name Go asks for, such as both calendar permissions.
class NeedCard(val id: String, val accesses: List<Access>)

// Gate checks that a tool has what it needs. It never asks: a tool that lacks
// something fails with what it lacks, and Go shows the card that asks.
// screen is the activity the notice opens; call reaches Go.
class Gate(
    private val context: Context,
    private val screen: Class<out Activity>,
    private val call: (name: String, args: String) -> String
) {
    // asker asks from xenon's screen while it's in front; set on the main thread.
    var asker: Asker? = null

    // card is the card to show, or null; set on the main thread.
    var card by mutableStateOf<NeedCard?>(null)
        private set

    // name is the access as Go and the model read it, in the device's language.
    fun name(access: Access) = context.getString(access.what)

    fun allows(accesses: List<Access>) = accesses.all { it.granted(context) }

    // require fails as {"needs":[…]}, which Go reads to ask the person.
    fun require(needs: List<Access>) {
        val lacking = needs.filterNot { it.granted(context) }
        if (lacking.isEmpty()) return
        lacking.filterIsInstance<InFront>().firstOrNull()?.let {
            error(context.getString(it.askToOpen))
        }
        error(JSONObject().put("needs", JSONArray(lacking.map(::name).distinct())).toString())
    }

    // show takes Go's card, or null once it's gone; a card that comes while
    // xenon isn't in front leaves a notice leading back to it.
    fun show(card: NeedCard?) {
        this.card = card
        if (card == null || asker != null) clearNotice() else notice(card.accesses)
    }

    // answer tells Go the person's answer; Allow also opens the OS's own prompt or screen.
    fun answer(allow: Boolean) {
        val card = card ?: return
        if (allow) asker?.ask(card.accesses)
        val args = JSONObject().put("id", card.id).put("allow", allow).toString()
        thread { runCatching { call("need.answer", args) } }
    }

    fun clearNotice() {
        context.getSystemService(NotificationManager::class.java).cancel(Notices.ACCESS)
    }

    private fun notice(lacking: List<Access>) {
        val notices = context.getSystemService(NotificationManager::class.java)
        val open = Intent(context, screen)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        val notice =
            context.noticeIn(
                CHANNEL,
                context.getString(R.string.access_channel),
                NotificationManagerCompat.IMPORTANCE_DEFAULT
            )
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(lacking.needs))
                .setContentText(context.getString(R.string.access_tap))
                .setContentIntent(
                    PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE)
                )
                .setAutoCancel(true)
                .build()
        notices.notify(Notices.ACCESS, notice)
    }

    companion object {
        private const val CHANNEL = "access"
    }
}

// The person's sentence for what the list lacks, or a general one when it lacks several kinds.
val List<Access>.needs get() = map { it.needs }.distinct().singleOrNull() ?: R.string.access_needs
