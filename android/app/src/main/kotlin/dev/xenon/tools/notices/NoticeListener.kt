package dev.xenon.tools.notices

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import dev.xenon.access.Setting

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

        // access is what the notice tools need: that switch.
        val access = Setting(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "your notifications") { connected != null }
    }
}

// replyBoxes are the boxes of an action that take typed text.
val Notification.Action.replyBoxes: List<RemoteInput>
    get() = remoteInputs.orEmpty().filter { it.allowFreeFormInput }

// replyAction is the notice's action with a reply box, if it has one.
val Notification.replyAction: Notification.Action?
    get() = actions.orEmpty().firstOrNull { it.replyBoxes.isNotEmpty() }
