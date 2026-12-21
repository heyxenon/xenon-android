package dev.xenon.plugins

import android.app.KeyguardManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import dev.xenon.PLACE_PLUGINS
import dev.xenon.XenonApp
import org.json.JSONObject

// Heard tells the plugins of the power, the screen, Bluetooth, places and motion; NoticeListener tells of notices and Do Not Disturb.
class Heard(private val context: Context, private val plugins: Plugins) {
    // The circles armed in this process, by plugin name. A new process, as after a restart, arms them all again.
    private val armed = mutableMapOf<String, When>()
    private val geofences = LocationServices.getGeofencingClient(context)

    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    private var locked = false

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

                // The keyguard locks some seconds after the screen goes off,
                // or shows it locked as the screen comes on.
                Intent.ACTION_SCREEN_OFF,
                Intent.ACTION_SCREEN_ON ->
                    if (keyguard.isKeyguardLocked) {
                        screen(
                            locked = true
                        )
                    }

                Intent.ACTION_USER_PRESENT -> screen(locked = false)

                BluetoothDevice.ACTION_ACL_CONNECTED -> bluetooth(intent, "connected")

                BluetoothDevice.ACTION_ACL_DISCONNECTED -> bluetooth(intent, "gone")
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        ContextCompat.registerReceiver(context, heard, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun close() = context.unregisterReceiver(heard)

    private fun power(intent: Intent) {
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val percent =
            intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 /
                intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        plugins.event(
            JSONObject().put("kind", "power").put("plugged", plugged).put("percent", percent)
        )
    }

    // screen tells of each lock and unlock once, however often the screen goes off and on between.
    private fun screen(locked: Boolean) {
        if (locked == this.locked) return
        this.locked = locked
        plugins.event(
            JSONObject().put("kind", "screen").put("state", if (locked) "locked" else "unlocked")
        )
    }

    private fun bluetooth(intent: Intent, state: String) {
        val device =
            IntentCompat.getParcelableExtra(
                intent,
                BluetoothDevice.EXTRA_DEVICE,
                BluetoothDevice::class.java
            )
        // Android 12 and later name the device only once Nearby devices is allowed.
        val name = try {
            device?.name.orEmpty()
        } catch (_: SecurityException) {
            ""
        }
        plugins.event(JSONObject().put("kind", "bluetooth").put("state", state).put("name", name))
    }

    // wantsPlaces is true once a plugin on this phone waits for a place, which
    // needs location all the time.
    var wantsPlaces = false
        private set

    // arm watches what the plugins that are on wait for: their places and motion.
    fun arm(list: List<Plugin>) {
        val on = list.filter { it.on }
        wantsPlaces = list.any { plugin -> plugin.triggers.any { it.on == "place" } }
        armMotion(on.any { plugin -> plugin.triggers.any { it.on == "motion" } })
        armPlaces(on)
    }

    // Motion is watched only while a plugin waits for it, as the sensor wakes the phone each time it moves.
    private fun armMotion(wanted: Boolean) {
        val sensor = motion ?: return
        if (wanted == watchingMotion) return
        watchingMotion = wanted
        if (wanted) {
            sensors.requestTriggerSensor(moved, sensor)
        } else {
            sensors.cancelTriggerSensor(
                moved,
                sensor
            )
        }
    }

    // armPlaces watches the circle of each place plugin that is on. Arming tells nothing by itself, as on
    // Apple's devices, so the circles are armed again whenever xenon starts, also after a restart.
    private fun armPlaces(on: List<Plugin>) {
        val places =
            on.mapNotNull { plugin ->
                plugin.triggers.find { it.on == "place" }?.let { plugin.name to it }
            }.toMap()
        val gone = armed.keys - places.keys
        if (gone.isNotEmpty()) geofences.removeGeofences(gone.toList())
        armed -= gone
        for ((name, place) in places) {
            if (armed[name] == place) continue
            try {
                geofences.addGeofences(request(name, place), crossing())
                armed[name] = place
            } catch (_: SecurityException) {
                // Location all the time is off, which the plugin's row says.
            }
        }
    }

    // Each circle goes by its plugin's name, which arming again replaces.
    private fun request(name: String, place: When): GeofencingRequest {
        val circle = Geofence.Builder()
            .setRequestId(name)
            .setCircularRegion(place.lat, place.lon, place.metres.toFloat())
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setTransitionTypes(
                Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT
            )
            .build()
        return GeofencingRequest.Builder().setInitialTrigger(0).addGeofence(circle).build()
    }

    // Mutable, as Android adds which circles the phone crossed and how.
    private fun crossing(): PendingIntent {
        val mutable = if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.S
        ) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        return PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, Crossed::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or mutable
        )
    }

    // Crossed hears the phone go in or out of place plugins' circles.
    class Crossed : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val crossed = GeofencingEvent.fromIntent(intent) ?: return
            if (crossed.hasError()) return
            val state = if (crossed.geofenceTransition ==
                Geofence.GEOFENCE_TRANSITION_ENTER
            ) {
                "enter"
            } else {
                "exit"
            }
            for (circle in crossed.triggeringGeofences.orEmpty()) {
                XenonApp.app.plugins.event(
                    JSONObject().put("kind", "place").put("plugin", circle.requestId).put(
                        "state",
                        state
                    )
                )
            }
        }
    }

    // Signaled hears another app's <application id>.SIGNAL, as automation apps such as
    // Tasker send; it is exported so they can, which lets any app send one.
    class Signaled : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val name = intent.getStringExtra("name").orEmpty().ifEmpty { return }
            // Android 14 names the sender only when the sender opts in, which few do.
            val sender = if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            ) {
                sentFromPackage
            } else {
                null
            }
            val signal = JSONObject()
                .put("name", name)
                .put("text", intent.getStringExtra("text"))
                .put("from", sender ?: "app")
            XenonApp.app.plugins.signal(signal)
        }
    }
}

// motionSensor tells the device started to move; not every device has one.
fun Context.motionSensor(): Sensor? =
    getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION)

// hears is what Heard and NoticeListener tell plugins of
// on this device, which Go is told as it joins.
fun Context.hears(): List<String> {
    val always = listOfNotNull(
        "power",
        "screen",
        "bluetooth",
        "place".takeIf { PLACE_PLUGINS },
        "notice",
        "notice_removed",
        "focus"
    )
    return if (motionSensor() != null) always + "motion" else always
}

// Other apps may set off plugins until the person turns it off on the Permissions page, which disables Signaled.
fun Context.appSignalsOn() =
    packageManager.getComponentEnabledSetting(ComponentName(this, Heard.Signaled::class.java)) !=
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED

fun Context.allowAppSignals(on: Boolean) {
    val state =
        if (on) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
    packageManager.setComponentEnabledSetting(
        ComponentName(this, Heard.Signaled::class.java),
        state,
        PackageManager.DONT_KILL_APP
    )
}
