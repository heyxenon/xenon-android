package dev.xenon.firstrun

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.xenon.MainActivity
import dev.xenon.design.Busy
import dev.xenon.design.Look.Space
import dev.xenon.design.Mark
import dev.xenon.design.landsTheSplash
import dev.xenon.design.said
import dev.xenon.shared.R

// Signing in happens in a browser tab over xenon, which xenon closes once
// the phone has joined; meanwhile the screen says it waits for it.
@Composable
fun SignIn(link: String) {
    val context = LocalContext.current
    var opened by rememberSaveable { mutableStateOf(false) }
    Opening {
        Title(stringResource(R.string.join_sign_in_to_join))
        Button(
            onClick = {
                (context as? MainActivity)?.openSignIn(link)
                opened = true
            },
            Modifier.padding(top = Space.s)
        ) { Text(stringResource(R.string.join_sign_in)) }
        if (opened) Busy(stringResource(R.string.join_waiting))
    }
}

@Composable
fun Title(words: String) {
    Text(words, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
}

// Line says why something failed, under the screen's title.
@Composable
fun Line(words: String) {
    Text(words, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

@Composable
fun Joining() {
    Opening { Busy(stringResource(R.string.join_joining)) }
}

// A TV has no browser to sign in with, so it shows a code to enter on a device already on the network.
@Composable
fun JoinByCode(code: String) {
    // The TV's screensaver would hide the code before the person enters it.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    Opening {
        Title(stringResource(R.string.tv_add_title))
        Text(
            code.chunked(code.length / 2).joinToString(" "),
            // Read digit by digit, not as two numbers.
            Modifier.semantics { contentDescription = code.toList().joinToString(" ") },
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Line(stringResource(R.string.tv_code_how))
    }
}

@Composable
fun JoinFailed(error: String, tryAgain: () -> Unit) {
    Opening {
        Title(stringResource(R.string.join_couldnt))
        Line(said(error))
        Button(onClick = tryAgain, Modifier.padding(top = Space.s)) {
            Text(stringResource(R.string.common_try_again))
        }
    }
}

@Composable
fun Opening(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(
            Space.xl
        ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            Modifier.widthIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(Space.l),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Mark(72.dp, Modifier.padding(bottom = Space.s).landsTheSplash())
            content()
        }
    }
}
