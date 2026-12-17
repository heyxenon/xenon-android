package dev.xenon.design

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.xenon.design.Look.Space

@Composable
fun Heading(words: String) {
    Text(
        words,
        Modifier.padding(start = Space.l, end = Space.l, top = Space.xl, bottom = Space.xs).semantics {
            heading()
        },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
