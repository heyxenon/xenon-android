package dev.xenon

import android.app.Activity
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import bind.Xenon
import dev.xenon.access.Gate
import dev.xenon.accessibility.Presser
import dev.xenon.chat.Chats
import dev.xenon.chat.Turn
import dev.xenon.devices.Radio
import dev.xenon.devices.listed
import dev.xenon.general.Update
import dev.xenon.model.Accounts
import dev.xenon.model.Endpoints
import dev.xenon.model.Sources
import dev.xenon.plugins.Due
import dev.xenon.plugins.Heard
import dev.xenon.plugins.Plugins
import dev.xenon.shared.R
import dev.xenon.sharing.Encoding
import dev.xenon.sharing.Share
import dev.xenon.sharing.Shared
import dev.xenon.tools.Tools
import dev.xenon.tools.TvTools
import dev.xenon.voice.Voice
import dev.xenon.watch.Player
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// XenonApp is the phone's or TV's DeviceApp. It also answers the person's chat with
// the model they picked, lends this phone to the other devices to control,
// and shares its screen with those that watch it.
class XenonApp : DeviceApp() {
    /** ControlView is who controls this phone and what it controls, each through a pairing. */
    data class ControlView(
        val controlling: List<ControlRow> = emptyList(),
        val controlled: List<ControlRow> = emptyList()
    ) {
        constructor(
            json: JSONObject
        ) : this(rows(json.optJSONArray("controlling")), rows(json.optJSONArray("controlled")))
    }

    /** ControlRow is a device in a ControlView; busy is the device controlling through its pairing now, or "". */
    data class ControlRow(val device: String, val online: Boolean, val busy: String) {
        constructor(
            json: JSONObject
        ) : this(json.getString("device"), json.getBoolean("online"), json.getString("busy"))
    }

    override val gate = Gate(this, MainActivity::class.java, ::call)

    // Some tools read the app's context as they're made, which it has only
    // once the app starts.
    override val tools by lazy {
        if (isTv) TvTools(this, gate) else Tools(this, gate, ::yesOrNo)
    }

    // question is what Go asks the person now, shown over xenon's screen.
    var question by mutableStateOf<Question?>(null)
        private set

    private val keys by lazy { Keys(this) }
    private val blockStore by lazy { BlockStore(this) }
    private lateinit var bluetooth: Radio
    private var sharing: Shared? = null
    private val pressing = Executors.newSingleThreadExecutor()

    // Kept here so the chats outlive a rejoin.
    val chats = Chats(::call) { network.name }

    val accounts = Accounts(::call)
    val sources = Sources(::call)
    val endpoints = Endpoints(::call)
    val plugins = Plugins(::call) { heard.arm(it) }
    private lateinit var heard: Heard

    // wantsPlaces is true once a plugin here waits for a place.
    val wantsPlaces get() = ::heard.isInitialized && heard.wantsPlaces

    // Its speaker and its settings need the app's services, which it has only once it starts.
    val voice by lazy { Voice(this, ::call) { xenon.hear(it) } }

    // Who answers, as the person last chose: this phone's own model, the
    // device it thinks on, both, or neither.
    var model by mutableStateOf<Model?>(null)
        private set
    var thinkingOn by mutableStateOf<String?>(null)
        private set

    val answers get() = model != null || thinkingOn != null

    // status is Go's word for who answers, such as model.nothing_answers, or null when all is well.
    var status by mutableStateOf<String?>(null)
        private set

    // The providers Go lists, each with its models; loadModels fills it.
    var providers by mutableStateOf(emptyList<JSONObject>())
        private set

    private val start by lazy { getSharedPreferences(START, MODE_PRIVATE) }

    // Each onboarding page shows once.
    var welcomed by mutableStateOf(false)
        private set
    var permissionsAsked by mutableStateOf(false)
        private set
    var agreedToAi by mutableStateOf(false)
        private set

    fun welcome() {
        start.edit().putBoolean("welcomed", true).apply()
        welcomed = true
    }

    fun askedPermissions() {
        start.edit().putBoolean("permissions", true).apply()
        permissionsAsked = true
    }

    fun agreeToAi() {
        start.edit().putBoolean("ai", true).apply()
        agreedToAi = true
    }

