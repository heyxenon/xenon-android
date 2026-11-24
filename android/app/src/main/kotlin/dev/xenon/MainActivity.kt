package dev.xenon

import android.content.Intent
import android.net.Uri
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.xenon.access.Asker
import dev.xenon.access.Gate

class MainActivity : ComponentActivity() {
    private val gate get() = (application as XenonApp).gate

    private val asker = Asker(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startForegroundService(Intent(this, Running::class.java))
        val app = application as XenonApp
        setContent { MaterialTheme { Screen(app) } }
        if (savedInstanceState == null && intent.action == Gate.ASK) asker.ask(gate.missing)
    }

    // onNewIntent takes a tapped notice while xenon is already open.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Gate.ASK) asker.ask(gate.missing)
    }

    override fun onStart() {
        super.onStart()
        gate.asker = asker
    }

    override fun onStop() {
        gate.asker = null
        super.onStop()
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
                        Text("$peer")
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
