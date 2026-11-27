package dev.xenon.accessibility

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

/** TurnOnPresser asks to turn on Presser, saying first what it does, as Play asks of an accessibility service. */
@Composable
fun TurnOnPresser() {
    val context = LocalContext.current
    var asking by remember { mutableStateOf(false) }
    var restricted by remember { mutableStateOf(context.installedFromFile()) }
    Row {
        Text("Let your other devices press on this phone", Modifier.weight(1f))
        Button(onClick = { asking = true }) { Text("Turn on") }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Let your other devices press on this phone?") },
            text = {
                val next = if (restricted) "Android blocks this for apps not from a store. In xenon's App info, tap ⋮, then Allow restricted settings." else "On the next screen, turn on xenon remote control."
                Text("xenon taps, types and swipes on this phone when one of your other devices asks, and shows that device this screen when it watches.\n\n$next")
            },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    if (restricted) {
                        restricted = false
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    } else {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                }) { Text(if (restricted) "Open App info" else "Open settings") }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Not now") } },
        )
    }
}

// Android 13 restricts Accessibility for apps installed from a file or a browser.
private fun Context.installedFromFile() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
    packageManager.getInstallSourceInfo(packageName).packageSource in listOf(PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE, PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
