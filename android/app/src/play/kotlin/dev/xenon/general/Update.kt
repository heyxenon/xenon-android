package dev.xenon.general

import android.content.Context
import androidx.compose.runtime.Composable

// Google Play updates this build, so it has nothing to check or install.
object Update {
    fun keepUpdated(context: Context) = Unit

    @Composable
    fun Rows() = Unit
}
