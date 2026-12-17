package dev.xenon.design

import android.content.Context
import dev.xenon.said
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// tryTo runs action, telling failed why it threw in the person's words; being cancelled is no failure.
fun CoroutineScope.tryTo(
    context: Context,
    failed: suspend (why: String) -> Unit,
    action: suspend () -> Unit
) = launch {
    try {
        action()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        failed(context.said(e.message.orEmpty()))
    }
}
