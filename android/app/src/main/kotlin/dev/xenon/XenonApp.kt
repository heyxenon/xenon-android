package dev.xenon

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.xenon.access.Gate
import dev.xenon.accessibility.Presser
import dev.xenon.chat.Chats
import dev.xenon.control.Radio
import dev.xenon.screen.Player
import dev.xenon.screen.Share
import dev.xenon.screen.Shared
import dev.xenon.screen.Shots
import dev.xenon.shared.R
import dev.xenon.tools.Tools
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// XenonApp is the phone's DeviceApp. It also answers the person's chat with
// the model they picked, lends this phone to the other devices to control,
// and shares its screen with those that watch it.
class XenonApp : DeviceApp() {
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
            json.optBoolean("sharing"), // Go doesn't send it: any device can be watched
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

    override val gate = Gate(this, MainActivity::class.java)

    // Some tools read the app's context as they're made, which it has only
    // once the app starts.
    override val tools by lazy { Tools(this, gate) }

    private val keys by lazy { Keys(this) }
    private lateinit var bluetooth: Radio
    private var sharing: Shared? = null
    private val pressing = Executors.newSingleThreadExecutor()

    // Kept here so the chats outlive a rejoin.
    val chats = Chats(::call, gate) { network.name }

    val accounts = Accounts(::call)

    // Who answers, as the person last chose: this phone's own model, the
    // device it thinks on, both, or neither.
    var model by mutableStateOf<Model?>(null)
        private set
    var thinkingOn by mutableStateOf<String?>(null)
        private set

    val hasModel get() = model != null
    val answers get() = model != null || thinkingOn != null

    // The providers' names for people, such as "Anthropic", by their IDs.
    var providerNames by mutableStateOf(emptyMap<String, String>())
        private set

    private val start by lazy { getSharedPreferences(START, MODE_PRIVATE) }

    // Onboarding shows once: who answers and the network, then what xenon may use.
    var welcomed by mutableStateOf(false)
        private set
    var permissionsAsked by mutableStateOf(false)
        private set

    // The person's yes to showing this screen to their devices; Android still asks for each share.
    var showsScreen by mutableStateOf(false)
        private set

    fun welcome() {
        start.edit().putBoolean("welcomed", true).apply()
        welcomed = true
    }

    fun askedPermissions() {
        start.edit().putBoolean("permissions", true).apply()
        permissionsAsked = true
    }

    fun showScreen() {
        start.edit().putBoolean("shows_screen", true).apply()
        showsScreen = true
    }

    override fun onCreate() {
        app = this
        bluetooth = Radio(this) // before joining, as Go may ask for it once on the network
        welcomed = start.getBoolean("welcomed", false)
        permissionsAsked = start.getBoolean("permissions", false)
        showsScreen = start.getBoolean("shows_screen", false)
        model = pickedModel()
        thinkingOn = getSharedPreferences(PICKED, MODE_PRIVATE).getString("think_on", null)
        super.onCreate()
    }

    // deviceSettings also tells what this phone can do for control as it
    // joins: be a Bluetooth keyboard and touchscreen from Android 9, and press
    // on itself while Presser is on.
    override fun deviceSettings(): JSONObject {
        val buddy = packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        return settings(this, tools, pickedModel(), getSharedPreferences(PICKED, MODE_PRIVATE).getString("think_on", null))
            .put("buddy", buddy)
            .put("touch", buddy) // a buddy is a touchscreen too
            .put("presses", Presser.current != null)
    }

    override fun radio(op: String) = bluetooth.run(op)

    override fun press(input: String) = Presser.current?.press(input) ?: throw Exception("Turn on xenon in this phone's Accessibility settings.")

    override fun frame(device: String, frame: ByteArray) {
        if (device == watching) player?.play(frame)
    }

