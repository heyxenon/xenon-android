package dev.xenon

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

// callAsync runs blocking work, such as a call into Go, off the main thread.
fun callAsync(block: () -> Unit): Job = background.launch { block() }
