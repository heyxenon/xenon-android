package dev.xenon.tools.apps

import android.content.Context
import android.content.Intent
import dev.xenon.tools.Tool
import org.json.JSONArray
import org.json.JSONObject

class ListApps(private val context: Context) : Tool {
    override val name = "list_apps"

    override fun run(args: JSONObject): JSONObject {
        val packages = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packages.queryIntentActivities(launcher, 0)
            .map { JSONObject().put("name", it.loadLabel(packages)).put("package", it.activityInfo.packageName) }
            .sortedBy { it.getString("name").lowercase() }
        return JSONObject().put("apps", JSONArray(apps))
    }
}
