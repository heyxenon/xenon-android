package dev.xenon

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import dev.xenon.shared.R
import java.util.concurrent.CompletableFuture

// Question is a yes or no question Go waits on, in the person's words; answer
// completes with the person's choice.
class Question(val text: String, val yes: String) {
    val answer = CompletableFuture<Boolean>()
}

// Cancel takes the focus, and dismissing answers no, as yes can't be undone.
@Composable
fun QuestionDialog(question: Question) {
    val cancel = remember { FocusRequester() }
    LaunchedEffect(question) { cancel.requestFocus() }
    AlertDialog(
        onDismissRequest = { question.answer.complete(false) },
        title = { Text(question.text) },
        confirmButton = {
            TextButton(onClick = {
                question.answer.complete(true)
            }) { Text(question.yes, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            TextButton(
                onClick = { question.answer.complete(false) },
                Modifier.focusRequester(cancel)
            ) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}
