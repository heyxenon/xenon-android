package dev.xenon.devices

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import dev.xenon.XenonApp
import dev.xenon.shared.R

// Asks are the questions other devices and the model wait on.
@Composable
fun Asks(app: XenonApp, answered: () -> Unit) {
    val device = XenonApp.controlAsked
    if (device != null) {
        val answer = { allow: Boolean ->
            app.answerControl(allow)
            answered()
        }
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.control_asked_phone, device)) },
            text = { Text(stringResource(R.string.control_asked_about)) },
            confirmButton = { TextButton({ answer(true) }) { Text(stringResource(R.string.common_allow)) } },
            dismissButton = { TextButton({ answer(false) }) { Text(stringResource(R.string.common_dont_allow)) } },
        )
    }
    if (XenonApp.screenAsked) {
        val answer = { allow: Boolean ->
            XenonApp.screenAsked = false
            if (allow) app.allowScreen()
        }
        AlertDialog(
            onDismissRequest = { answer(false) },
            title = { Text(stringResource(R.string.share_allow_phone)) },
            confirmButton = { TextButton({ answer(true) }) { Text(stringResource(R.string.common_allow)) } },
            dismissButton = { TextButton({ answer(false) }) { Text(stringResource(R.string.common_dont_allow)) } },
        )
    }
}
