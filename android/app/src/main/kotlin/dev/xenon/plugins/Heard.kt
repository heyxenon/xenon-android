package dev.xenon.plugins

import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import dev.xenon.XenonApp
import dev.xenon.tools.notices.appName
import org.json.JSONObject

// Heard tells the plugins of the power, the screen, Bluetooth, places and motion; NoticeListener tells of notices and Do Not Disturb.
class Heard(private val context: Context, private val plugins: Plugins) {
    // The circles armed, by plugin name, kept past the process: Android keeps watching them until the phone restarts.
    private val armed = context.getSharedPreferences("places", Context.MODE_PRIVATE)

    private val sensors = context.getSystemService(SensorManager::class.java)
    private val motion = context.motionSensor()
    private var watchingMotion = false

    // The sensor tells once and then stops, so each time it is asked again.
    private val moved = object : TriggerEventListener() {
        override fun onTrigger(event: TriggerEvent) {
            plugins.event(JSONObject().put("kind", "motion"))
            sensors.requestTriggerSensor(this, event.sensor)
        }
    }

    private val heard = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> power(intent)
                Intent.ACTION_SCREEN_OFF -> plugins.event(JSONObject().put("kind", "screen").put("state", "locked"))
                Intent.ACTION_USER_PRESENT -> plugins.event(JSONObject().put("kind", "screen").put("state", "unlocked"))
                BluetoothDevice.ACTION_ACL_CONNECTED -> bluetooth(intent, "connected")
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> bluetooth(intent, "gone")
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        // Exported, as Bluetooth's broadcasts come from its own app; only the system may send any of these.
        ContextCompat.registerReceiver(context, heard, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    private fun power(intent: Intent) {
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val percent = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        plugins.event(JSONObject().put("kind", "power").put("plugged", plugged).put("percent", percent))
    }

    private fun bluetooth(intent: Intent, state: String) {
        val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        // Android 12 and later name the device only once Nearby devices is allowed.
        val name = try {
            device?.name.orEmpty()
        } catch (_: SecurityException) {
            ""
        }
        plugins.event(JSONObject().put("kind", "bluetooth").put("state", state).put("name", name))
    }

    // arm watches what the plugins that are on wait for: their places and motion.
    fun arm(list: List<Plugin>) {
        val on = list.filter { it.on }
        armMotion(on.any { plugin -> plugin.triggers.any { it.on == "motion" } })
        armPlaces(on)
    }

    // Motion is watched only while a plugin waits for it, as the sensor wakes the phone each time it moves.
    private fun armMotion(wanted: Boolean) {
        val sensor = motion ?: return
        if (wanted == watchingMotion) return
        watchingMotion = wanted
        if (wanted) sensors.requestTriggerSensor(moved, sensor) else sensors.cancelTriggerSensor(moved, sensor)
    }

    // A circle armed again tells of entering at once while the phone is inside it, so one
    // Android still watches is left alone, also when xenon starts again.
    private fun armPlaces(on: List<Plugin>) {
        val places = on.mapNotNull { plugin -> plugin.triggers.find { it.on == "place" }?.let { plugin.name to circle(it) } }.toMap()
        val locations = context.getSystemService(LocationManager::class.java)
        for (name in armed.all.keys - places.keys) {
            locations.removeProximityAlert(crossing(name))
            armed.edit().remove(name).apply()
        }
        for ((name, circle) in places) {
            if (armed.getString(name, null) == circle && watched(name)) continue
            val crossing = crossing(name)
            locations.removeProximityAlert(crossing)
            val (lat, lon, metres) = circle.split(",").map { it.toDouble() }
            try {
                locations.addProximityAlert(lat, lon, metres.toFloat(), -1, crossing)
                armed.edit().putString(name, circle).apply()
            } catch (_: SecurityException) {
                // Location all the time is off, which the plugin's row says.
            }
        }
    }

    private fun circle(place: When) = "${place.lat},${place.lon},${place.metres}"

    // A restart forgets every circle and its intent, so a circle is still watched while its intent is.
    private fun watched(name: String): Boolean {
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, name.hashCode(), crossed(name), PendingIntent.FLAG_NO_CREATE or mutable) != null
    }

    // Mutable, as Android adds whether the phone went in or out.
    private fun crossing(name: String): PendingIntent {
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, name.hashCode(), crossed(name), PendingIntent.FLAG_UPDATE_CURRENT or mutable)
    }

    private fun crossed(name: String) = Intent(context, Crossed::class.java).putExtra(PLUGIN, name)

    // Crossed hears the phone go in or out of a place plugin's circle.
    class Crossed : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val entered = intent.getBooleanExtra(LocationManager.KEY_PROXIMITY_ENTERING, false)
            val place = JSONObject().put("kind", "place").put("plugin", intent.getStringExtra(PLUGIN)).put("state", if (entered) "enter" else "exit")
            XenonApp.app.plugins.event(place)
        }
    }

    // Signaled hears another app's dev.xenon.SIGNAL, as automation apps such as
    // Tasker send; it is exported so they can, which lets any app send one.
    class Signaled : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val name = intent.getStringExtra("name").orEmpty().ifEmpty { return }
            // Android 14 names the sender only when the sender opts in, which few do.
            val sender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) sentFromPackage else null
            val signal = JSONObject()
                .put("name", name)
                .put("text", intent.getStringExtra("text"))
                .put("from", sender?.let { context.appName(it) } ?: ANOTHER_APP)
            XenonApp.app.plugins.signal(signal)
        }
    }

    private companion object {
        const val PLUGIN = "plugin"

        // ANOTHER_APP is Go's word for a sender Android didn't name, so it reads in the person's language.
        val ANOTHER_APP = JSONObject().put("word", "plugins.another_app").toString()
    }
}

// motionSensor tells the device started to move; not every device has one.
fun Context.motionSensor(): Sensor? = getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION)

// hears is what Heard and NoticeListener tell plugins of on this device, which Go is told as it joins.
fun Context.hears(): List<String> {
    val always = listOf("notice", "notice_removed", "power", "screen", "place", "bluetooth", "focus")
    return if (motionSensor() != null) always + "motion" else always
}
