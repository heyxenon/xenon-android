package dev.xenon

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.app.PictureInPictureParams
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.lifecycle.Lifecycle
import dev.xenon.accessibility.Presser
import dev.xenon.accessibility.TurnOnPresser
import dev.xenon.control.Pairings
import dev.xenon.control.PeerRow
import dev.xenon.control.RemoteScreen
import dev.xenon.control.closeRemote
import dev.xenon.screen.ShareSwitch
import dev.xenon.screen.captureIntent
import kotlin.concurrent.thread
import org.json.JSONObject

class MainActivity : DeviceActivity() {
    // assisted is set when xenon opens as the phone's assistant, until the
    // message box has the focus and the keyboard is up.
    private var assisted by mutableStateOf(false)
    private var isAssistant by mutableStateOf(false)

    private val allowing = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    // Whatever the person answers Android goes to Go, so a device waiting to watch hears no as well.
    private val capturing = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val app = application as XenonApp
        if (result.resultCode == Activity.RESULT_OK) app.share(result.data!!) else app.refuse()
        if (XenonApp.broughtUp) { // only to answer the ask: back to what was on screen, which is what is watched
            XenonApp.broughtUp = false
            moveTaskToBack(true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as XenonApp
        // Android 13 shows that xenon is on only once notifications are allowed.
        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()
        // Android 17 lets an app reach devices on its own Wi-Fi only once this is
        // allowed; until then every screen and press goes through the server.
        val network = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) listOf(Manifest.permission.ACCESS_LOCAL_NETWORK) else emptyList()
        val asks = (notifications + network).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (asks.isNotEmpty()) allowing.launch(asks.toTypedArray())
        // A saved state means the screen was only rebuilt, not opened again.
        if (savedInstanceState == null) openedBy(intent)
        setContent { MaterialTheme { Screen(app) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openedBy(intent)
    }

    // The person may have just chosen xenon as the assistant in Settings. And
    // Android shows its capture question only over an app in front, so an ask
    // that came while this one was away waits for it here.
    override fun onResume() {
        super.onResume()
        isAssistant = isPhonesAssistant()
        resumed = this
        if (XenonApp.askedBy != null) capture()
    }

    override fun onPause() {
        resumed = null
        super.onPause()
    }

    // Before Android 12 a watched picture goes to the corner when the person leaves.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && XenonApp.watching != null) enterPictureInPictureMode(PictureInPictureParams.Builder().build())
    }

    // Closing the small picture ends the watch; opening it to full size keeps it.
    override fun onPictureInPictureModeChanged(corner: Boolean, config: Configuration) {
        super.onPictureInPictureModeChanged(corner, config)
        inCorner = corner
        if (corner) actionBar?.hide() else actionBar?.show()
        val remote = XenonApp.controlling ?: XenonApp.watching
        if (!corner && remote != null && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) closeRemote(remote, ::call)
    }

    /** capture asks the person whether Android may let this phone's screen be watched. */
    fun capture() {
        val asked = XenonApp.askedBy != null
        XenonApp.askedBy = null
        getSystemService(NotificationManager::class.java).cancel(Notices.ASKED)
        capturing.launch(captureIntent())
        if (asked) Presser.current?.share()
    }

    private fun openedBy(intent: Intent) {
        if (intent.action == Intent.ACTION_ASSIST) assisted = true
    }

    // Android only says which app is the assistant from Android 10.
    private fun isPhonesAssistant(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT)
    }

    // Android lets no app ask to be the assistant, so this opens the default
    // apps settings, where the person picks it.
    private fun chooseAssistant() {
        startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
    }

    private fun call(name: String, args: JSONObject, done: () -> Unit) {
        if (name == "pair" && !bluetoothAllowed()) {
            allowing.launch(bluetoothPermissions)
            return
        }
        val app = application as XenonApp
        XenonApp.said = null
        thread {
            try {
                app.call(name, args.toString())
                runOnUiThread(done)
            } catch (e: Exception) {
                runOnUiThread { XenonApp.said = e.message; done() } // a failed forget still forgets
            }
        }
    }

    @Composable
    private fun Screen(app: XenonApp) {
        val (error, link, name) = app.network
        val remote = XenonApp.controlling ?: XenonApp.watching
        var choosing by remember { mutableStateOf(!app.hasModel) }
        Column(if (inCorner) Modifier else Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    for (peer in XenonApp.peers) key(peer.name) { PeerRow(peer, ::call) }
                    Pairings(::call)
                    if (Presser.current == null) TurnOnPresser()
                }
            }
            if (!inCorner) XenonApp.said?.let { Text(it) }
            if (remote == null) {
                if (!isAssistant) {
                    TextButton(onClick = ::chooseAssistant) { Text("Choose xenon as your digital assistant app") }
                }
                if (choosing) {
                    ModelPicker(app::call) { provider, model, key ->
                        app.useModel(Model(provider, model, key))
                        choosing = false
                    }
                } else {
                    ChatScreen(app.chat, app.gate, focusInput = assisted, onFocused = { assisted = false }, modifier = Modifier.weight(1f)) { choosing = true }
                }
            }
        }
    }

    companion object {
        /** resumed is this screen while it is in front, where Android can ask. */
        var resumed: MainActivity? = null
            private set

        /** inCorner is true while a watched picture plays small over other apps. */
        var inCorner by mutableStateOf(false)
            private set
    }
}
