package dev.xenon.tools.notices

import android.app.Notification
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import dev.xenon.access.Setting
import dev.xenon.shared.R

// NoticeListener lets the notice tools read and act on other apps' notices,
// once the person allows it in Settings, Notification read, reply & control.
class NoticeListener : NotificationListenerService() {
    override fun onListenerConnected() {
        connected = this
    }

    override fun onListenerDisconnected() {
        connected = null
    }

    companion object {
        // connected is the listener while Android has it bound, which it does
        // once the person switches xenon on in Notification read, reply & control.
        @Volatile var connected: NoticeListener? = null
            private set

        // access is what the notice tools need: that switch. Android 11 and
        // later open xenon's own page for it rather than the list of apps.
        fun access(context: Context): Setting {
            val screen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val listener = ComponentName(context, NoticeListener::class.java).flattenToString()
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener)
            } else {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }
            return Setting(screen, "your notifications", needs = R.string.access_needs_notices) { connected != null }
        }
    }
}

// replyBoxes are the boxes of an action that take typed text.
val Notification.Action.replyBoxes: List<RemoteInput>
    get() = remoteInputs.orEmpty().filter { it.allowFreeFormInput }

// replyAction is the notice's action with a reply box, if it has one.
val Notification.replyAction: Notification.Action?
    get() = actions.orEmpty().firstOrNull { it.replyBoxes.isNotEmpty() }
