package dev.xenon.watch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.xenon.DeviceApp
import dev.xenon.Keys
import dev.xenon.access.Gate
import dev.xenon.devices.Radio
import dev.xenon.joinSettings
import dev.xenon.shared.R
import dev.xenon.tools.Tools
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

// WatchApp is the watch's DeviceApp.
class WatchApp : DeviceApp() {
    override val gate = Gate(this, MainActivity::class.java, ::call)

    // Some tools read the app's context as they're made, which it has only
    // once the app starts.
    override val tools by lazy { Tools(this, gate) }

    private val keys by lazy { Keys(this) }
    private lateinit var bluetooth: Radio

    // Its speaker needs the app's services, which it has only once it starts.
    val talk by lazy { Talk(this, ::call) { xenon.hear(it) } }

    private val picked by lazy { getSharedPreferences(PICKED, MODE_PRIVATE) }

    // answerer is the device that answers this watch's chats, and hears it talk, or null until the person picks one.
    var answerer by mutableStateOf<String?>(null)
        private set

    // True from the network removing this watch until it joins again.
    var removed by mutableStateOf(false)
        private set

    // True once the person agreed to the AI notice, which shows before the first question.
    var agreedToAi by mutableStateOf(false)
        private set

    // Go learns that this watch can be a keyboard only as it joins, so it joins again once Radio finds out.
    override fun onCreate() {
        // before joining, as Go may ask for it once on the network
        bluetooth = Radio(this, MainActivity::class.java, keys, ::rejoin)
        answerer = picked.getString(THINK_ON, null)
        agreedToAi = picked.getBoolean(AGREED_TO_AI, false)
        super.onCreate()
    }

    // deviceSettings also tells what this watch can do for control as it
    // joins: be a Bluetooth keyboard and touchscreen where its Bluetooth
    // allows, ring an iPhone's xenon through the doorbell, and listen for
    // other devices' doorbells.
    override fun deviceSettings(): JSONObject = joinSettings("watch", "wearos")
        .put("tools", JSONArray(tools.names))
        .put("buddy", bluetooth.keyboard)
        .put("touch", bluetooth.keyboard)
        .put("doorbell", bluetooth.rings)
        .put("listens", bluetooth.listens)
        .put("joinWithCode", true)
        .put("model", JSONObject().put("thinkOn", answerer))

    // answerWith has device answer this watch's chats from now on.
    fun answerWith(device: String) {
        answerer = device
        picked.edit().putString(THINK_ON, device).apply()
        thread { runCatching { call("model", JSONObject().put("thinkOn", device).toString()) } }
    }

    fun agreeToAi() {
        agreedToAi = true
        picked.edit().putBoolean(AGREED_TO_AI, true).apply()
    }

    override fun radio(op: String) = bluetooth.run(op)

    // What the other device says keeps Go's order: its sound comes on Go's thread, so the device voice and hushing do too.
    override fun event(topic: String, body: String) {
        when (topic) {
            "speak" -> talk.mouth.say(JSONObject(body).getString("text"))
            "hush" -> talk.mouth.hush()
            else -> super.event(topic, body)
        }
    }

    override fun speech(pcm: ByteArray) = talk.mouth.speech(pcm)

    override fun played() = talk.mouth.played()

    private var allowed: String? = null // the last card allowed

    // The watch has no room for the card, so it asks at once while in front; call it on the main thread.
    fun allowWhileInFront() {
        val card = gate.card ?: return
        if (gate.asker == null || card.id == allowed) return
        allowed = card.id
        gate.answer(true)
    }

    // The watch presses nothing for the others and watches no screens, so Go never asks it to.
    override fun press(input: String): Unit = throw Exception("xenon can't press on this device.")

    override fun frame(device: String, frame: ByteArray) = Unit

    // The watch has no model of its own, so it signs in to no accounts.
    override fun openURL(url: String): Unit =
        throw Exception(getString(R.string.account_sign_in_on_phone))

    // Secrets such as the watch's network identity stay on the watch.
    override fun secret(name: String) = keys[name].orEmpty()

    override fun setSecret(name: String, secret: String) {
        keys[name] = secret
    }

    override fun show(topic: String, body: String) {
        if (topic in Talk.TOPICS) return talk.event(topic, JSONObject(body))
        if (topic == "removed") removed = true
        if (topic == "up") removed = false
        super.show(topic, body)
        if (topic == "need") allowWhileInFront()
    }

    // Call it on the main thread.
    fun tryAgain() {
        removed = false
        rejoin()
    }

    private companion object {
        const val PICKED = "model"
        const val THINK_ON = "think_on"
        const val AGREED_TO_AI = "agreed_to_ai"
    }
}