    // The browser comes back to Go in this process, which the Running service keeps alive.
    override fun openURL(url: String) {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun secret(name: String) = keys[name].orEmpty()

    override fun setSecret(name: String, secret: String) {
        keys[name] = secret
    }

    override fun show(topic: String, body: String) {
        if (topic in Chats.TOPICS) return chats.onEvent(topic, body)
        if (topic == "account") return accounts.onEvent(body)
        super.show(topic, body)
        when (topic) {
            "peers" -> {
                val list = JSONArray(body)
                peers = List(list.length()) {
                    val peer = list.getJSONObject(it)
                    Peer(peer.getString("Name"), peer.getBoolean("Online"), State(peer.getJSONObject("State")))
                }
            }
            "state" -> own = State(JSONObject(body))
            "control" -> control = ControlView(JSONObject(body))
            // Only news when the other side ended it: Release already closed the remote.
            "released" -> if (controlling == JSONObject(body).getString("target")) {
                controlling = null
                said = getString(R.string.control_ended)
            }
            "unwatched" -> if (watching == JSONObject(body).getString("device")) {
                said = said ?: getString(R.string.control_watch_ended, watching) // a watch that failed already said why
                watching = null
            }
            "asked" -> ask(JSONObject(body).getString("device"))
            "unasked" -> {
                askedBy = null
                getSystemService(NotificationManager::class.java).cancel(Notices.ASKED)
            }
            "unshare" -> unshare()
            "encode" -> sharing?.encode(JSONObject(body).getBoolean("on"))
            "keyframe" -> sharing?.keyFrame()
        }
    }

    // rejoin also ends control and sharing, which the old Xenon held.
    override fun rejoin() {
        controlling = null
        watching = null
        unshare()
        super.rejoin()
    }

    // useModel has the phone answer with model from now on, which Go takes
    // without a restart; it throws when the model can't be used. An
    // account's model, such as ChatGPT's, has no key.
    suspend fun useModel(model: Model) {
        withContext(Dispatchers.IO) { call("model", who(model, thinkingOn).toString()) }
        if (model.key.isNotEmpty()) keys[model.provider] = model.key
        getSharedPreferences(PICKED, MODE_PRIVATE).edit()
            .putString("provider", model.provider)
            .putString("name", model.name)
            .putString("provider_name", model.providerName)
            .putBoolean("keyless", model.key.isEmpty())
            .apply()
        this.model = model
    }

    // thinkOn has device answer the chats this phone would, keeping the phone's own model for later.
    suspend fun thinkOn(device: String?) {
        withContext(Dispatchers.IO) { call("model", who(model, device).toString()) }
        getSharedPreferences(PICKED, MODE_PRIVATE).edit().putString("think_on", device).apply()
        thinkingOn = device
    }

    suspend fun loadProviderNames() {
        val listed = JSONArray(withContext(Dispatchers.IO) { call("models", "{}") })
        providerNames = List(listed.length()) { listed.getJSONObject(it) }.associate { it.getString("id") to it.getString("name") }
    }

    // pickedModel is the model picked last, or null if none was or its key
    // can't be read.
    fun pickedModel(): Model? {
        val picked = getSharedPreferences(PICKED, MODE_PRIVATE)
        val provider = picked.getString("provider", null) ?: return null
        val name = picked.getString("name", null) ?: return null
        val key = if (picked.getBoolean("keyless", false)) "" else keys[provider] ?: return null
        return Model(provider, name, key, picked.getString("provider_name", null) ?: provider)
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
        val running = Running.current ?: return refuse()
        running.foreground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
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
        if (!showsScreen) return refuse()
        askedBy = device
        MainActivity.resumed?.capture() ?: if (Presser.current != null) {
            broughtUp = true
            startActivity(packageManager.getLaunchIntentForPackage(packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            getSystemService(NotificationManager::class.java).apply {
                createNotificationChannel(NotificationChannel("asks", getString(R.string.asks_channel), NotificationManager.IMPORTANCE_HIGH))
                notify(Notices.ASKED, Notification.Builder(this@XenonApp, "asks")
                    .setContentTitle(getString(R.string.asks_title, device))
                    .setContentText(getString(R.string.asks_text))
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentIntent(PendingIntent.getActivity(this@XenonApp, 0, packageManager.getLaunchIntentForPackage(packageName)!!, PendingIntent.FLAG_IMMUTABLE))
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
        Running.current?.foreground(0)
        tellSharing(false)
    }

    // tellSharing tells the other devices whether this screen can be watched
    // now, off the main thread: turning it off closes every watch.
    private fun tellSharing(on: Boolean) {
        thread {
            try {
                xenon.call("share", JSONObject().put("on", on).toString())
            } catch (e: Exception) {
                main.post {
                    said = e.message
                    sharing?.stop() // so the screen is never captured while the switch shows off
                }
            }
        }
    }

    /** announce tells the other devices whether this phone can press on itself, as Presser turns on or off. */
    fun announce() {
        xenon.setPresses(Presser.current != null)
    }

    companion object {
        private const val PICKED = "model"
        private const val START = "start"

        /** app is this app, for the screens and services that control and share through it. */
        lateinit var app: XenonApp
            private set

        // What the screen shows of control and sharing, changed on the main thread.
        var peers by mutableStateOf(emptyList<Peer>())
        var own by mutableStateOf(State())
        var control by mutableStateOf(ControlView())
        var controlling by mutableStateOf<String?>(null)
        var watching by mutableStateOf<String?>(null)
        var said by mutableStateOf<String?>(null)
        var askedBy: String? = null // a device waiting for the person to share this screen
        var broughtUp = false // xenon came to the front by itself to answer an ask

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
private fun rows(list: JSONArray?) = List(list?.length() ?: 0) { XenonApp.ControlRow(list!!.getJSONObject(it)) }
