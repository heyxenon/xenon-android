package dev.xenon.tools.ring

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dev.xenon.access.Permission
import dev.xenon.access.Setting
import dev.xenon.tools.Tool
import org.json.JSONObject

class Ring(private val context: Context) : Tool {
    override val name = "ring"

    // The ringing screen opens from a notice's full-screen intent, which
    // Android 13 and later show only once allowed.
    override val needs = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Permission(Manifest.permission.POST_NOTIFICATIONS, "notifications"))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val screen = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
            add(Setting(screen, "full-screen alerts") { it.getSystemService(NotificationManager::class.java).canUseFullScreenIntent() })
        }
    }

    override fun run(args: JSONObject): JSONObject {
        Ringer.start(context, args.optString("from"))
        return JSONObject().put("ringing", true)
    }
}
