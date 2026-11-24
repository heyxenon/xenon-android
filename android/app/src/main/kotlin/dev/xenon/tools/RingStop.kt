package dev.xenon.tools

import android.content.Context
import dev.xenon.ring.Ringer
import org.json.JSONObject

class RingStop(private val context: Context) : Tool {
    override val name = "ring_stop"

    override fun run(args: JSONObject): JSONObject {
        Ringer.stop(context)
        return JSONObject()
    }
}
