package dev.xenon

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ServiceCompat
import bind.Bind
import bind.Host
import bind.Xenon
import dev.xenon.accessibility.Presser
import dev.xenon.control.Radio
import dev.xenon.screen.Player
import dev.xenon.screen.Share
import dev.xenon.screen.Shared
import dev.xenon.screen.Shots
import java.net.NetworkInterface
import java.time.ZoneId
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

// XenonService keeps this phone on the network while its screen is off, so
// other devices can still use it. MainActivity starts it and shows what it holds.
class XenonService : Service(), Host {
    data class Peer(val name: String, val online: Boolean, val state: State)

    // State is what a device tells the others about itself, as far as this
    // app reads it; a device that tells nothing can do nothing.
    data class State(
        val platform: String = "",
        val presses: Boolean = false,
        val buddy: Boolean = false,
        val buddyFor: List<String> = emptyList(),
        val sharing: Boolean = false,
    ) {
        constructor(json: JSONObject) : this(
            json.getString("platform"),
            json.getBoolean("presses"),
            json.getBoolean("buddy"),
            json.optJSONArray("buddyFor")?.let { list -> List(list.length()) { list.getString(it) } }.orEmpty(), // null when none
            json.getBoolean("sharing"),
        )
    }

    /** ControlView is who controls this phone and what it controls, each through a pairing. */
    data class ControlView(val controlling: List<ControlRow> = emptyList(), val controlled: List<ControlRow> = emptyList(), val hint: String = "") {
        constructor(json: JSONObject) : this(rows(json.optJSONArray("controlling")), rows(json.optJSONArray("controlled")), json.getString("hint"))
    }

    /** ControlRow is a device in a ControlView; busy is the device controlling through its pairing now, or "". */
    data class ControlRow(val device: String, val online: Boolean, val paired: Boolean, val busy: String) {
        constructor(json: JSONObject) : this(json.getString("device"), json.getBoolean("online"), json.getBoolean("paired"), json.getString("busy"))
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var bluetooth: Radio
    private lateinit var keys: Keys
    private var sharing: Shared? = null
    private val pressing = Executors.newSingleThreadExecutor()

    /** xenon is this phone's Go side; the screen makes its calls through it. */
    lateinit var xenon: Xenon
        private set

    override fun onCreate() {
        super.onCreate()
        ServiceCompat.startForeground(this, 1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        bluetooth = Radio(applicationContext)
        keys = Keys(this)
        Bind.useInterfaces { interfaces() }
        join()
        running = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_NOT_STICKY

    override fun onBind(intent: Intent?) = null

    override fun onDestroy() {
        running = null
        thread { xenon.stop() }
        bluetooth.close()
        super.onDestroy()
    }

    override fun radio(op: String) = bluetooth.run(op)

    override fun press(input: String) = Presser.current?.press(input) ?: throw Exception("Turn on Xenon in this phone's Accessibility settings.")

    override fun frame(device: String, frame: ByteArray) {
        if (device == watching) player?.play(frame)
    }

    override fun event(topic: String, body: String) {
        main.post {
            when (topic) {
                "link" -> link = JSONObject(body).getString("link")
                "up" -> {
                    link = null
                    name = JSONObject(body).getString("Name")
                    readOwnState()
                }
                "peers" -> {
                    val list = JSONArray(body)
                    peers = List(list.length()) {
                        val peer = list.getJSONObject(it)
                        Peer(peer.getString("Name"), peer.getBoolean("Online"), State(peer.getJSONObject("State")))
                    }
                }
                "state" -> own = State(JSONObject(body))
                "control" -> control = ControlView(JSONObject(body))
                "removed" -> rejoin()
                // Only news when the other side ended it: Release already closed the remote.
                "released" -> if (controlling == JSONObject(body).getString("target")) {
                    controlling = null
                    said = "Control ended"
                }
                "unwatched" -> if (watching == JSONObject(body).getString("device")) {
                    said = said ?: "$watching stopped sharing its screen." // a watch that failed already said why
                    watching = null
                }
                "asked" -> ask(JSONObject(body).getString("device"))
                "unasked" -> {
                    askedBy = null
                    getSystemService(NotificationManager::class.java).cancel(ASKED)
                }
                "unshare" -> unshare()
                "encode" -> sharing?.encode(JSONObject(body).getBoolean("on"))
                "keyframe" -> sharing?.keyFrame()
                "step", "done" -> chat?.onEvent(topic, body)
            }
        }
    }

    /** readOwnState has the screen show this phone's state as the others see it now. */
    fun readOwnState() {
        own = State(JSONObject(xenon.call("state", "{}")))
    }

    /**
     * send presses input on the device this phone controls, e.g. {"text":"hi"}.
     * Inputs go in order from one thread; a failed one is dropped, and control
     * ending shows on its own.
     */
    fun send(input: JSONObject) {
        val target = controlling ?: return
        pressing.execute { runCatching { xenon.call("press", input.put("target", target).toString()) } }
    }

    /** share shares this phone's screen with the person's grant, until unshare or Android stops it. */
    fun share(grant: Intent) {
        // Android 14 gives the projection only to a service already in the foreground for it.
        val types = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        ServiceCompat.startForeground(this, 1, notification(), types)
        val projection = getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK, grant)!!
        // Android 14 wants it before the display. It also hears Stop in Android's own controls.
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() = unshared()
        }, main)
        sharing = Share(this, projection, xenon)
        tellSharing(true)
    }

