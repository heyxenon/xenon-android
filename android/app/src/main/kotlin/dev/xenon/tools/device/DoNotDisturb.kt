package dev.xenon.tools.device

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import dev.xenon.access.Setting
import dev.xenon.shared.R
import dev.xenon.tools.Tool
import org.json.JSONObject

// DoNotDisturb turns Do Not Disturb on, letting through only what the person's priority settings allow, or off.
class DoNotDisturb(private val context: Context) : Tool {
    override val name = "do_not_disturb"
    override val needs = listOf(doNotDisturbAccess)

    override fun run(args: JSONObject): JSONObject {
        val filter =
            if (args.getBoolean("on")) {
                NotificationManager.INTERRUPTION_FILTER_PRIORITY
            } else {
                NotificationManager.INTERRUPTION_FILTER_ALL
            }
        context.getSystemService(NotificationManager::class.java).setInterruptionFilter(filter)
        return JSONObject()
    }
}

// doNotDisturbAccess is the switch in Settings, Do Not Disturb access, that lets an app change it.
val doNotDisturbAccess =
    Setting(
        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
        R.string.access_do_not_disturb
    ) { context ->
        context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
    }
