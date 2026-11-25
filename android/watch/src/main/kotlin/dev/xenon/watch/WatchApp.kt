package dev.xenon.watch

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import bind.Host
import bind.Xenon
import dev.xenon.Network
import dev.xenon.access.Gate
import dev.xenon.joinSettings
import dev.xenon.startXenon
import dev.xenon.tools.Tools
import org.json.JSONArray

// WatchApp owns this watch's Xenon for as long as the process lives, so the
// watch stays on the network and serves its tools. Running keeps the process
// alive while no screen is open.
class WatchApp : Application(), Host {
    private val main = Handler(Looper.getMainLooper())
    val gate = Gate(this, MainActivity::class.java)
    // Some tools read the app's context as they're made, which it has only
    // once the app starts.
    private val tools by lazy { Tools(this, gate) }
    @Volatile private lateinit var xenon: Xenon

    var network by mutableStateOf(Network())
        private set

    override fun onCreate() {
        super.onCreate()
        join()
    }

    // event takes Xenon's events. A tool can wait seconds for a sensor, so it
    // runs on the Go thread that asked.
    override fun event(topic: String, body: String) {
        if (topic == "tool") {
            val answer = tools.answer(body)
            // After a rejoin no call waits for this answer, and Xenon says so.
            runCatching { xenon.call("result", answer) }
            return
        }
        main.post { show(topic, body) }
    }

    private fun show(topic: String, body: String) {
        when (topic) {
            "removed" -> rejoin()
            else -> network = network.after(topic, body)
        }
    }

    private fun join() {
        val settings = joinSettings("watch", "wearos").put("tools", JSONArray(tools.names))
        xenon = startXenon(settings, this) { error ->
            main.post { network = network.copy(error = error) }
        }
    }

    // rejoin swaps in a fresh Xenon after this watch's removal.
    private fun rejoin() {
        xenon.stop()
        network = Network()
        join()
    }
}
