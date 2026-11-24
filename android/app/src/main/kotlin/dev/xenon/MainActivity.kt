package dev.xenon

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.xenon.access.Access
import dev.xenon.access.Gate
import dev.xenon.access.Permission
import dev.xenon.access.Setting

class MainActivity : ComponentActivity() {
    private val gate get() = (application as XenonApp).gate

    // A permission still denied that Android won't ask for again can only be
    // allowed in App info.
    private val request = registerForActivityResult(RequestMultiplePermissions()) { answers ->
        if (answers.any { (name, allowed) -> !allowed && !shouldShowRequestPermissionRationale(name) }) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startForegroundService(Intent(this, Running::class.java))
        val app = application as XenonApp
        setContent { MaterialTheme { Screen(app) } }
        if (savedInstanceState == null && intent.action == Gate.ASK) ask(gate.missing)
    }

    // onNewIntent takes a tapped notice while xenon is already open.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Gate.ASK) ask(gate.missing)
    }

    override fun onStart() {
        super.onStart()
        gate.screen = this
    }

    override fun onStop() {
        gate.screen = null
        super.onStop()
    }

    // ask shows the permission dialog, or else opens the first setting's screen.
    fun ask(missing: List<Access>) {
        val permissions = missing.filterIsInstance<Permission>().map { it.name }
        if (permissions.isNotEmpty()) {
            request.launch(permissions.toTypedArray())
        } else {
            missing.filterIsInstance<Setting>().firstOrNull()?.let { startActivity(it.screen) }
        }
    }

    @Composable
    private fun Screen(app: XenonApp) {
        val (error, link, name, peers) = app.network
        var choosing by remember { mutableStateOf(!app.hasModel) }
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
                ModelPicker(app::call) { provider, model, key ->
                    app.useModel(Model(provider, model, key))
                    choosing = false
                }
            } else {
                ChatScreen(app.chat, app.gate, Modifier.weight(1f)) { choosing = true }
            }
        }
    }
}
