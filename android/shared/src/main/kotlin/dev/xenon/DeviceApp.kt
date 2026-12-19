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
import dev.xenon.access.NeedCard
import dev.xenon.tools.AppTools
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import org.json.JSONObject

// DeviceApp owns this device's Xenon for as long as the process lives, so the
// device stays on the network and serves its tools. Running keeps the process
// alive while no screen is open.
abstract class DeviceApp :
    Application(),
    Host {
    protected val main = Handler(Looper.getMainLooper())

    // xenon is this device's Go side; a rejoin swaps in a fresh one.
    @Volatile protected lateinit var xenon: Xenon
        private set

    // gate checks what the app's tools need; the app's screen asks through it.
    abstract val gate: Gate

    protected abstract val tools: AppTools

    var network by mutableStateOf(Network())
        private set

    // deviceSettings is what the app tells Xenon each time it joins.
    protected abstract fun deviceSettings(): JSONObject

    override fun onCreate() {
        super.onCreate()
        join()
    }

    // call runs one of Xenon's calls, such as "send" or "models".
    fun call(name: String, args: String): String = xenon.call(name, args)

    // runningTools are the tool calls under way, by id, each on its own thread.
    private val runningTools = ConcurrentHashMap<String, Thread>()

    // event takes Xenon's events. A tool runs on a thread of its own, as it can
    // take a while; everything else moves to the main thread.
    override fun event(topic: String, body: String) {
        when (topic) {
            "tool" -> runTool(body)

            // Nothing waits for the call's result any more, as when its turn was stopped.
            "cancel_tool" -> runningTools[JSONObject(body).getString("id")]?.interrupt()

            else -> main.post { show(topic, body) }
        }
    }

    // An app that speaks plays Go's speech and counts what it said itself.
    override fun speech(pcm: ByteArray) {}

    override fun played(): Long = 0

    // runTool runs the call in a "tool" event; interrupting its thread stops it.
    private fun runTool(body: String) {
        val id = JSONObject(body).getString("id")
        val running = thread(start = false) {
            val answer = tools.answer(body)
            runningTools.remove(id)
            // After a rejoin or a cancel no call waits for this answer, and Xenon says so.
            runCatching { xenon.call("result", answer) }
        }
        runningTools[id] = running
        running.start()
    }

    // show applies an event to the network, on the main thread. An app that
    // takes more events handles those first.
    protected open fun show(topic: String, body: String) {
        when (topic) {
            "removed" -> rejoin()
            "need" -> gate.show(needCard(JSONObject(body)))
            else -> network = network.after(topic, body)
        }
    }

    // needCard is Go's card in the app's own accesses, or null for none.
    private fun needCard(card: JSONObject): NeedCard? {
        val accesses = tools.accessesNamed(card.optString("access"))
        return if (accesses.isEmpty()) null else NeedCard(card.getString("id"), accesses)
    }

    // One rejoin at a time, so a second one stops the Xenon the first started instead of leaving it on the network.
    private val rejoins = Executors.newSingleThreadExecutor()

    // Stopping the old Go side can take seconds, as it lets go of what it controls, so it stops off the main thread.
    open fun rejoin() {
        rejoins.execute {
            xenon.stop()
            main.post { network = Network() }
            join()
        }
    }

    // It can take a minute, so call it off the main thread; when it throws, the device stays on the network.
    // Go then says "removed", which rejoins.
    fun leave(anyway: Boolean) {
        call("leave", JSONObject().put("anyway", anyway).toString())
    }

    // Deletes the account and every device of its network, so call it off the main thread. Go then says "removed".
    fun deleteAccount() {
        call("network.delete", "{}")
    }

    private fun join() {
        xenon = startXenon(deviceSettings(), this) { error ->
            main.post { network = network.copy(error = error) }
        }
    }
}