    // ask has the person here decide whether device may watch this screen:
    // at once while xenon is in front, else once they tap the notification.
    // With Presser on, xenon may come to the front by itself and Presser
    // answers, so nobody needs to be here.
    private fun ask(device: String) {
        askedBy = device
        MainActivity.resumed?.capture() ?: if (Presser.current != null) {
            broughtUp = true
            startActivity(packageManager.getLaunchIntentForPackage(packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            getSystemService(NotificationManager::class.java).apply {
                createNotificationChannel(NotificationChannel("asks", "Asks to watch", NotificationManager.IMPORTANCE_HIGH))
                notify(ASKED, Notification.Builder(this@XenonService, "asks")
                    .setContentTitle("$device wants to see this screen")
                    .setContentText("Tap to share it.")
                    .setSmallIcon(android.R.drawable.presence_video_online)
                    .setContentIntent(PendingIntent.getActivity(this@XenonService, 0, packageManager.getLaunchIntentForPackage(packageName)!!, PendingIntent.FLAG_IMMUTABLE))
                    .setAutoCancel(true)
                    .build())
            }
        }
    }

    /**
     * shareShots shares this phone's screen from Presser's screenshots, about
     * 3 a second, when Android's capture question can't be answered.
     */
    fun shareShots(presser: AccessibilityService) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return refuse()
        sharing = Shots(presser, xenon, ::unshared)
        tellSharing(true)
    }

    /** refuse tells the device waiting to watch that the person didn't share, unless shots share already. */
    fun refuse() {
        if (sharing == null) tellSharing(false)
    }

    /** unshare stops sharing this phone's screen. */
    fun unshare() {
        sharing?.stop()
    }

    // unshared ends the share once Android stopped the projection.
    private fun unshared() {
        sharing?.release()
        sharing = null
        ServiceCompat.startForeground(this, 1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        tellSharing(false)
    }

    // tellSharing tells the other devices whether this screen can be watched
    // now, off the main thread: turning it off closes every watch.
    private fun tellSharing(on: Boolean) {
        thread {
            try {
                xenon.call("share", JSONObject().put("on", on).toString())
                main.post { readOwnState() }
            } catch (e: Exception) {
                main.post {
                    said = e.message
                    sharing?.stop() // so the screen is never captured while the switch shows off
                }
            }
        }
    }

    /** announce tells the other devices what this phone can do for control. */
    fun announce() {
        val bluetooth = packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
        xenon.setBuddy(bluetooth && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) // Bluetooth keyboards came in Android 9
        xenon.setPresses(Presser.current != null)
    }

    /** pick saves the model the person picked and starts xenon again with it, as the model is read at startup. */
    fun pick(provider: String, model: String, key: String) {
        keys[provider] = key
        getSharedPreferences("model", MODE_PRIVATE).edit().putString("provider", provider).putString("name", model).apply()
        rejoin()
    }

    // rejoin starts xenon again from its settings, ending control and sharing.
    private fun rejoin() {
        error = null
        name = null
        controlling = null
        watching = null
        unshare()
        thread {
            xenon.stop()
            main.post { join() }
        }
    }

    // join puts this phone on the network; one that isn't signed in gets a link to show.
    private fun join() {
        val picked = getSharedPreferences("model", MODE_PRIVATE)
        val provider = picked.getString("provider", null)
        val key = provider?.let { keys[it] }
        val settings = JSONObject()
            .put("dir", filesDir.resolve("network").path)
            .put("hostname", Build.MODEL.lowercase().replace(' ', '-'))
            .put("label", Build.MODEL)
            .put("kind", "phone")
            .put("platform", "android")
            .put("zone", ZoneId.systemDefault().id)
        if (provider != null && key != null) {
            settings.put("model", JSONObject().put("provider", provider).put("name", picked.getString("name", null)).put("key", key))
        }
        choosing = key == null
        xenon = Bind.new_(settings.toString(), this)
        chat = Chat(xenon)
        announce()
        thread {
            try {
                xenon.start()
            } catch (e: Exception) {
                main.post { error = e.message }
            }
        }
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("on", "Xenon is on", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, packageManager.getLaunchIntentForPackage(packageName)!!, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "on")
            .setContentTitle("Xenon is on")
            .setSmallIcon(android.R.drawable.presence_online)
            .setContentIntent(open)
            .build()
    }

    companion object {
        /** running is the service while it is on. */
        var running: XenonService? = null
            private set

        // What the screen shows, changed on the main thread.
        var link by mutableStateOf<String?>(null)
        var name by mutableStateOf<String?>(null)
        var peers by mutableStateOf(emptyList<Peer>())
        var own by mutableStateOf(State())
        var control by mutableStateOf(ControlView())
        var controlling by mutableStateOf<String?>(null)
        var watching by mutableStateOf<String?>(null)
        var error by mutableStateOf<String?>(null)
        var said by mutableStateOf<String?>(null)
        var chat by mutableStateOf<Chat?>(null)
        var choosing by mutableStateOf(false) // picking a model instead of chatting
        var askedBy: String? = null // a device waiting for the person to share this screen
        var broughtUp = false // xenon came to the front by itself to answer an ask

        /** ASKED is the notification of an ask to watch. */
        const val ASKED = 2

        /** player shows the watched screen while the remote is open; Go's threads feed it frames. */
        @Volatile var player: Player? = null
    }
}

/** bluetoothPermissions are what Android asks the person before this phone finds and pairs with a device: Nearby devices from Android 12, location before it. */
val bluetoothPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
} else {
    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
}

/** bluetoothAllowed is true once the person allows bluetoothPermissions. */
fun Context.bluetoothAllowed() = bluetoothPermissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

// rows reads a ControlView's list, null when it has none.
private fun rows(list: JSONArray?) = List(list?.length() ?: 0) { XenonService.ControlRow(list!!.getJSONObject(it)) }

// Android doesn't let Go read the interface list itself, so the app hands it over.
private fun interfaces(): String = JSONArray(
    NetworkInterface.getNetworkInterfaces().toList().map { nic ->
        JSONObject()
            .put("name", nic.name)
            .put("index", nic.index)
            .put("mtu", nic.mtu)
            .put("up", nic.isUp)
            .put("loopback", nic.isLoopback)
            .put("pointToPoint", nic.isPointToPoint)
            .put("multicast", nic.supportsMulticast())
            .put("addrs", JSONArray(nic.interfaceAddresses.map { "${it.address.hostAddress.substringBefore('%')}/${it.networkPrefixLength}" }))
    },
).toString()