    override fun onCreate() {
        app = this
        // before joining, as Go may ask for it once on the network
        bluetooth = Radio(this, MainActivity::class.java, keys)
        welcomed = start.getBoolean("welcomed", false)
        permissionsAsked = start.getBoolean("permissions", false)
        agreedToAi = start.getBoolean("ai", false)
        model = pickedModel()
        thinkingOn = getSharedPreferences(PICKED, MODE_PRIVATE).getString("think_on", null)
        super.onCreate()
        heard = Heard(this, plugins)
        Update.keepUpdated(this)
        // Android forgets the places it watched when the phone restarts.
        MainScope().launch { runCatching { plugins.load() } }
    }

    // deviceSettings also tells what this phone can do for control as it
    // joins: be a Bluetooth keyboard and touchscreen from Android 9, ring an
    // iPhone's xenon through the doorbell, listen for other devices' doorbells,
    // and press on itself while Presser is on.
    override fun deviceSettings(): JSONObject {
        val buddy =
            packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH) &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        return settings(
            this,
            tools,
            pickedModel(),
            getSharedPreferences(PICKED, MODE_PRIVATE).getString("think_on", null)
        )
            .put("buddy", buddy)
            .put("touch", buddy) // a buddy is a touchscreen too
            .put("doorbell", bluetooth.rings)
            .put("listens", bluetooth.listens)
            .put("presses", Presser.current != null)
    }

    override fun radio(op: String) = bluetooth.run(op)

    // What xenon says keeps Go's order: its sound comes on Go's thread, so the device voice and hushing do too.
    override fun event(topic: String, body: String) {
        when (topic) {
            "speak" -> voice.mouth.say(JSONObject(body).getString("text"))

            "hush" -> voice.mouth.hush()

            "turn" -> {
                keepAwake(JSONObject(body))
                super.event(topic, body)
            }

            else -> super.event(topic, body)
        }
    }

    // With the screen off Android suspends the CPU, which would hold up a turn this phone runs, often for another device, until someone wakes the phone.
    private val answering by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "xenon:answering"
        ).apply { setReferenceCounted(false) }
    }

    // On Go's thread, so the phone stays awake from the turn's start.
    private fun keepAwake(turn: JSONObject) {
        if (!chats.isHere(turn.getString("device"))) return
        if (turn.getString("state") ==
            Turn.RUNNING
        ) {
            answering.acquire(TURN_LIMIT)
        } else {
            answering.release()
        }
    }

    override fun speech(pcm: ByteArray) = voice.mouth.speech(pcm)

    override fun played() = voice.mouth.played()

    override fun press(input: String) = Presser.current?.press(input)
        ?: throw Exception("Turn on xenon in this phone's Accessibility settings.")

    override fun frame(device: String, frame: ByteArray) {
        if (device == watching) player?.play(frame)
    }

    // An account's sign-in opens in a browser tab over xenon, closed once Go
    // tells how it went; the browser comes back to Go in this process, which
    // the Running service keeps alive. Go calls it from its own thread.
    override fun openURL(url: String) {
        main.post {
            MainActivity.shown?.openSignIn(url)
                ?: startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK
                    )
                )
        }
    }

    // The network identity is in Block Store too, so a reinstall joins as the
    // same device; Go asks for it from its own thread, before it joins.
    override fun secret(name: String) =
        keys[name] ?: if (name == NETWORK_STATE) blockStore[name].orEmpty() else ""

    override fun setSecret(name: String, secret: String) {
        keys[name] = secret
        if (name == NETWORK_STATE) blockStore[name] = secret
    }

    override fun show(topic: String, body: String) {
        if (topic in Chats.TOPICS) return chats.onEvent(topic, body)
        if (topic == "sources") return sources.onEvent(body)
        if (topic in Voice.TOPICS) return voice.event(topic, JSONObject(body))
        if (topic == "plugins") return plugins.onEvent(body)
        if (topic == "plugins.next") return Due.set(this, body)
        if (topic == "account") {
            accounts.onEvent(body)
            val account = JSONObject(body)
            if (account.optString("email").isNotEmpty() ||
                account.optString("problem").isNotEmpty()
            ) {
                MainActivity.shown?.closeSignIn()
            }
            return
        }
        super.show(topic, body)
        when (topic) {
            "status" -> status = body.takeIf { JSONObject(it).has("word") }

            "up" -> {
                MainActivity.shown?.closeSignIn()
                voice.joined()
                plugins.wentUp()
            }

            "state" -> {
                own = peerOf(network.name.orEmpty(), true, "", JSONObject(body))
                shownNotice()
            }

            "control" -> {
                control = ControlView(JSONObject(body))
                shownNotice()
            }

            // Only news when the other side ended it, or a tool's control didn't start:
            // Release already closed the remote. The picture stays.
            "released" -> JSONObject(body).let { released ->
                if (controlling != released.getString("target")) return@let
                controlling = null
                said =
                    released.optString("why").ifEmpty { null }?.let { said(it) }
                        ?: getString(R.string.control_ended)
            }

            // Control of a screen no longer shown ends with it, rather than leaving a blank remote.
            "unwatched" -> JSONObject(body).let { ended ->
                val device = ended.getString("device")
                if (watching != device) return@let
                // A watch that failed already said why; else Go may say why it ended.
                said =
                    said ?: ended.optString("error").ifEmpty { null }?.let { said(it) }
                        ?: getString(R.string.control_watch_ended, network.labelOf(device))
                watching = null
                if (controlling == device) release(device)
            }

            "encode" -> encode(JSONObject(body))

            "keyframe" -> sharing?.keyFrame()

            "watchers" -> {
                watchers =
                    JSONObject(body).getJSONArray("devices").let { list ->
                        List(list.length()) { list.getString(it) }
                    }
                shownNotice()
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

    // rejoin also ends control and capturing, which the previous Xenon held.
    override fun rejoin() {
        controlling = null
        watching = null
        watchers = emptyList()
        getSystemService(NotificationManager::class.java).cancel(Notices.SHOWN)
        unshare()
        plugins.wentDown()
        answering.release() // the previous Xenon's turn ends without telling
        super.rejoin()
    }

    // useModel has the phone answer itself with model from now on, which Go
    // takes without a restart; it throws when the model can't be used. Go
    // keeps a key that works and fills in the saved one when model has none.
    suspend fun useModel(model: Model) {
        withContext(Dispatchers.IO) { call("model", who(model, null).toString()) }
        getSharedPreferences(PICKED, MODE_PRIVATE).edit()
            .putString("provider", model.provider)
            .putString("name", model.name)
            .putString("provider_name", model.providerName)
            .remove("think_on")
            .apply()
        this.model = model
        thinkingOn = null
    }

    // local is the model on this phone in use, while there is one.
    val local get() = sources.list.find { it.inUse && it.kind == "local" }

    // runModel starts or stops the model on this phone.
    suspend fun runModel(start: Boolean) {
        withContext(Dispatchers.IO) { call(if (start) "start_model" else "stop_model", "{}") }
    }

    // thinkOn has device answer the chats this phone would, keeping its own model for later; null answers here again.
    suspend fun thinkOn(device: String?) {
        withContext(Dispatchers.IO) { call("model", who(model, device).toString()) }
        getSharedPreferences(PICKED, MODE_PRIVATE).edit().putString("think_on", device).apply()
        thinkingOn = device
    }

    suspend fun loadModels() {
        val listed = JSONArray(withContext(Dispatchers.IO) { call("models", "{}") })
        providers = List(listed.length()) { listed.getJSONObject(it) }
    }

    // firstModelOf is the first model provider lists, or null before the list is loaded.
    fun firstModelOf(provider: String): String? =
        providers.find { it.getString("id") == provider }?.models()?.firstOrNull()?.getString("id")

    // useAccount signs in to provider's account in the browser, which can take
    // minutes, then answers with the first model its plan offers, which Go
    // lists only once it's signed in. It throws why it couldn't.
    suspend fun useAccount(provider: String) {
        val signedIn = accounts.signIn(provider)
        val failed = getString(R.string.account_sign_in_failed, signedIn.name)
        if (signedIn.email.isEmpty()) {
            throw IllegalStateException(
                signedIn.problem.ifEmpty { failed }
            )
        }
        loadModels()
        useModel(
            Model(
                provider,
                firstModelOf(provider) ?: throw IllegalStateException(failed),
                "",
                signedIn.name
            )
        )
    }

    // modelName is a model's name as its provider lists it, such as "GPT-5.5", or its ID when unknown.
    fun modelName(id: String) =
        providers.flatMap { it.models() }.find { it.getString("id") == id }?.getString("name") ?: id

    // pickedModel is the model picked last, or null if none was; Go fills in its key.
    fun pickedModel(): Model? {
        val picked = getSharedPreferences(PICKED, MODE_PRIVATE)
        val provider = picked.getString("provider", null) ?: return null
        val name = picked.getString("name", null) ?: return null
        return Model(provider, name, "", picked.getString("provider_name", null) ?: provider)
    }

    /**
     * send presses input on the device this phone controls, e.g. {"text":"hi"}.
     * Inputs go in order from one thread; a failed one is dropped, and control
     * ending shows on its own.
     */
    fun send(input: JSONObject) {
        val target = controlling ?: return
        pressing.execute {
            runCatching { xenon.call("press", input.put("target", target).toString()) }
        }
    }

    // encode follows Go while anyone watches: the first watcher starts the
    // capture, which Presser answers when on. Go says off once nobody has
    // watched for a while, and the capture ends, with Android's indicator.
    private fun encode(json: JSONObject) {
        if (!json.getBoolean("on")) return unshare()
        val want = Encoding(json)
        sharing?.let { return it.encode(want) }
        val asking = wanted != null
        wanted = want
        if (asking) return
        if (Presser.current != null &&
            MainActivity.resumed == null
        ) {
            bringUp()
        } else {
            MainActivity.resumed?.capture() ?: captureNotice()
        }
    }

    /** waitsForCapture is true while Go wants frames and the person hasn't let Android capture yet. */
    val waitsForCapture get() = wanted != null && sharing == null

    /** share captures this phone's screen with the person's grant, until Go stops wanting frames or Android stops it. */
    fun share(grant: Intent) {
        val want = wanted ?: return
        // Android 14 gives the projection only to a service already in the foreground for it.
        val running = Running.current ?: return refuse()
        running.foreground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION, true)
        val projection =
            getSystemService(MediaProjectionManager::class.java).getMediaProjection(
                Activity.RESULT_OK,
                grant
            )
                ?: return unshared()
        // Android 14 wants it before the display. It also hears Stop in Android's own controls.
        projection.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() = unshared()
            },
            main
        )
        sharing = Share(this, projection, xenon, want)
    }

    /** shareFrom captures this phone's screen with what start makes, such as Presser's screenshots when Android's capture question can't be answered. */
    fun shareFrom(start: (Xenon, Encoding, stopped: () -> Unit) -> Shared) {
        val want = wanted ?: return
        sharing = start(xenon, want, ::unshared)
    }

    /** refuse ends the watches waiting for a picture, as the person said no to capturing. */
    fun refuse() {
        if (sharing != null) return
        wanted = null
        stopShowing()
    }

    fun stopShowing() {
        callAsync { runCatching { xenon.call("stopShowing", "{}") } }
    }

    // release lets go of device, which this phone controls.
    private fun release(device: String) {
        controlling = null
        callAsync {
            runCatching { xenon.call("release", JSONObject().put("target", device).toString()) }
        }
    }

    fun stopControl() {
        callAsync { runCatching { xenon.call("stopControl", "{}") } }
    }

    /** stopTyping ends by's control of device, which this phone types on as its Bluetooth keyboard. */
    fun stopTyping(device: String, by: String) =
        if (by == network.name) release(device) else stopControl()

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
        Running.current?.foreground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION, false)
        if (wanted != null) refuse()
    }

    // shownNotice keeps a notice with Stop while another device controls or
    // watches this phone, so the person can end it from anywhere.
    private fun shownNotice() {
        val notices = getSystemService(NotificationManager::class.java)
        val controlled = controlledNow()
        if (controlled == null && watchers.isEmpty()) return notices.cancel(Notices.SHOWN)
        val showing = getString(R.string.share_showing_phone, watchers.listed())
        val notice =
            noticeIn(
                "asks",
                getString(R.string.asks_channel),
                NotificationManagerCompat.IMPORTANCE_HIGH
            )
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(controlled ?: showing)
                .setContentText(if (controlled != null && watchers.isNotEmpty()) showing else null)
                .setContentIntent(openXenon())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
        if (controlled != null) notice.addAction(stopAction(STOP_CONTROL, R.string.common_stop))
        if (watchers.isNotEmpty()) {
            notice.addAction(
                stopAction(STOP_SHOWING, R.string.share_stop_showing)
            )
        }
        notices.notify(Notices.SHOWN, notice.build())
    }

    // controlledNow says who controls this phone now, or is null: a device
    // pressing on it, or one typing on it as its Bluetooth keyboard.
    fun controlledNow(): String? {
        if (own.controlledBy.isNotEmpty()) {
            return getString(R.string.control_controlled_by, network.labelOf(own.controlledBy))
        }
        val buddy = control.controlling.firstOrNull { it.busy.isNotEmpty() } ?: return null
        return getString(R.string.control_controlling_this_phone, network.labelOf(buddy.device))
    }

    private fun stopAction(what: String, @StringRes label: Int): NotificationCompat.Action {
        val stop =
            PendingIntent.getBroadcast(
                this,
                what.hashCode(),
                Intent(this, Stop::class.java).setAction(what),
                PendingIntent.FLAG_IMMUTABLE
            )
        return NotificationCompat.Action.Builder(0, getString(label), stop).build()
    }

    // Stop ends control or showing from the notice.
    class Stop : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == STOP_CONTROL) app.stopControl() else app.stopShowing()
        }
    }

    // captureNotice asks the person to open xenon, where Android can ask to capture.
    private fun captureNotice() {
        ask(
            getString(R.string.asks_title, watchers.firstOrNull().orEmpty()),
            getString(R.string.asks_text)
        )
    }

    // yesOrNo shows question, Go's words, and waits on a tool's thread for the
    // answer; a stopped call takes the question away unanswered.
    private fun yesOrNo(question: String, yes: String): Boolean {
        val asked = Question(said(question), said(yes))
        main.post {
            // One question shows at a time, so a new one answers the one before no.
            this.question?.answer?.complete(false)
            this.question = asked
            if (MainActivity.resumed == null) ask(asked.text, null)
        }
        try {
            return asked.answer.get()
        } finally {
            main.post {
                if (this.question === asked) this.question = null
                getSystemService(NotificationManager::class.java).cancel(Notices.ASKED)
            }
        }
    }

    // ask leaves a notice that opens xenon, where the question waits.
    private fun ask(title: String, text: String?) {
        getSystemService(NotificationManager::class.java).apply {
            notify(
                Notices.ASKED,
                noticeIn(
                    "asks",
                    getString(R.string.asks_channel),
                    NotificationManagerCompat.IMPORTANCE_HIGH
                )
                    .setContentTitle(title)
                    .setContentText(text)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentIntent(openXenon())
                    .setAutoCancel(true)
                    .build()
            )
        }
    }

    // bringUp brings xenon to the front to answer, which Android allows while
    // Presser is on; it goes back once answered.
    private fun bringUp() {
        if (MainActivity.resumed != null) return
        broughtUp = true
        launchIntent()?.let {
            runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    /** announce tells the other devices whether this phone can press on itself, as Presser turns on or off. */
    fun announce() {
        xenon.setPresses(Presser.current != null)
    }

    companion object {
        private const val PICKED = "model"
        private const val START = "start"
        private const val NETWORK_STATE = "network.state"
        private const val STOP_CONTROL = "stop_control"
        private const val STOP_SHOWING = "stop_showing"

        // Bounds the wake lock should a turn's end never be told.
        private const val TURN_LIMIT = 30 * 60 * 1000L

        /** app is this app, for the screens and services that control and share through it. */
        lateinit var app: XenonApp
            private set

        // What the screen shows of control and sharing, changed on the main thread.
        var own by mutableStateOf(Peer("", true)) // this phone, as the others see it
        var control by mutableStateOf(ControlView())
        var controlling by mutableStateOf<String?>(null)
        var watching by mutableStateOf<String?>(null)
        var said by mutableStateOf<String?>(null)
        var watchers by mutableStateOf(emptyList<String>()) // the devices watching this screen now
        var wanted: Encoding? = null // what Go wants encoded, while anyone watches

        // a watch Go started itself, which the picture needn't ask for again
        var openedByTool: String? = null
        var broughtUp = false // xenon came to the front by itself to answer

        /** player shows the watched screen while the remote is open; Go's threads feed it frames. */
        @Volatile var player: Player? = null
    }
}

// openXenon is what a notice tapped opens: xenon, as it was last left.
fun Context.openXenon(): PendingIntent? =
    launchIntent()?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) }

// launchIntent opens xenon, or is null where Android has no launcher entry for it.
fun Context.launchIntent(): Intent? = packageManager.getLaunchIntentForPackage(packageName)

// models are a provider's models, as Go lists them.
fun JSONObject.models(): List<JSONObject> {
    val list = optJSONArray("models") ?: return emptyList()
    return List(list.length()) { list.getJSONObject(it) }
}

// rows reads a ControlView's list, null when it has none.
private fun rows(list: JSONArray?): List<XenonApp.ControlRow> {
    if (list == null) return emptyList()
    return List(list.length()) { XenonApp.ControlRow(list.getJSONObject(it)) }
}
