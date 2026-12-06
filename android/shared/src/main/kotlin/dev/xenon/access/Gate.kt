package dev.xenon.access

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.xenon.Notices
import dev.xenon.shared.R

// Gate checks that a tool has what it needs. It never waits: it asks the
// person, or leaves a notice when xenon isn't on screen, and fails at once.
// The model tries again once the person taps Continue. screen is the activity
// the notice opens.
class Gate(private val context: Context, private val screen: Class<out Activity>) {
    private val main = Handler(Looper.getMainLooper())

    // asker asks from xenon's screen while it's in front; set on the main thread.
    var asker: Asker? = null

    // missing is what the last tool lacked, for the Continue button.
    var missing by mutableStateOf(emptyList<Access>())
        private set

    // waitingToAsk is whether a tool lacked something while xenon was in the
    // background, for its screen to ask once when it next comes to the front.
    // Set and cleared on the main thread.
    var waitingToAsk = false

    fun require(needs: List<Access>) {
        val lacking = needs.filterNot { it.granted(context) }
        if (lacking.isEmpty()) return
        main.post {
            missing = lacking
            val asker = asker
            if (asker != null) {
                asker.ask(lacking)
            } else {
                waitingToAsk = true
                notice(lacking)
            }
        }
        val inFront = lacking.filterIsInstance<InFront>().firstOrNull()
        if (inFront != null) error(context.getString(inFront.askToOpen))
        var reason = "xenon needs ${lacking.what(context)}."
        for (setting in lacking.filterIsInstance<Setting>()) {
            val hint = setting.hint(context)
            if (hint.isNotEmpty()) reason += " $hint"
        }
        error("$reason Ask the person to allow it, then tap Continue.")
    }

    fun continued() {
        missing = emptyList()
        clearNotice()
    }

    fun clearNotice() {
        context.getSystemService(NotificationManager::class.java).cancel(Notices.ACCESS)
    }

    // notice leads the person back into xenon, which asks.
    private fun notice(lacking: List<Access>) {
        val notices = context.getSystemService(NotificationManager::class.java)
        notices.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.access_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val ask = Intent(context, screen)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val notice = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(lacking.needs))
            .setContentText(context.getString(R.string.access_tap))
            .setContentIntent(PendingIntent.getActivity(context, 0, ask, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build()
        notices.notify(Notices.ACCESS, notice)
    }

    companion object {
        private const val CHANNEL = "access"
    }
}

// Names the list for the person, as in "your calendar and notifications".
fun List<Access>.what(context: Context) = map { it.what(context) }.distinct().joinToString(" and ")

// The person's sentence for what the list lacks, or a general one when it lacks several kinds.
val List<Access>.needs get() = map { it.needs }.distinct().singleOrNull() ?: R.string.access_needs
