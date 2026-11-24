package dev.xenon.tools.clock

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import dev.xenon.tools.Tool
import org.json.JSONObject

class SetTimer(private val context: Context) : Tool {
    override val name = "set_timer"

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
