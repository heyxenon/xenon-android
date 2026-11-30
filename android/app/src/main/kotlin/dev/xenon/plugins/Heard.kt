package dev.xenon.plugins

import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import dev.xenon.XenonApp
import dev.xenon.tools.notices.appName
import org.json.JSONObject

// Heard tells the plugins of the power, the screen, Bluetooth and places; NoticeListener tells of notices and Do Not Disturb.
class Heard(private val context: Context, private val plugins: Plugins) {
    // The power as last told, as Android tells it again for every small change.
    private var plugged: Boolean? = null
    private var percent = -1

    // The circles watched now, by plugin name.
    private val armed = mutableMapOf<String, When>()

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
        if (plugged == this.plugged && percent == this.percent) return
        this.plugged = plugged
        this.percent = percent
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

    // A circle armed again tells of entering at once while the phone is inside it, so one already watched is left alone.
    fun arm(list: List<Plugin>) {
        val places = list.filter { it.on }.mapNotNull { plugin -> plugin.triggers.find { it.on == "place" }?.let { plugin.name to it } }.toMap()
        val locations = context.getSystemService(LocationManager::class.java)
        for (name in armed.keys - places.keys) {
            locations.removeProximityAlert(crossing(name))
            armed.remove(name)
        }
        for ((name, place) in places) {
            if (armed[name] == place) continue
            val crossing = crossing(name)
            locations.removeProximityAlert(crossing)
            try {
                locations.addProximityAlert(place.lat, place.lon, place.metres.toFloat(), -1, crossing)
                armed[name] = place
            } catch (_: SecurityException) {
                // Location all the time is off, which the plugin's row says.
            }
        }
    }

    // Mutable, as Android adds whether the phone went in or out.
    private fun crossing(name: String): PendingIntent {
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val intent = Intent(context, Crossed::class.java).putExtra(PLUGIN, name)
        return PendingIntent.getBroadcast(context, name.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
    }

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
