package dev.xenon

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import bind.Host
import bind.Xenon
import dev.xenon.access.Gate
import dev.xenon.tools.Tools

// XenonApp owns this device's Xenon for as long as the process lives, so the
// device stays on the network, serves its tools and answers other devices.
// Running keeps the process alive while no screen is open.
class XenonApp : Application(), Host {
    private val main = Handler(Looper.getMainLooper())
    val gate = Gate(this, MainActivity::class.java)
    // Some tools read the app's context as they're made, which it has only
    // once the app starts.
    private val tools by lazy { Tools(this, gate) }
    private val keys by lazy { Keys(this) }
    @Volatile private lateinit var xenon: Xenon

    // chat is the one chat; it outlives a rejoin.
    val chat = Chat(::call)

    var network by mutableStateOf(Network())
        private set

    val hasModel get() = pickedModel() != null

    override fun onCreate() {
        super.onCreate()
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
            val answer = tools.answer(body)
            // After a rejoin no call waits for this answer, and Xenon says so.
            runCatching { xenon.call("result", answer) }
            return
        }
        main.post { show(topic, body) }
    }

    // show applies an event to the network and the chat.
    private fun show(topic: String, body: String) {
        when (topic) {
            "removed" -> rejoin()
            "step", "done" -> chat.onEvent(topic, body)
            else -> network = network.after(topic, body)
        }
    }

    // join makes a Xenon from the saved settings and starts it.
    private fun join() {
        xenon = startXenon(settings(this, tools, pickedModel()), this) { error ->
            main.post { network = network.copy(error = error) }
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

    private companion object {
        const val PICKED = "model"
    }
}
