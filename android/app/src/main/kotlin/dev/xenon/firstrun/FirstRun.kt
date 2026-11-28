package dev.xenon.firstrun

import androidx.compose.runtime.Composable
import dev.xenon.XenonApp
import dev.xenon.model.ModelPage

// The first run is two screens: join the network, then who answers on the
// Model page, which leads on to the permissions.
@Composable
fun FirstRun(app: XenonApp) {
    val (error, link, name) = app.network
    when {
        error != null -> JoinFailed(error, app::rejoin)
        link != null && name == null -> SignIn(link)
        name == null -> Joining()
        else -> ModelPage(app, back = null, onboarding = app::welcome)
    }
}
