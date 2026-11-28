package dev.xenon.devices

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.xenon.design.Look.Space
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// AddDevice adds a device that has no browser, such as a watch, by the code it shows.
@Composable
fun AddDevice(add: suspend (code: String) -> Unit) {
    var asking by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.devices_add_title)) },
        leadingContent = {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.icon_add), contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            }
        },
        modifier = Modifier.clickable(role = Role.Button) { asking = true },
    )
    if (asking) CodeDialog(add) { asking = false }
}

@Composable
private fun CodeDialog(add: suspend (code: String) -> Unit, close: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    fun send() {
        adding = true
        refused = null
        scope.launch {
            try {
                add(code)
                close()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                refused = context.said(e.message.orEmpty())
            }
            adding = false
        }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.devices_add_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                Text(stringResource(R.string.devices_add_how))
                OutlinedTextField(
                    code,
                    { typed -> code = typed.filter { it in '0'..'9' }.take(CODE_LENGTH) },
                    label = { Text(stringResource(R.string.devices_add_code)) },
                    supportingText = refused?.let { { Text(it) } },
                    isError = refused != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = ::send, enabled = code.length == CODE_LENGTH && !adding) {
                Text(stringResource(if (adding) R.string.devices_adding else R.string.devices_add))
            }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.common_cancel)) } },
    )
}

private const val CODE_LENGTH = 6
