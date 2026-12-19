package dev.xenon.firstrun

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.xenon.XenonApp
import dev.xenon.design.Look.Space
import dev.xenon.shared.R

// Before the first chat: who answers, what goes to them, and that AI can be wrong. Agree keeps it from showing again.
@Composable
fun AiNotice(app: XenonApp) {
    LaunchedEffect(Unit) { runCatching { app.sources.load() } }
    val thinkOn = app.thinkingOn?.let(app.network::labelOf)
    val provider = app.sources.list.find { it.inUse }
    val answersHere = thinkOn == null && provider?.kind == "local"
    Opening {
        Title(stringResource(R.string.start_ai_title))
        Text(
            when {
                thinkOn != null -> stringResource(R.string.start_ai_device, thinkOn)
                answersHere -> stringResource(R.string.start_ai_local)
                provider != null -> stringResource(R.string.start_ai_provider, provider.name)
                else -> stringResource(R.string.start_ai_later)
            },
            textAlign = TextAlign.Center
        )
        if (!answersHere) Line(stringResource(R.string.start_ai_data))
        Line(stringResource(R.string.start_ai_wrong))
        Button(onClick = app::agreeToAi, Modifier.padding(top = Space.s)) {
            Text(stringResource(R.string.start_ai_agree))
        }
    }
}
