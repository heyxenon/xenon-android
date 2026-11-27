package dev.xenon.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import dev.xenon.said

@Composable
fun said(text: String) = LocalContext.current.said(text)
