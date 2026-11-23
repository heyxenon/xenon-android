package dev.xenon

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import bind.Bind
import bind.Host
import bind.Xenon
import dev.xenon.tools.Tools
import java.net.NetworkInterface
import java.time.ZoneId
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

// Xenon lives as long as this screen for now; a service will own it later.
class MainActivity : ComponentActivity(), Host {
    private data class Peer(val name: String, val online: Boolean)

    private lateinit var xenon: Xenon
    private lateinit var keys: Keys
    private lateinit var chat: Chat
    private val tools = Tools(this)
    private var error by mutableStateOf<String?>(null)
    private var link by mutableStateOf<String?>(null)
    private var name by mutableStateOf<String?>(null)
    private var peers by mutableStateOf(emptyList<Peer>())
    private var choosing by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        keys = Keys(this)
        val picked = getSharedPreferences("model", MODE_PRIVATE)
        val provider = picked.getString("provider", null)
        val key = provider?.let { keys[it] }
        val settings = JSONObject()
            .put("dir", filesDir.resolve("network").path)
            .put("hostname", Build.MODEL.lowercase().replace(' ', '-'))
            .put("label", Build.MODEL)
            .put("kind", "phone")
            .put("platform", "android")
            .put("zone", ZoneId.systemDefault().id)
            .put("tools", JSONArray(tools.names))
        if (provider != null && key != null) {
            settings.put("model", JSONObject().put("provider", provider).put("name", picked.getString("name", null)).put("key", key))
        }
        choosing = key == null
        Bind.useInterfaces { interfaces() }
        xenon = Bind.new_(settings.toString(), this)
        chat = Chat(xenon)
        thread {
            try {
                xenon.start()
            } catch (e: Exception) {
                runOnUiThread { error = e.message }
            }
        }
        setContent { MaterialTheme { Screen() } }
    }

    override fun onDestroy() {
        xenon.stop()
        super.onDestroy()
    }

    override fun event(topic: String, body: String) = runOnUiThread {
        when (topic) {
            "link" -> link = JSONObject(body).getString("link")
            "up" -> {
                link = null
                name = JSONObject(body).getString("Name")
            }
            "peers" -> {
                val list = JSONArray(body)
                peers = List(list.length()) {
                    val peer = list.getJSONObject(it)
                    Peer(peer.getString("Name"), peer.getBoolean("Online"))
                }
            }
            "removed" -> recreate()
            "step", "done" -> chat.onEvent(topic, body)
            "tool" -> runTool(JSONObject(body))
        }
    }

    private fun runTool(call: JSONObject) {
        val answer = JSONObject().put("id", call.getString("id"))
        runCatching { tools.run(call.getString("name"), call.optJSONObject("arguments") ?: JSONObject()) }
            .onSuccess { answer.put("result", it) }
            .onFailure { answer.put("error", it.message ?: it.toString()) }
        xenon.call("result", answer.toString())
    }

    @Composable
    private fun Screen() {
        val error = error
        val link = link
        val name = name
        Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                error != null -> Text("Couldn't join: $error")
                link != null -> Button(onClick = { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }) {
                    Text("Sign in")
                }
                name == null -> Text("Joining…")
                else -> {
                    Text("This is $name", style = MaterialTheme.typography.titleLarge)
                    for (peer in peers) {
                        Text(if (peer.online) "${peer.name} · online" else "${peer.name} · offline")
                    }
                }
            }
            if (choosing) {
                ModelPicker(xenon) { provider, model, key ->
                    keys[provider] = key
                    getSharedPreferences("model", MODE_PRIVATE).edit().putString("provider", provider).putString("name", model).apply()
                    recreate() // the model is read at startup
                }
            } else {
                ChatScreen(chat, Modifier.weight(1f)) { choosing = true }
            }
        }
    }
}

// Android doesn't let Go read the interface list itself, so the app hands it over.
private fun interfaces(): String = JSONArray(
    NetworkInterface.getNetworkInterfaces().toList().map { nic ->
        JSONObject()
            .put("name", nic.name)
            .put("index", nic.index)
            .put("mtu", nic.mtu)
            .put("up", nic.isUp)
            .put("loopback", nic.isLoopback)
            .put("pointToPoint", nic.isPointToPoint)
            .put("multicast", nic.supportsMulticast())
            .put("addrs", JSONArray(nic.interfaceAddresses.map { "${it.address.hostAddress.substringBefore('%')}/${it.networkPrefixLength}" }))
    },
).toString()
