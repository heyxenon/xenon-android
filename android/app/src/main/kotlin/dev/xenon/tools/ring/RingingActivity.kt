package dev.xenon.tools.ring

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.xenon.design.Look.Space
import dev.xenon.design.Mark
import dev.xenon.design.XenonTheme
import dev.xenon.shared.R

class RingingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val title by Ringer.title.collectAsState()
            LaunchedEffect(title) { if (title == null) finish() }
            XenonTheme {
                Surface(Modifier.fillMaxSize()) {
                    Ringing(title.orEmpty()) { Ringer.stop(this@RingingActivity) }
                }
            }
        }
    }
}

// The Stop button is big enough to hit while half awake.
@Composable
private fun Ringing(title: String, stop: () -> Unit) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(PULSE_MS), RepeatMode.Reverse),
        label = "pulse"
    )
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))
        // Read while drawing, so the pulse redraws the mark without recomposing the screen.
        Mark(96.dp, Modifier.graphicsLayer { alpha = pulse })
        Text(
            title,
            Modifier.padding(top = Space.xl),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.weight(1f))
        Button(onClick = stop, Modifier.fillMaxWidth().height(64.dp)) {
            Text(stringResource(R.string.common_stop), style = MaterialTheme.typography.titleMedium)
        }
    }
}

private const val PULSE_MS = 700
