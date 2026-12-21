package dev.xenon

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Environment
import bind.Bind
import bind.Host
import bind.Xenon
import java.io.File
import java.net.NetworkInterface
import java.time.ZoneId
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

// label is what the device calls itself, such as "Studio Mac".
// model is the model it answers with, or "" when it can't be thought on.
// platform is the system xenon runs on there, or "" on a device without xenon.
// presses is true while it can press on itself, buddyFor are the devices it
// presses on through a Bluetooth pairing, and controlledBy is who controls it, or "".
data class Peer(
    val name: String,
    val online: Boolean,
    val label: String = name,
    val kind: String = "",
    val model: String = "",
    val platform: String = "",
    val presses: Boolean = false,
    val buddyFor: List<String> = emptyList(),
    val controlledBy: String = ""
)

// Network is where this device stands on the network, for a screen to show;
// email is the account that signed it in, once up.
data class Network(
    val error: String? = null,
    val link: String? = null,
    val name: String? = null,
    val peers: List<Peer> = emptyList(),
    val code: String? = null,
    val email: String = ""
) {
    // labelOf is what people call device, as its row shows it: its label, else its name.
    fun labelOf(device: String) = peers.find { it.name == device }?.label ?: device

    // after is the network after an event; other topics leave it as it is.
    fun after(topic: String, body: String): Network = when (topic) {
        "link" -> copy(link = JSONObject(body).getString("link"))
        "code" -> copy(code = JSONObject(body).getString("code"))
        "up" -> up(JSONObject(body))
        "peers" -> copy(peers = peersOf(JSONArray(body)))
        else -> this
    }

    private fun up(node: JSONObject) = copy(
        link = null,
        code = null,
        name = node.getString("Name"),
        email = node.optJSONObject("Account")?.optString("Email").orEmpty()
    )
}

// isTv is true on Android TV and Fire TV.
val Context.isTv get() = getSystemService(UiModeManager::class.java).currentModeType ==
    Configuration.UI_MODE_TYPE_TELEVISION

// joinSettings is what every app tells Xenon about this device.
fun Context.joinSettings(kind: String, platform: String): JSONObject = JSONObject()
    .put("dir", filesDir.resolve("network").path)
    .put("files", receivedFolder().path)
    .put("hostname", Build.MODEL.lowercase().replace(' ', '-'))
    .put("label", Build.MODEL)
    .put("kind", kind)
    .put("platform", platform)
    .put("zone", ZoneId.systemDefault().id)
    .put("version", packageManager.getPackageInfo(packageName, 0).versionName ?: "")
    .put("language", Locale.getDefault().toLanguageTag())
    .put("source", installSource())

// receivedFolder is where files sent here arrive: Download/xenon, which the
// Files app shows and leaving the network never deletes. Android 11 and later
// let an app add files there without a permission; before, it gets its own.
private fun Context.receivedFolder(): File = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    @Suppress("DEPRECATION") // Go writes by path, and MediaStore records the files
    File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "xenon")
} else {
    getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir.resolve("received")
}

// "store" when Google Play installed the app, else "sideload".
private fun Context.installSource(): String = runCatching {
    if (Build.VERSION.SDK_INT >=
        Build.VERSION_CODES.R
    ) {
        packageManager.getInstallSourceInfo(packageName).installingPackageName
    } else {
        null
    }
}.getOrNull().let { if (it == "com.android.vending") "store" else "sideload" }

// startXenon makes a Xenon and joins on a thread of its own, as joining can
// wait minutes for a sign-in. failed hears why it couldn't join.
fun startXenon(settings: JSONObject, host: Host, failed: (String?) -> Unit): Xenon {
    Bind.useInterfaces { interfaces() }
    val xenon = Bind.new_(settings.toString(), host)
    callAsync {
        try {
            xenon.start()
        } catch (e: Exception) {
            // An error with no message still has to show, or joining seems to go on.
            failed(e.message ?: e.toString())
        }
    }
    return xenon
}

// peerOf reads what a device tells the others about itself. It tells its label
// and kind only while online, so its system stands in for its kind.
fun peerOf(name: String, online: Boolean, os: String, state: JSONObject) = Peer(
    name,
    online,
    state.optString("label").ifEmpty { name },
    state.optString("kind").ifEmpty { kindOf(os) },
    state.optString("model"),
    state.optString("platform"),
    state.optBoolean("presses"),
    state.optJSONArray("buddyFor")?.let { list ->
        List(list.length()) {
            list.getString(it)
        }
    }.orEmpty(), // null when none
    state.optString("controlledBy")
)

private fun peersOf(list: JSONArray) = List(list.length()) {
    val peer = list.getJSONObject(it)
    peerOf(
        peer.getString("Name"),
        peer.getBoolean("Online"),
        peer.optString("OS"),
        peer.optJSONObject("State") ?: JSONObject()
    )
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
            .put(
                "addrs",
                JSONArray(
                    nic.interfaceAddresses.map {
                        "${it.address.hostAddress.orEmpty().substringBefore('%')}/${it.networkPrefixLength}"
                    }
                )
            )
    }
).toString()
