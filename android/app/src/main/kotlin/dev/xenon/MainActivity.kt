package dev.xenon

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.concurrent.thread
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    // Once the person allows Nearby devices, the phone can tell the others its Bluetooth name.
    private val allowing = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { XenonService.running?.announce() }

    // Whatever the person answers Android goes to Go, so a device waiting to watch hears no as well.
    private val capturing = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) XenonService.running?.share(result.data!!) else XenonService.running?.refuse()
        if (XenonService.broughtUp) { // only to answer the ask: back to what was on screen, which is what is watched
            XenonService.broughtUp = false
            moveTaskToBack(true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startForegroundService(Intent(this, XenonService::class.java))
        // Android 13 shows that Xenon is on only once notifications are allowed.
        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()
        // Android 17 lets an app reach devices on its own Wi-Fi only once this is
        // allowed; until then every screen and press goes through the server.
        val network = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) listOf(Manifest.permission.ACCESS_LOCAL_NETWORK) else emptyList()
        val asks = (notifications + network).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (asks.isNotEmpty()) allowing.launch(asks.toTypedArray())
        setContent { MaterialTheme { Screen() } }
    }

    // Android shows its capture question only over an app in front, so an ask
    // that came while this one was away waits for it here.
    override fun onResume() {
        super.onResume()
        resumed = this
        if (XenonService.askedBy != null) capture()
    }

    override fun onPause() {
        resumed = null
        super.onPause()
    }

    /** capture asks the person whether Android may let this phone's screen be watched. */
    fun capture() {
        val asked = XenonService.askedBy != null
        XenonService.askedBy = null
        getSystemService(NotificationManager::class.java).cancel(XenonService.ASKED)
        capturing.launch(captureIntent())
        if (asked) Presser.current?.share()
    }

    private fun call(name: String, args: JSONObject, done: () -> Unit) {
        if (name == "pair" && !bluetoothAllowed()) {
            allowing.launch(bluetoothPermissions)
            return
        }
        val xenon = XenonService.running?.xenon ?: return
        XenonService.said = null
        thread {
            try {
                xenon.call(name, args.toString())
                runOnUiThread(done)
            } catch (e: Exception) {
                runOnUiThread { XenonService.said = e.message; done() } // a failed forget still forgets
            }
        }
    }

    @Composable
    private fun Screen() {
        val error = XenonService.error
        val link = XenonService.link
        val name = XenonService.name
        val remote = XenonService.controlling ?: XenonService.watching
        Column(Modifier.safeDrawingPadding().padding(24.dp)) {
            when {
                error != null -> Text("Couldn't join: $error")
                link != null -> Button(onClick = { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }) {
                    Text("Sign in")
                }
                name == null -> Text("Joining…")
                remote != null -> RemoteScreen(remote, ::call, Modifier.weight(1f))
                else -> {
                    Text("This is $name", style = MaterialTheme.typography.titleLarge)
                    ShareSwitch(::capture)
                    for (peer in XenonService.peers) key(peer.name) { PeerRow(peer, ::call) }
                    if (Presser.current == null) Presses()
                }
            }
            XenonService.said?.let { Text(it) }
        }
    }

    // Presses asks to turn on Presser, saying first what it does, as Play asks of an accessibility service.
    @Composable
    private fun Presses() {
        var asking by remember { mutableStateOf(false) }
        var restricted by remember { mutableStateOf(installedFromFile()) }
        Row {
            Text("Let your other devices press on this phone", Modifier.weight(1f))
            Button(onClick = { asking = true }) { Text("Turn on") }
        }
        if (asking) {
            AlertDialog(
                onDismissRequest = { asking = false },
                title = { Text("Let your other devices press on this phone?") },
                text = {
                    val next = if (restricted) "Android blocks this for apps not from a store. In Xenon's App info, tap ⋮, then Allow restricted settings." else "On the next screen, turn on Xenon."
                    Text("Xenon taps, types and swipes on this phone when a device you control it from asks. It doesn't collect or share what's on your screen.\n\n$next")
                },
                confirmButton = {
                    TextButton(onClick = {
                        asking = false
                        if (restricted) {
                            restricted = false
                            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                        } else {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    }) { Text(if (restricted) "Open App info" else "Open settings") }
                },
                dismissButton = { TextButton(onClick = { asking = false }) { Text("Not now") } },
            )
        }
    }

    // Android 13 restricts Accessibility for apps installed from a file or a browser.
    private fun installedFromFile() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        packageManager.getInstallSourceInfo(packageName).packageSource in listOf(PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE, PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)

    companion object {
        /** resumed is this screen while it is in front, where Android can ask. */
        var resumed: MainActivity? = null
            private set
    }
}
