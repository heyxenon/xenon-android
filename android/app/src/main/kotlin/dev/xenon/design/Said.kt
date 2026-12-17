package dev.xenon.design

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.xenon.XenonApp
import dev.xenon.design.Look.Space
import dev.xenon.said

@Composable
fun said(text: String) = LocalContext.current.said(text)

// Said shows why the last call to another device failed, in the person's language.
@Composable
fun Said(modifier: Modifier = Modifier) {
    val words = said(XenonApp.said ?: return)
    Text(
        words,
        modifier.padding(horizontal = Space.l, vertical = Space.s).semantics {
            liveRegion = LiveRegionMode.Polite
        },
        color = MaterialTheme.colorScheme.error
    )
}
