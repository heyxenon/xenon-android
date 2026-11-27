package dev.xenon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.xenon.design.Look.Space
import dev.xenon.design.Mark
import dev.xenon.design.landsTheSplash
import dev.xenon.design.said
import dev.xenon.shared.R

// Signing in happens in the browser, so once it opens the screen says it waits for it.
@Composable
fun SignIn(link: String) {
    val browser = LocalUriHandler.current
    var opened by rememberSaveable { mutableStateOf(false) }
    Opening {
        Text(stringResource(R.string.join_about_phone), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(stringResource(R.string.join_how), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Button(
            onClick = {
                browser.openUri(link)
                opened = true
            },
            Modifier.padding(top = Space.s),
        ) { Text(stringResource(R.string.join_sign_in)) }
        if (opened) Busy(stringResource(R.string.join_waiting))
    }
}

@Composable
fun Joining() {
    Opening { Busy(stringResource(R.string.join_joining)) }
}

@Composable
fun JoinFailed(error: String, tryAgain: () -> Unit) {
    Opening {
        Text(stringResource(R.string.join_couldnt), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(said(error), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Button(onClick = tryAgain, Modifier.padding(top = Space.s)) { Text(stringResource(R.string.common_try_again)) }
    }
}

@Composable
fun Opening(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Space.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(Space.l),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Mark(72.dp, Modifier.padding(bottom = Space.s).landsTheSplash())
            content()
        }
    }
}

@Composable
fun Busy(words: String) {
    Row(
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Text(words, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
