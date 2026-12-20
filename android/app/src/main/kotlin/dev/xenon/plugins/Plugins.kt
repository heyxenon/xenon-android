package dev.xenon.plugins

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// When is one thing that sets a plugin off: a schedule, at, or an event it is on, such as "place" with its circle and the state it waits for.
data class When(
    val at: String,
    val on: String,
    val state: String,
    val lat: Double,
    val lon: Double,
    val metres: Double
) {
    constructor(json: JSONObject) : this(
        json.optString("at"),
        json.optString("on"),
        json.optString("state"),
        json.optDouble("lat", 0.0),
        json.optDouble("lon", 0.0),
        json.optDouble("metres", 0.0)
    )
}

// Plugin is one of the programs xenon wrote to run on this phone, as Go lists it: code that uses only its tools, or a prompt it thinks about.
data class Plugin(
    val name: String,
    val title: String,
    val about: String,
    val triggers: List<When>,
    val tools: List<String>,
    val code: String,
    val prompt: String,
    // what the review before On stands for, which turning it on sends back
    val review: String,
    val on: Boolean,
    val ran: Instant?,
    val problem: String,
    // when its next schedule comes, while it is on
    val next: Instant?
) {
    constructor(json: JSONObject) : this(
        json.getString("name"),
        json.getString("title"),
        json.getString("about"),
        json.getJSONArray("when").let { triggers ->
            List(triggers.length()) { When(triggers.getJSONObject(it)) }
        },
        json.tools(),
        json.optString("code"),
        json.optString("prompt"),
        json.optString("review"),
        json.optBoolean("on"),
        json.optString("ran").ifEmpty { null }?.let { OffsetDateTime.parse(it).toInstant() },
        json.optString("problem"),
        json.optString("next").ifEmpty { null }?.let { OffsetDateTime.parse(it).toInstant() }
    )
}

// DevicePlugins is one device's plugins, as plugins.everywhere lists them;
// here is this phone, listed first, and a device that is away is not listed.
data class DevicePlugins(
    val device: String,
    val here: Boolean,
    val online: Boolean,
    val plugins: List<Plugin>,
    val problem: String
) {
    constructor(json: JSONObject, here: Boolean) : this(
        json.getString("device"),
        here,
        json.getBoolean("online"),
        plugins(json.getJSONArray("plugins")),
        json.optString("problem")
    )
}

// Ran is one time something set a plugin off: when, how it went, the tools it used, and why it was skipped, failed or refused.
data class Ran(val at: Instant, val outcome: String, val tools: List<String>, val why: String) {
    constructor(json: JSONObject) : this(
        OffsetDateTime.parse(json.getString("at")).toInstant(),
        json.getString("outcome"),
        json.tools(),
        json.optString("why")
    )
}

// Plugins is Go's list of plugins, which its event "plugins" refreshes; changed hears each new list.
class Plugins(
    private val call: (name: String, args: String) -> String,
    private val changed: (List<Plugin>) -> Unit
) {
    var list by mutableStateOf(emptyList<Plugin>())
        private set

    // everywhere is every device's plugins, for the Plugins page; loadEverywhere fills it.
    var everywhere by mutableStateOf(emptyList<DevicePlugins>())
        private set

    // told counts Go's "plugins" events, each a change to some device's plugins or to Pause all, even when this list looks the same.
    var told by mutableIntStateOf(0)
        private set

    // paused is Pause all, which stops the plugins on every device but for Run now.
    var paused by mutableStateOf(false)
        private set

    // One thread tells Go what the phone heard, so it hears it in order.
    private val telling = Executors.newSingleThreadExecutor()

    // Go answers plugins.due only once the runs it started end, so it waits on a thread of its own.
    private val running = Executors.newSingleThreadExecutor()

    fun onEvent(body: String) {
        list = plugins(JSONArray(body))
        told++
        changed(list)
    }

    // load reads this phone's plugins as xenon starts, before Go's first "plugins" event.
    suspend fun load() {
        onEvent(withContext(Dispatchers.IO) { call("plugins", "{}") })
    }

    suspend fun loadEverywhere() {
        val all = JSONObject(withContext(Dispatchers.IO) { call("plugins.everywhere", "{}") })
        val devices = all.getJSONArray("devices")
        everywhere =
            List(devices.length()) { DevicePlugins(devices.getJSONObject(it), here = it == 0) }
        paused = all.getBoolean("paused")
    }

    // Each change comes back as Go's event "plugins", from whichever device it was on, and the page loads again then.
    suspend fun pause(on: Boolean) = change("plugins.pause", JSONObject().put("on", on))

    // reviewed stands for what the person saw before On.
    suspend fun setOn(at: DevicePlugins, plugin: Plugin, on: Boolean) =
        change("plugin.on", named(at, plugin).put("on", on).put("reviewed", plugin.review))

    suspend fun run(at: DevicePlugins, plugin: Plugin) = change("plugin.run", named(at, plugin))

    suspend fun remove(at: DevicePlugins, plugin: Plugin) =
        change("plugin.remove", named(at, plugin))

    private suspend fun change(name: String, args: JSONObject) {
        withContext(Dispatchers.IO) { call(name, args.toString()) }
    }

    suspend fun runs(at: DevicePlugins, plugin: Plugin): List<Ran> {
        val runs =
            JSONArray(
                withContext(Dispatchers.IO) { call("plugin.runs", named(at, plugin).toString()) }
            )
        return List(runs.length()) { Ran(runs.getJSONObject(it)) }
    }

    // named names the plugin to Go, with its device unless it is this phone's.
    private fun named(at: DevicePlugins, plugin: Plugin) =
        JSONObject().put("device", if (at.here) "" else at.device).put("name", plugin.name)

    // Before Go starts there's no one to tell, so the error is dropped.
    fun event(heard: JSONObject) {
        telling.execute { runCatching { call("plugin.event", heard.toString()) } }
    }

    // answer tells Go the person's answer to a plugin's notice: the button pressed or the text typed.
    fun answer(answer: JSONObject) {
        telling.execute { runCatching { call("plugin.answer", answer.toString()) } }
    }

    // Signals that came while Go was starting, as when one started xenon; only the telling thread touches these.
    private var goUp = false
    private val early = ArrayDeque<JSONObject>()

    // signal tells Go of a signal another app sent, which sets off the plugins waiting for its name.
    fun signal(signal: JSONObject) {
        telling.execute {
            if (goUp) return@execute sendSignal(signal)
            // An app that signals in a loop while Go can't start mustn't fill the phone; the newest matter most.
            if (early.size == MOST_EARLY) early.removeFirst()
            early.addLast(signal)
        }
    }

    // wentUp sends the signals that came early, now that Go is on the network; wentDown holds new ones again.
    fun wentUp() {
        telling.execute {
            goUp = true
            early.forEach(::sendSignal)
            early.clear()
        }
    }

    fun wentDown() {
        telling.execute { goUp = false }
    }

    private fun sendSignal(signal: JSONObject) {
        runCatching { call("plugin.signal", signal.toString()) }
    }

    // due runs the schedules that came due, as Due's alarm rings, then calls done.
    fun due(done: () -> Unit) {
        running.execute {
            runCatching { call("plugins.due", "{}") }
            done()
        }
    }
}

private fun plugins(listed: JSONArray) = List(listed.length()) { Plugin(listed.getJSONObject(it)) }

private const val MOST_EARLY = 50 // signals kept while Go starts

private fun JSONObject.tools() =
    optJSONArray("tools")?.let { tools -> List(tools.length()) { tools.getString(it) } }.orEmpty()
