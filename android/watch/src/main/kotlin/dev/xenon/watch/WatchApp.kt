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
import dev.xenon.joinSettings
import dev.xenon.startXenon

// WatchApp owns this watch's Xenon for as long as the process lives.
class WatchApp : Application(), Host {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private lateinit var xenon: Xenon

    var network by mutableStateOf(Network())
        private set

    override fun onCreate() {
        super.onCreate()
        join()
    }

    override fun event(topic: String, body: String) {
        main.post { show(topic, body) }
    }

    private fun show(topic: String, body: String) {
        when (topic) {
            "removed" -> rejoin()
            else -> network = network.after(topic, body)
        }
    }

    private fun join() {
        xenon = startXenon(joinSettings("watch", "wearos"), this) { error ->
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
