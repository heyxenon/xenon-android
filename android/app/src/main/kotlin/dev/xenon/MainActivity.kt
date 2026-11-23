package dev.xenon

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import java.net.NetworkInterface
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

// Xenon lives as long as this screen for now; a service will own it later.
class MainActivity : ComponentActivity(), Host {
    private data class Peer(val name: String, val online: Boolean)

    private lateinit var xenon: Xenon
    private var error by mutableStateOf<String?>(null)
    private var link by mutableStateOf<String?>(null)
    private var name by mutableStateOf<String?>(null)
    private var peers by mutableStateOf(emptyList<Peer>())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = JSONObject()
            .put("dir", filesDir.resolve("network").path)
            .put("hostname", Build.MODEL.lowercase().replace(' ', '-'))
            .put("label", Build.MODEL)
            .put("kind", "phone")
            .put("platform", "android")
        Bind.useInterfaces { interfaces() }
        xenon = Bind.new_(settings.toString(), this)
        announce()
        thread {
            try {
                xenon.start()
            } catch (e: Exception) {
                runOnUiThread { error = e.message }
            }
        }
        setContent { MaterialTheme { Screen() } }
    }

    override fun radio(op: String): Unit = throw Exception("This phone can't be a keyboard yet.")

    override fun press(input: String): Unit = throw Exception("This phone can't press on itself yet.")

    // announce tells the other devices what this one can do for control.
    private fun announce() {
        val bluetooth = packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
        xenon.setBuddy(bluetooth && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) // Bluetooth keyboards came in Android 9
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
        }
    }

    @Composable
    private fun Screen() {
        val error = error
        val link = link
        val name = name
        Column(Modifier.safeDrawingPadding().padding(24.dp)) {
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
