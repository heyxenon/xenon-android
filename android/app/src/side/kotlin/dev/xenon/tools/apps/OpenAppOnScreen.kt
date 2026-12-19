package dev.xenon.tools.apps

import android.content.Context
import dev.xenon.tools.Tool
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import org.json.JSONObject

// OpenAppOnScreen opens an app and returns the screen it shows.
class OpenAppOnScreen(private val context: Context) : Tool {
    override val name = "open_app"

    // Screen control also lets xenon open an app from the background.
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val app = context.launch(args.getString("app"))
        val name = app.loadLabel(context.packageManager).toString()
        val shown = screen.shown(app.activityInfo.packageName, name)
        return screen.look(JSONObject().put("did", "Opened $name")) { shown }
    }
}
