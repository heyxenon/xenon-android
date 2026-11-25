package dev.xenon.tools.clock

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import dev.xenon.access.Access
import dev.xenon.tools.Tool
import org.json.JSONObject

// startsScreens is what lets xenon open the clock from the background.
class SetAlarm(private val context: Context, startsScreens: Access) : Tool {
    override val name = "set_alarm"
    override val needs = listOf(startsScreens)

    override fun run(args: JSONObject): JSONObject {
        val hour = args.getInt("hour")
        val minute = args.optInt("minute")
        val alarm = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, args.optString("label"))
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(alarm)
        return JSONObject().put("hour", hour).put("minute", minute)
    }
}
