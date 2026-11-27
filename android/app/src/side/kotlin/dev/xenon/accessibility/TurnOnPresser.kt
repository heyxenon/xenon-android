package dev.xenon.accessibility

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.xenon.design.Look.Space
import dev.xenon.shared.R

/** TurnOnPresser asks to turn on Presser, saying first what it does, as Play asks of an accessibility service. */
@Composable
fun TurnOnPresser() {
    val context = LocalContext.current
    var asking by remember { mutableStateOf(false) }
    var restricted by remember { mutableStateOf(context.installedFromFile()) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.presser_turn_on_line)) },
        trailingContent = { TextButton(onClick = { asking = true }) { Text(stringResource(R.string.common_turn_on)) } },
    )
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.presser_turn_on_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                    Text(stringResource(R.string.presser_turn_on_text))
                    Text(stringResource(if (restricted) R.string.presser_restricted else R.string.presser_next))
                }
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
                }) { Text(stringResource(if (restricted) R.string.presser_open_app_info else R.string.common_open_settings)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.common_not_now)) } },
        )
    }
}

// Android 13 restricts Accessibility for apps installed from a file or a browser.
private fun Context.installedFromFile() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
    packageManager.getInstallSourceInfo(packageName).packageSource in listOf(PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE, PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
