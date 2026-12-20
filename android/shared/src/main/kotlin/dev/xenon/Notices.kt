package dev.xenon

import android.content.Context
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

// Notices holds the ids of the app's notices, in one place so no two collide.
object Notices {
    const val RUNNING = 1
    const val ACCESS = 2
    const val RINGING = 3

    // a question waits for the person in xenon, such as whether to let Android capture the screen
    const val ASKED = 4
    const val SHOWN = 5 // another device controls or watches this phone
    const val PLUGIN = 6 // a plugin's notice, tagged with its id
    const val PICK = 7 // the play build asks the person to pick the photo to send
}

// noticeIn starts a notice in channel, made first if Android has channels (8 and later).
fun Context.noticeIn(channel: String, name: String, importance: Int): NotificationCompat.Builder {
    NotificationManagerCompat.from(this).createNotificationChannel(
        NotificationChannelCompat.Builder(channel, importance).setName(name).build()
    )
    return NotificationCompat.Builder(this, channel)
}

// showsIn reports whether a notice in channel would show: xenon's
// notifications are on, which Android 13 and later ask for, and the channel
// isn't blocked.
fun Context.showsIn(channel: String): Boolean {
    val notices = NotificationManagerCompat.from(this)
    return notices.areNotificationsEnabled() &&
        notices.getNotificationChannelCompat(channel)?.importance !=
        NotificationManagerCompat.IMPORTANCE_NONE
}
