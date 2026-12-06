package dev.xenon.tools.apps

import android.content.Context
import dev.xenon.tools.Tool
import org.json.JSONArray
import org.json.JSONObject

class ListApps(private val context: Context) : Tool {
    override val name = "list_apps"

    override fun run(args: JSONObject): JSONObject {
        val packages = context.packageManager
        val apps = context.openable()
            .distinctBy { it.app.activityInfo.packageName }
            .map { JSONObject().put("name", it.app.loadLabel(packages)).put("package", it.app.activityInfo.packageName) }
            .sortedBy { it.getString("name").lowercase() }
        return JSONObject().put("apps", JSONArray(apps))
    }
}
