package dev.xenon.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.xenon.design.Look.Space
import dev.xenon.shared.R

@Composable
fun Composer(
    text: String,
    onText: (String) -> Unit,
    running: Boolean,
    sending: Boolean,
    send: () -> Unit,
    stop: () -> Unit,
    focusInput: Boolean,
    onFocused: () -> Unit,
    answers: Boolean,
) {
    val sendable = text.isNotBlank() && !sending && answers
    val box = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(focusInput) {
        if (focusInput) {
            box.requestFocus()
            // The box may have the focus already, with the keyboard put away.
            keyboard?.show()
            onFocused()
        }
    }
    TextField(
        text,
        onText,
        Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s).focusRequester(box),
        placeholder = { Text(stringResource(if (answers) R.string.chat_ask else R.string.model_choose_who)) },
        trailingIcon = {
            Row {
                if (running) StopButton(stop)
                if (sending) Sending() else SendButton(send, sendable)
            }
        },
        maxLines = 5,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { if (sendable) send() }),
        shape = MaterialTheme.shapes.extraLarge,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun Sending() {
    val label = stringResource(R.string.chat_sending)
    CircularProgressIndicator(Modifier.size(24.dp).semantics { contentDescription = label }, strokeWidth = 2.dp)
}

@Composable
private fun SendButton(send: () -> Unit, enabled: Boolean) {
    FilledIconButton(onClick = send, enabled = enabled) {
        Icon(painterResource(R.drawable.icon_send), stringResource(R.string.chat_send), Modifier.size(20.dp))
    }
}

// Material's core icons have no stop square.
@Composable
private fun StopButton(stop: () -> Unit) {
    val label = stringResource(R.string.common_stop)
    FilledIconButton(onClick = stop, Modifier.semantics { contentDescription = label }) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(2.dp)).background(LocalContentColor.current))
    }
}
