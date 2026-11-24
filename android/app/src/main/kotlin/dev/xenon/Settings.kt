package dev.xenon

import android.content.Context
import android.os.Build
import dev.xenon.tools.Tools
import java.net.NetworkInterface
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject

// Model is the model the agent thinks with, and the key to reach it.
data class Model(val provider: String, val name: String, val key: String)

// settings describes this phone to Xenon.
fun settings(context: Context, tools: Tools, model: Model?): JSONObject {
    val settings = JSONObject()
        .put("dir", context.filesDir.resolve("network").path)
        .put("hostname", Build.MODEL.lowercase().replace(' ', '-'))
        .put("label", Build.MODEL)
        .put("kind", "phone")
        .put("platform", "android")
        .put("zone", ZoneId.systemDefault().id)
        .put("tools", JSONArray(tools.names))
    if (model != null) {
        settings.put("model", JSONObject().put("provider", model.provider).put("name", model.name).put("key", model.key))
    }
    return settings
}

// Android doesn't let Go read the interface list itself, so the app hands it over.
fun interfaces(): String = JSONArray(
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
