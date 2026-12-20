package dev.xenon.tools.notices

import android.app.Notification
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.xenon.XenonApp
import dev.xenon.access.Setting
import dev.xenon.permissions.Disclosure
import dev.xenon.shared.R
import org.json.JSONObject

// NoticeListener lets the notice tools read and act on other apps' notices,
// once the person allows it in Settings, Notification read, reply & control.
// It also tells the plugins of each notice and of Do Not Disturb.
class NoticeListener : NotificationListenerService() {
    override fun onListenerConnected() {
        connected = this
    }

    override fun onListenerDisconnected() {
        connected = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = tell("notice", sbn)

    override fun onNotificationRemoved(sbn: StatusBarNotification) = tell("notice_removed", sbn)

    // A group's summary only repeats the notices under it.
    private fun tell(kind: String, sbn: StatusBarNotification) {
        if (sbn.packageName == packageName || sbn.summarizes(activeNotifications.orEmpty())) return
        val notice = sbn.notification
        val heard = JSONObject()
            .put("kind", kind)
            .put("key", sbn.key)
            .put("app", appName(sbn.packageName))
            .put("from", notice.sender)
            .put("category", notice.kind)
            .put(
                "title",
                notice.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            )
            .put(
                "text",
                notice.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            )
        XenonApp.app.plugins.event(heard)
    }

    override fun onInterruptionFilterChanged(interruptionFilter: Int) {
        if (interruptionFilter == INTERRUPTION_FILTER_UNKNOWN) return
        val state = if (interruptionFilter == INTERRUPTION_FILTER_ALL) "off" else "on"
        XenonApp.app.plugins.event(JSONObject().put("kind", "focus").put("state", state))
    }

    companion object {
        // connected is the listener while Android has it bound, which it does
        // once the person switches xenon on in Notification read, reply & control.
        @Volatile var connected: NoticeListener? = null
            private set

        // access is what the notice tools need: that switch, after the person
        // reads what xenon does with notices. Android 11 and later open
        // xenon's own page for it rather than the list of apps.
        fun access(context: Context): Setting {
            val screen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val listener = ComponentName(context, NoticeListener::class.java).flattenToString()
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener)
            } else {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }
            return Setting(
                Disclosure.before(context, R.string.permissions_notices_disclosure, screen),
                R.string.access_your_notifications,
                needs = R.string.access_needs_notices
            ) { connected != null }
        }
    }
}

// replyBoxes are the boxes of an action that take typed text.
val Notification.Action.replyBoxes: List<RemoteInput>
    get() = remoteInputs.orEmpty().filter { it.allowFreeFormInput }

// replyAction is the notice's action with a reply box, if it has one.
val Notification.replyAction: Notification.Action?
    get() = actions.orEmpty().firstOrNull { it.replyBoxes.isNotEmpty() }
