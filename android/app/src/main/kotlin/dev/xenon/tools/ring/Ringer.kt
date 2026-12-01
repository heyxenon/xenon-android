package dev.xenon.tools.ring

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import dev.xenon.Notices
import dev.xenon.XenonApp
import dev.xenon.shared.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Ringer plays the alarm sound and shows the ringing screen until it's stopped.
object Ringer {
    private const val CHANNEL = "ring"
    private var player: MediaPlayer? = null
    private var volumeBefore: Int? = null
    private val ringing = MutableStateFlow<String?>(null)

    // title is what the ringing screen says while ringing, or null.
    val title: StateFlow<String?> = ringing.asStateFlow()

    @Synchronized
    fun start(context: Context, from: String) {
        stop(context)
        play(context)
        val title = if (from.isEmpty()) context.getString(R.string.ring_ringing_unknown) else context.getString(R.string.ring_ringing_for, XenonApp.app.network.labelOf(from))
        ringing.value = title
        notify(context, title)
    }

    // stop ends the ringing, puts the alarm volume back and closes the ringing screen.
    @Synchronized
    fun stop(context: Context) {
        player?.release()
        player = null
        val volume = volumeBefore
        if (volume != null) {
            context.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, volume, 0)
        }
        volumeBefore = null
        ringing.value = null
        context.getSystemService(NotificationManager::class.java).cancel(Notices.RINGING)
    }

    // play loops the default alarm sound at full alarm volume. The volume goes
    // up only once the sound is ready, so a sound that fails leaves it alone.
    private fun play(context: Context) {
        val sound = MediaPlayer()
        try {
            sound.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            sound.setDataSource(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
            sound.isLooping = true
            sound.prepare()
        } catch (e: Exception) {
            sound.release()
            throw e
        }
        val audio = context.getSystemService(AudioManager::class.java)
        volumeBefore = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        sound.start()
        player = sound
    }

    // notify posts an alarm notice whose full-screen intent opens the ringing
    // screen over the lock screen; its Stop button and swiping it away stop.
    private fun notify(context: Context, title: String) {
        val notices = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL, context.getString(R.string.ring_channel), NotificationManager.IMPORTANCE_HIGH)
        channel.setSound(null, null)
        notices.createNotificationChannel(channel)
        val screen = PendingIntent.getActivity(context, 0, Intent(context, RingingActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getBroadcast(context, 0, Intent(context, Stop::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notice = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setFullScreenIntent(screen, true)
            .setContentIntent(screen)
            .setDeleteIntent(stop)
            .addAction(Notification.Action.Builder(null, context.getString(R.string.common_stop), stop).build())
            .build()
        notices.notify(Notices.RINGING, notice)
    }

    // Stop stops the ringing from the notice.
    class Stop : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = stop(context)
    }
}
