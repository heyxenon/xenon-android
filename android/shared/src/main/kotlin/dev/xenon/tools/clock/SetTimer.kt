package dev.xenon.tools.clock

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import dev.xenon.access.Access
import dev.xenon.tools.Tool
import org.json.JSONObject

// startsScreens is what lets xenon open the clock from the background.
class SetTimer(private val context: Context, startsScreens: Access) : Tool {
    override val name = "set_timer"
    override val needs = listOf(startsScreens)

    override fun run(args: JSONObject): JSONObject {
        val seconds = args.getInt("seconds")
        val timer = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, args.optString("label"))
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(timer)
        return JSONObject().put("seconds", seconds)
    }
}
