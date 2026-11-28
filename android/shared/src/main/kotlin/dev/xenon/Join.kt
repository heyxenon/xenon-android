package dev.xenon

import android.content.Context
import android.os.Build
import bind.Bind
import bind.Host
import bind.Xenon
import java.net.NetworkInterface
import java.time.ZoneId
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

// label is what the device calls itself, such as "Studio Mac".
// model is the model it answers with, or "" when it can't be thought on.
// platform is the system xenon runs on there, or "" on a device without xenon.
data class Peer(val name: String, val online: Boolean, val label: String = name, val kind: String = "", val model: String = "", val platform: String = "")

// Network is where this device stands on the network, for a screen to show.
data class Network(
    val error: String? = null,
    val link: String? = null,
    val name: String? = null,
    val peers: List<Peer> = emptyList(),
    val code: String? = null, // the code to add this device by, for one that joins with a code
) {
    // after is the network after an event; other topics leave it as it is.
    fun after(topic: String, body: String): Network = when (topic) {
        "link" -> copy(link = JSONObject(body).getString("link"))
        "code" -> copy(code = JSONObject(body).getString("code"))
        "up" -> copy(link = null, code = null, name = JSONObject(body).getString("Name"))
        "peers" -> copy(peers = peersOf(JSONArray(body)))
        else -> this
    }
}

// joinSettings is what every app tells Xenon about this device.
fun Context.joinSettings(kind: String, platform: String): JSONObject = JSONObject()
    .put("dir", filesDir.resolve("network").path)
    .put("hostname", Build.MODEL.lowercase().replace(' ', '-'))
    .put("label", Build.MODEL)
    .put("kind", kind)
    .put("platform", platform)
    .put("zone", ZoneId.systemDefault().id)

// startXenon makes a Xenon and joins on a thread of its own, as joining can
// wait minutes for a sign-in. failed hears why it couldn't join.
fun startXenon(settings: JSONObject, host: Host, failed: (String?) -> Unit): Xenon {
    Bind.useInterfaces { interfaces() }
    val xenon = Bind.new_(settings.toString(), host)
    thread {
        try {
            xenon.start()
        } catch (e: Exception) {
            // An error with no message still has to show, or joining seems to go on.
            failed(e.message ?: e.toString())
        }
    }
    return xenon
}

// A device tells its label and kind only while online, so its system stands in for its kind.
private fun peersOf(list: JSONArray) = List(list.length()) {
    val peer = list.getJSONObject(it)
    val name = peer.getString("Name")
    val state = peer.optJSONObject("State") ?: JSONObject()
    val kind = state.optString("kind").ifEmpty { kindOf(peer.optString("OS")) }
    Peer(name, peer.getBoolean("Online"), state.optString("label").ifEmpty { name }, kind, state.optString("model"), state.optString("platform"))
}

private fun kindOf(os: String) = when (os) {
    "android", "iOS" -> "phone"
    "macOS" -> "laptop"
    "windows", "linux" -> "desktop"
    else -> ""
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
            .put("addrs", JSONArray(nic.interfaceAddresses.map { "${it.address.hostAddress.orEmpty().substringBefore('%')}/${it.networkPrefixLength}" }))
    },
).toString()
