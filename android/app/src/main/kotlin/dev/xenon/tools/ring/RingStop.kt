package dev.xenon.tools.ring

import android.content.Context
import dev.xenon.tools.Tool
import org.json.JSONObject

class RingStop(private val context: Context) : Tool {
    override val name = "ring_stop"

    override fun run(args: JSONObject): JSONObject {
        Ringer.stop(context)
        return JSONObject()
    }
}
