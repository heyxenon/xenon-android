package dev.xenon

import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : DeviceActivity() {
    // assisted is set when xenon opens as the phone's assistant, until the
    // message box has the focus and the keyboard is up.
    private var assisted by mutableStateOf(false)
    private var isAssistant by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as XenonApp
        // A saved state means the screen was only rebuilt, as on rotation, not opened again.
        if (savedInstanceState == null) openedBy(intent)
        setContent { MaterialTheme { Screen(app) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openedBy(intent)
    }

    // The person may have just chosen xenon as the assistant in Settings.
    override fun onResume() {
        super.onResume()
        isAssistant = isPhonesAssistant()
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
