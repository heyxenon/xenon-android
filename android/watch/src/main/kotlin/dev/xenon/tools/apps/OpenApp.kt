package dev.xenon.tools.apps

import android.content.Context
import dev.xenon.access.Access
import dev.xenon.tools.Tool
import org.json.JSONObject

// startsScreens is what lets xenon open another app from the background.
class OpenApp(private val context: Context, startsScreens: Access) : Tool {
    override val name = "open_app"
    override val needs = listOf(startsScreens)

    override fun run(args: JSONObject): JSONObject {
        val app = context.launch(args.getString("app"))
        return JSONObject().put("opened", app.loadLabel(context.packageManager))
    }
}
