package dev.xenon.tools.apps

import android.content.Context
import dev.xenon.tools.Tool
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import dev.xenon.tools.tv.FireTv
import org.json.JSONObject

// OpenAppOnScreen opens an app and returns the screen it shows. On a Fire TV,
// fireTv opens apps without screen control, which Fire OS doesn't allow.
class OpenAppOnScreen(private val context: Context, private val fireTv: FireTv? = null) : Tool {
    override val name = "open_app"

    // Screen control also lets xenon open an app from the background.
    override val needs = if (fireTv == null) listOf(ScreenAccess) else emptyList()

    override fun run(args: JSONObject): JSONObject {
        if (fireTv != null) {
            context.launch(args.getString("app"))
            return fireTv.shown()
        }
        val screen = ScreenService.ready()
        val app = context.launch(args.getString("app"))
        val name = app.loadLabel(context.packageManager).toString()
        val shown = screen.shown(app.activityInfo.packageName, name)
        return screen.look(JSONObject().put("did", "Opened $name")) { shown }
    }
}
