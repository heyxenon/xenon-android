package dev.xenon

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.icu.text.ListFormatter
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.xenon.access.Gate
import dev.xenon.accessibility.Presser
import dev.xenon.chat.Chats
import dev.xenon.devices.Radio
import dev.xenon.model.Accounts
import dev.xenon.shared.R
import dev.xenon.sharing.Encoding
import dev.xenon.sharing.Share
import dev.xenon.sharing.Shared
import dev.xenon.sharing.Shots
import dev.xenon.tools.Tools
import dev.xenon.watch.Player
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
        val controlledBy: String = "",
    ) {
        constructor(json: JSONObject) : this(
            json.getString("platform"),
            json.getBoolean("presses"),
            json.getBoolean("buddy"),
            json.optJSONArray("buddyFor")?.let { list -> List(list.length()) { list.getString(it) } }.orEmpty(), // null when none
            json.optBoolean("sharing"), // Go doesn't send it: any device can be watched
            json.optString("controlledBy"),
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

    // status is Go's word for who answers, such as model.loading, or null when all is well;
    // modelFailed is why the model last chosen couldn't be used.
    var status by mutableStateOf<String?>(null)
        private set
    var modelFailed by mutableStateOf<String?>(null)
        private set

    // The providers' names for people, such as "Anthropic", by their IDs.
    var providerNames by mutableStateOf(emptyMap<String, String>())
        private set

    private val start by lazy { getSharedPreferences(START, MODE_PRIVATE) }

    // Onboarding shows once: who answers and the network, then what xenon may use.
    var welcomed by mutableStateOf(false)
        private set
    var permissionsAsked by mutableStateOf(false)
        private set

    fun welcome() {
        start.edit().putBoolean("welcomed", true).apply()
        welcomed = true
    }

    fun askedPermissions() {
        start.edit().putBoolean("permissions", true).apply()
        permissionsAsked = true
    }

    // screenAllowed is the person's yes to the model showing this screen, asked once.
    val screenAllowed get() = start.getBoolean(SCREEN_ALLOWED, false)

    fun allowScreen() {
        start.edit().putBoolean(SCREEN_ALLOWED, true).apply()
        showScreen(true)
    }

    // showScreen is the person's "Show this screen to your devices", which Go
    // forgets on leaving, so it's kept here and told again on each join.
    fun showScreen(on: Boolean) {
        start.edit().putBoolean(SHOWS_SCREEN, on).apply()
        if (!on) unshare()
        thread { runCatching { xenon.call("share", JSONObject().put("on", on).toString()) }.onFailure { main.post { said = it.message } } }
    }

    override fun onCreate() {
        app = this
        bluetooth = Radio(this) // before joining, as Go may ask for it once on the network
        welcomed = start.getBoolean("welcomed", false)
        permissionsAsked = start.getBoolean("permissions", false)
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

    // An account's sign-in opens in a browser tab over xenon, closed once Go
    // tells how it went; the browser comes back to Go in this process, which
    // the Running service keeps alive. Go calls it from its own thread.
    override fun openURL(url: String) {
        main.post {
            MainActivity.shown?.openSignIn(url)
                ?: startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    override fun secret(name: String) = keys[name].orEmpty()

    override fun setSecret(name: String, secret: String) {
        keys[name] = secret
    }

    override fun show(topic: String, body: String) {
        if (topic in Chats.TOPICS) return chats.onEvent(topic, body)
        if (topic == "account") {
            accounts.onEvent(body)
            val account = JSONObject(body)
            if (account.optString("email").isNotEmpty() || account.optString("problem").isNotEmpty()) MainActivity.shown?.closeSignIn()
            return
        }
        super.show(topic, body)
        when (topic) {
            "peers" -> {
                val list = JSONArray(body)
                peers = List(list.length()) {
                    val peer = list.getJSONObject(it)
                    Peer(peer.getString("Name"), peer.getBoolean("Online"), State(peer.getJSONObject("State")))
                }
            }
            "status" -> status = body.takeIf { JSONObject(it).has("word") }
            "model" -> modelFailed = JSONObject(body).optString("error").ifEmpty { null }
            "up" -> {
                if (start.getBoolean(SHOWS_SCREEN, false)) showScreen(true)
                MainActivity.shown?.closeSignIn()
            }
            // A tool can turn sharing on too, and the person's switch shows it.
            "state" -> {
                own = State(JSONObject(body))
                if (own.sharing) start.edit().putBoolean(SHOWS_SCREEN, true).apply()
                shownNotice()
            }
            "control" -> control = ControlView(JSONObject(body))
            // Only news when the other side ended it, or a tool's control didn't start:
            // Release already closed the remote. The picture stays.
            "released" -> JSONObject(body).let { released ->
                if (controlling != released.getString("target")) return@let
                controlling = null
                said = released.optString("why").ifEmpty { null }?.let { said(it) } ?: getString(R.string.control_ended)
            }
            "unwatched" -> if (watching == JSONObject(body).getString("device")) {
                said = said ?: getString(R.string.control_watch_ended, watching) // a watch that failed already said why
                watching = null
            }
            "encode" -> encode(JSONObject(body))
            "keyframe" -> sharing?.keyFrame()
            "watchers" -> {
                watchers = JSONObject(body).getJSONArray("devices").let { list -> List(list.length()) { list.getString(it) } }
                shownNotice()
            }
            "controlAsked" -> askControl(JSONObject(body).getString("device"))
            "controlUnasked" -> if (controlAsked == JSONObject(body).getString("device")) {
                controlAsked = null
                getSystemService(NotificationManager::class.java).cancel(Notices.ASKED)
            }
            "watchOpened" -> JSONObject(body).let { opened ->
                val device = opened.getString("device")
                openedByTool = device
                watching = device
                if (opened.getBoolean("control")) controlling = device
                bringUp()
            }
        }
    }

    // rejoin also ends control and capturing, which the old Xenon held.
    override fun rejoin() {
        controlling = null
        watching = null
        watchers = emptyList()
        getSystemService(NotificationManager::class.java).cancel(Notices.SHOWN)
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

    fun savedKey(provider: String) = keys[provider]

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

    // encode follows Go while anyone watches: the first watcher starts the
    // capture, which Android lets this phone keep for the session, so the
    // person says yes once unless Presser answers it. The last one gone
    // stops only the encoder.
    private fun encode(json: JSONObject) {
        if (!json.getBoolean("on")) {
            wanted = null
            sharing?.encode(null)
            return
        }
        val want = Encoding(json)
        sharing?.let { return it.encode(want) }
        val asking = wanted != null
        wanted = want
        if (asking) return
        if (Presser.current != null && MainActivity.resumed == null) bringUp() else MainActivity.resumed?.capture() ?: captureNotice()
    }

    /** waitsForCapture is true while Go wants frames and the person hasn't let Android capture yet. */
    val waitsForCapture get() = wanted != null && sharing == null

    /** share captures this phone's screen with the person's grant, until Go stops wanting frames or Android stops it. */
    fun share(grant: Intent) {
        val want = wanted ?: return
        // Android 14 gives the projection only to a service already in the foreground for it.
        val running = Running.current ?: return refuse()
        running.foreground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        val projection = getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK, grant)!!
        // Android 14 wants it before the display. It also hears Stop in Android's own controls.
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() = unshared()
        }, main)
        sharing = Share(this, projection, xenon, want)
    }

    /**
     * shareShots captures this phone's screen from Presser's screenshots, about
     * 3 a second, when Android's capture question can't be answered.
     */
    fun shareShots(presser: AccessibilityService) {
        val want = wanted ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return refuse()
        sharing = Shots(presser, xenon, want, ::unshared)
    }

    /** refuse ends the watches waiting for a picture, as the person said no to capturing. */
    fun refuse() {
        if (sharing != null) return
        wanted = null
        stopShowing()
    }

    fun stopShowing() {
        thread { runCatching { xenon.call("stopShowing", "{}") } }
    }

    /** answerControl answers a device asking to control this phone; a yes lets it in from then on without asking. */
    fun answerControl(allow: Boolean) {
        val device = controlAsked ?: return
        controlAsked = null
        getSystemService(NotificationManager::class.java).cancel(Notices.ASKED)
        val answer = JSONObject().put("device", device).put("allow", allow).put("always", allow)
        thread { runCatching { xenon.call("allowControl", answer.toString()) } }
    }

    fun stopControl() {
        thread { runCatching { xenon.call("stopControl", "{}") } }
    }

    // unshare stops capturing this phone's screen.
    private fun unshare() {
        wanted = null
        sharing?.stop()
    }

    // unshared ends the capture once Android stopped the projection; the
    // person stopping it in Android's own controls ends every watch too.
    private fun unshared() {
        sharing?.release()
        sharing = null
        Running.current?.foreground(0)
        if (wanted != null) refuse()
    }

    // shownNotice keeps a notice with Stop while another device controls or
    // watches this phone, so the person can end it from anywhere.
    private fun shownNotice() {
        val notices = getSystemService(NotificationManager::class.java)
        val by = own.controlledBy
        if (by.isEmpty() && watchers.isEmpty()) return notices.cancel(Notices.SHOWN)
        notices.createNotificationChannel(NotificationChannel("asks", getString(R.string.asks_channel), NotificationManager.IMPORTANCE_HIGH))
        val showing = getString(R.string.share_showing_phone, ListFormatter.getInstance().format(watchers))
        val notice = Notification.Builder(this, "asks")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (by.isNotEmpty()) getString(R.string.control_controlled_by, by) else showing)
            .setContentText(if (by.isNotEmpty() && watchers.isNotEmpty()) showing else null)
            .setContentIntent(PendingIntent.getActivity(this, 0, packageManager.getLaunchIntentForPackage(packageName)!!, PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (by.isNotEmpty()) notice.addAction(stopAction(STOP_CONTROL, R.string.common_stop))
        if (watchers.isNotEmpty()) notice.addAction(stopAction(STOP_SHOWING, R.string.share_stop_showing))
        notices.notify(Notices.SHOWN, notice.build())
    }

    private fun stopAction(what: String, @StringRes label: Int): Notification.Action {
        val stop = PendingIntent.getBroadcast(this, what.hashCode(), Intent(this, Stop::class.java).setAction(what), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(null, getString(label), stop).build()
    }

    // Stop ends control or showing from the notice.
    class Stop : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == STOP_CONTROL) app.stopControl() else app.stopShowing()
        }
    }

    private fun askControl(device: String) {
        controlAsked = device
        if (MainActivity.resumed == null && Presser.current == null) ask(getString(R.string.control_asked_phone, device), getString(R.string.control_asked_about)) else bringUp()
    }

    // captureNotice asks the person to open xenon, where Android can ask to capture.
    private fun captureNotice() {
        ask(getString(R.string.asks_title, watchers.firstOrNull().orEmpty()), getString(R.string.asks_text))
    }

    // ask leaves a notice that opens xenon, where the question waits.
    private fun ask(title: String, text: String) {
        getSystemService(NotificationManager::class.java).apply {
            createNotificationChannel(NotificationChannel("asks", getString(R.string.asks_channel), NotificationManager.IMPORTANCE_HIGH))
            notify(Notices.ASKED, Notification.Builder(this@XenonApp, "asks")
                .setContentTitle(title)
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentIntent(PendingIntent.getActivity(this@XenonApp, 0, packageManager.getLaunchIntentForPackage(packageName)!!, PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build())
        }
    }

    // bringUp brings xenon to the front to answer, which Android allows while
    // Presser is on; it goes back once answered.
    private fun bringUp() {
        if (MainActivity.resumed != null) return
        broughtUp = true
        runCatching { startActivity(packageManager.getLaunchIntentForPackage(packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** announce tells the other devices whether this phone can press on itself, as Presser turns on or off. */
    fun announce() {
        xenon.setPresses(Presser.current != null)
    }

    companion object {
        private const val PICKED = "model"
        private const val START = "start"
        private const val SHOWS_SCREEN = "shows_screen"
        private const val SCREEN_ALLOWED = "screen_allowed"
        private const val STOP_CONTROL = "stop_control"
        private const val STOP_SHOWING = "stop_showing"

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
        var watchers by mutableStateOf(emptyList<String>()) // the devices watching this screen now
        var controlAsked by mutableStateOf<String?>(null) // a device waiting for the person to let it control this phone
        var screenAsked by mutableStateOf(false) // the model waiting for the person to show this screen
        var wanted: Encoding? = null // what Go wants encoded, while anyone watches
        var openedByTool: String? = null // a watch Go started itself, which the picture needn't ask for again
        var broughtUp = false // xenon came to the front by itself to answer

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
