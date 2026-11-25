package dev.xenon.tools.apps

import android.content.Context
import android.content.Intent
import dev.xenon.access.Access
import dev.xenon.tools.Tool
import org.json.JSONObject

// startsScreens is what lets xenon open another app from the background.
class OpenApp(private val context: Context, startsScreens: Access) : Tool {
    override val name = "open_app"
    override val needs = listOf(startsScreens)

    override fun run(args: JSONObject): JSONObject {
        val wanted = args.getString("app")
        val packages = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packages.queryIntentActivities(launcher, 0)
        // The exact name or package first, so "Phone" doesn't open "Phone Link".
        val app = apps.firstOrNull { it.activityInfo.packageName == wanted || it.loadLabel(packages).toString().equals(wanted, ignoreCase = true) }
            ?: apps.firstOrNull { it.loadLabel(packages).contains(wanted, ignoreCase = true) }
            ?: error("There is no app named $wanted.")
        launcher.setClassName(app.activityInfo.packageName, app.activityInfo.name)
        launcher.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launcher)
        return JSONObject().put("opened", app.loadLabel(packages))
    }
}
