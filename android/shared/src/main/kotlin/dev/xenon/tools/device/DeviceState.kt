package dev.xenon.tools.device

import android.app.KeyguardManager
import android.content.Context
import android.content.res.Configuration
import android.os.BatteryManager
import android.os.PowerManager
import dev.xenon.tools.Tool
import org.json.JSONObject

class DeviceState(private val context: Context) : Tool {
    override val name = "device_state"

    override fun run(args: JSONObject): JSONObject {
        val power = context.getSystemService(PowerManager::class.java)
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val battery = context.getSystemService(BatteryManager::class.java)
        val portrait =
            context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        return JSONObject()
            .put("screen_on", power.isInteractive)
            .put("locked", keyguard.isKeyguardLocked)
            .put("battery", battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY))
            .put("charging", battery.isCharging)
            .put("orientation", if (portrait) "portrait" else "landscape")
    }
}
