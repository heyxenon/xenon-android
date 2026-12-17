package dev.xenon.voice

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import dev.xenon.MainActivity
import dev.xenon.Running
import dev.xenon.XenonApp
import dev.xenon.shared.R

/**
 * VoiceService is voice's part of Running, the one service xenon keeps in
 * the foreground. While xenon listens it holds the microphone there too, so
 * xenon hears behind Home and locked, and Running's notice says how it
 * listens: a tap talks, and Stop listening stops. Android lets the service
 * take the microphone only while xenon is in front or from a tap on its
 * notice, so after a restart from the background the notice asks for a tap.
 */
class VoiceService(private val context: Context) {
    private var held = false

    /** hold holds the microphone, with the notice saying says; false when Android doesn't allow it now. */
    fun hold(@StringRes says: Int): Boolean {
        val running = Running.current ?: return false
        if (!held) {
            held =
                runCatching {
                    running.foreground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE, true)
                }.isSuccess
        }
        running.notice =
            (
                if (held) {
                    notice(says, talk()).addAction(stop())
                } else {
                    notice(
                        R.string.voice_tap_to_listen,
                        open()
                    )
                }
                ).build()
        return held
    }

    fun release() {
        val running = Running.current ?: return
        if (held) running.foreground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE, false)
        held = false
        running.notice = null
    }

    private fun notice(@StringRes says: Int, tap: PendingIntent) =
        NotificationCompat.Builder(context, Running.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(says))
            .setContentIntent(tap)

    private fun talk() = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).setAction(TALK),
        PendingIntent.FLAG_IMMUTABLE
    )

    private fun open() = PendingIntent.getActivity(
        context,
        1,
        context.packageManager.getLaunchIntentForPackage(context.packageName)!!,
        PendingIntent.FLAG_IMMUTABLE
    )

    private fun stop(): NotificationCompat.Action {
        val stop =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, Stop::class.java),
                PendingIntent.FLAG_IMMUTABLE
            )
        return NotificationCompat.Action.Builder(
            0,
            context.getString(R.string.voice_stop_listening),
            stop
        ).build()
    }

    /** Stop is the notice's Stop listening. */
    class Stop : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) =
            XenonApp.app.voice.stopListening()
    }

    companion object {
        /** TALK opens the chat talking, from the notice. */
        const val TALK = "dev.xenon.TALK"
    }
}
