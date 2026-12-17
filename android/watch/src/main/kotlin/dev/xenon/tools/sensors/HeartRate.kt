package dev.xenon.tools.sensors

import android.Manifest
import android.content.Context
import android.hardware.Sensor
import android.health.connect.HealthPermissions
import android.os.Build
import dev.xenon.access.Permission
import dev.xenon.shared.R
import dev.xenon.tools.Tool
import kotlin.math.roundToInt
import org.json.JSONObject

class HeartRate(private val context: Context) : Tool {
    override val name = "heart_rate"

    // Wear OS 6 split heart rate out of the body sensors permission.
    private val permission =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            HealthPermissions.READ_HEART_RATE
        } else {
            Manifest.permission.BODY_SENSORS
        }
    override val needs = listOf(Permission(permission, R.string.access_your_heart_rate))

    override fun run(args: JSONObject): JSONObject {
        // It reads 0 until it finds a pulse.
        val bpm = context.firstReading("heart rate sensor", Sensor.TYPE_HEART_RATE) { it > 0 }
        return JSONObject().put("bpm", bpm.roundToInt())
    }
}
