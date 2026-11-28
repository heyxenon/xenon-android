package dev.xenon.watch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.xenon.DeviceApp
import dev.xenon.Keys
import dev.xenon.access.Gate
import dev.xenon.joinSettings
import dev.xenon.shared.R
import dev.xenon.tools.Tools
import org.json.JSONArray

// WatchApp is the watch's DeviceApp.
class WatchApp : DeviceApp() {
    override val gate = Gate(this, MainActivity::class.java)

    // Some tools read the app's context as they're made, which it has only
    // once the app starts.
    override val tools by lazy { Tools(this, gate) }

    private val keys by lazy { Keys(this) }

    // True from the network removing this watch until it joins again.
    var removed by mutableStateOf(false)
        private set

    override fun deviceSettings() = joinSettings("watch", "wearos").put("tools", JSONArray(tools.names)).put("joinWithCode", true)

    // The watch has no Bluetooth to lend, presses nothing for the others and
    // watches no screens, so Go never asks it to.
    override fun radio(op: String): Unit = throw Exception("This device can't be a Bluetooth keyboard.")

    override fun press(input: String): Unit = throw Exception("xenon can't press on this device.")

    override fun frame(device: String, frame: ByteArray) = Unit

    // The watch has no model of its own, so it signs in to no accounts.
    override fun openURL(url: String): Unit = throw Exception(getString(R.string.account_sign_in_on_phone))

    // Secrets such as the watch's network identity stay on the watch.
    override fun secret(name: String) = keys[name].orEmpty()

    override fun setSecret(name: String, secret: String) {
        keys[name] = secret
    }

    override fun show(topic: String, body: String) {
        if (topic == "removed") removed = true
        if (topic == "up") removed = false
        super.show(topic, body)
    }

    // Call it on the main thread.
    fun tryAgain() {
        removed = false
        rejoin()
    }
}
