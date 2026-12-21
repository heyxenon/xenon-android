package dev.xenon.tools.ring

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dev.xenon.FULL_SCREEN_RING
import dev.xenon.access.Permission
import dev.xenon.access.Setting
import dev.xenon.shared.R
import dev.xenon.tools.Tool
import org.json.JSONObject

class Ring(private val context: Context) : Tool {
    override val name = "ring"

    override val needs = ringNeeds(context)

    override fun run(args: JSONObject): JSONObject {
        Ringer.start(context, args.optString("from"))
        return JSONObject().put("ringing", true)
    }
}

// Android 13 and later show the ringing notice only once these are allowed,
// and Android 14 its full-screen intent.
fun ringNeeds(context: Context) = buildList {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Permission(Manifest.permission.POST_NOTIFICATIONS, R.string.access_notifications))
    }
    if (FULL_SCREEN_RING && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val screen =
            Intent(
                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                Uri.parse("package:${context.packageName}")
            )
        add(
            Setting(screen, R.string.access_full_screen_alerts) {
                it.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
            }
        )
    }
}
