package dev.xenon.tools.sensors

import android.Manifest
import android.content.Context
import android.hardware.Sensor
import dev.xenon.access.Permission
import dev.xenon.shared.R
import dev.xenon.tools.Tool
import org.json.JSONObject

class Steps(private val context: Context) : Tool {
    override val name = "steps"
    override val needs =
        listOf(Permission(Manifest.permission.ACTIVITY_RECOGNITION, R.string.access_your_activity))

    override fun run(args: JSONObject): JSONObject {
        val steps = context.firstReading("step counter", Sensor.TYPE_STEP_COUNTER)
        return JSONObject().put("steps", steps.toLong())
    }
}
