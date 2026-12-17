package dev.xenon.chat

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import dev.xenon.shared.R

@Composable
fun ChatMenu(expanded: Boolean, onDismiss: () -> Unit, rename: () -> Unit, delete: () -> Unit) {
    DropdownMenu(expanded, onDismiss) {
        DropdownMenuItem(text = { Text(stringResource(R.string.chat_rename)) }, onClick = {
            onDismiss()
            rename()
        })
        DropdownMenuItem(text = { Text(stringResource(R.string.common_delete)) }, onClick = {
            onDismiss()
            delete()
        })
    }
}

// The current title starts selected, so typing replaces it.
@Composable
fun RenameDialog(title: String, onDismiss: () -> Unit, rename: (String) -> Unit) {
    var field by remember { mutableStateOf(TextFieldValue(title, TextRange(0, title.length))) }
    val box = remember { FocusRequester() }
    LaunchedEffect(Unit) { box.requestFocus() }
    val named = field.text.trim()
    val done = {
        onDismiss()
        rename(named)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_rename_ask)) },
        text = {
            OutlinedTextField(
                field,
                { field = it },
                Modifier.focusRequester(box),
                label = { Text(stringResource(R.string.chat_rename_field)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (named.isNotEmpty()) done() })
            )
        },
        confirmButton = {
            TextButton(onClick = done, enabled = named.isNotEmpty()) {
                Text(stringResource(R.string.chat_rename))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

// Cancel takes the focus, so a stray Enter doesn't delete the chat everywhere.
@Composable
fun DeleteDialog(onDismiss: () -> Unit, delete: () -> Unit) {
    val cancel = remember { FocusRequester() }
    LaunchedEffect(Unit) { cancel.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_delete_ask)) },
        text = { Text(stringResource(R.string.chat_delete_everywhere)) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                delete()
            }) {
                Text(
                    stringResource(R.string.common_delete),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, Modifier.focusRequester(cancel)) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
