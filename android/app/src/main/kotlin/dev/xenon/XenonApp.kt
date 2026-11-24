package dev.xenon

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import bind.Bind
import bind.Host
import bind.Xenon
import dev.xenon.access.Gate
import dev.xenon.tools.Tools
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

// XenonApp owns this device's Xenon for as long as the process lives, so the
// device stays on the network, serves its tools and answers other devices.
// Running keeps the process alive while no screen is open.
class XenonApp : Application(), Host {
    data class Peer(val name: String, val online: Boolean)

    // Network is where this device stands on the network, for a screen to show.
    data class Network(
        val error: String? = null,
        val link: String? = null,
        val name: String? = null,
        val peers: List<Peer> = emptyList(),
    )

    private val main = Handler(Looper.getMainLooper())
    val gate = Gate(this)
    private val tools = Tools(this, gate)
    private val keys by lazy { Keys(this) }
    @Volatile private lateinit var xenon: Xenon

    // chat is the one chat; it outlives a rejoin.
    val chat = Chat(::call)

    var network by mutableStateOf(Network())
        private set

    val hasModel get() = pickedModel() != null

    override fun onCreate() {
        super.onCreate()
        Bind.useInterfaces { interfaces() }
        join()
    }

    // call runs one of Xenon's calls, such as "ask" or "models".
    fun call(name: String, args: String): String = xenon.call(name, args)

    // useModel saves the model and rejoins, since Xenon reads it only at startup.
    fun useModel(model: Model) {
        keys[model.provider] = model.key
        getSharedPreferences(PICKED, MODE_PRIVATE).edit()
            .putString("provider", model.provider)
            .putString("name", model.name)
            .apply()
        rejoin()
    }

    // event takes Xenon's events. A tool runs on the Go thread that asked, as it
    // can take a while; only what a screen shows moves to the main thread.
    override fun event(topic: String, body: String) {
        if (topic == "tool") {
            runTool(JSONObject(body))
            return
        }
        main.post { show(topic, body) }
    }

    // show applies an event to the network and the chat.
    private fun show(topic: String, body: String) {
        when (topic) {
            "link" -> network = network.copy(link = JSONObject(body).getString("link"))
            "up" -> network = network.copy(link = null, name = JSONObject(body).getString("Name"))
            "peers" -> network = network.copy(peers = peers(JSONArray(body)))
            "removed" -> rejoin()
            "step", "done" -> chat.onEvent(topic, body)
        }
    }

    // join makes a Xenon from the saved settings and starts it off the main
    // thread, as joining can wait minutes for a sign-in.
    private fun join() {
        val xenon = Bind.new_(settings(this, tools, pickedModel()).toString(), this)
        this.xenon = xenon
        thread { start(xenon) }
    }

    private fun start(xenon: Xenon) {
        try {
            xenon.start()
        } catch (e: Exception) {
            main.post { network = network.copy(error = e.message) }
        }
    }

    // rejoin swaps in a fresh Xenon, after a model change or this device's removal.
    private fun rejoin() {
        xenon.stop()
        network = Network()
        join()
    }

    // pickedModel is the model picked last, or null if none was or its key
    // can't be read.
    private fun pickedModel(): Model? {
        val picked = getSharedPreferences(PICKED, MODE_PRIVATE)
        val provider = picked.getString("provider", null) ?: return null
        val name = picked.getString("name", null) ?: return null
        val key = keys[provider] ?: return null
        return Model(provider, name, key)
    }

    // runTool answers a "tool" event with the tool's result or why it failed.
    private fun runTool(call: JSONObject) {
        val answer = JSONObject().put("id", call.getString("id"))
        runCatching { tools.run(call.getString("name"), call.optJSONObject("arguments") ?: JSONObject()) }
            .onSuccess { answer.put("result", it) }
            .onFailure { answer.put("error", it.message ?: it.toString()) }
        xenon.call("result", answer.toString())
    }

    private companion object {
        const val PICKED = "model"
    }
}

private fun peers(list: JSONArray) = List(list.length()) {
    val peer = list.getJSONObject(it)
    XenonApp.Peer(peer.getString("Name"), peer.getBoolean("Online"))
}
