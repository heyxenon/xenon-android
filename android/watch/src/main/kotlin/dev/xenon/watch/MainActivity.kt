package dev.xenon.watch

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.remote.interactions.RemoteActivityHelper
import dev.xenon.DeviceActivity
import dev.xenon.shared.R

class MainActivity : DeviceActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WatchApp
        setContent { MaterialTheme { AppScaffold { Screen(app) } } }
    }

    // The watch has no Continue button, so the gate is done once DeviceActivity
    // has asked the person.
    override fun onStart() {
        super.onStart()
        (application as WatchApp).gate.continued()
    }

    @Composable
    private fun Screen(app: WatchApp) {
        val (error, link, name, peers) = app.network
        val list = rememberTransformingLazyColumnState()
        ScreenScaffold(list) { padding ->
            TransformingLazyColumn(state = list, contentPadding = padding) {
                when {
                    error != null -> item { Text(stringResource(R.string.join_failed, error)) }
                    // A watch has no browser, so the link opens on the paired phone.
                    link != null -> item {
                        val browse = Intent(Intent.ACTION_VIEW, Uri.parse(link)).addCategory(Intent.CATEGORY_BROWSABLE)
                        Button(onClick = { RemoteActivityHelper(this@MainActivity).startRemoteActivity(browse) }) { Text(stringResource(R.string.join_sign_in_on_phone)) }
                    }
                    name == null -> item { Text(stringResource(R.string.join_joining)) }
                    else -> {
                        item { ListHeader { Text(name) } }
                        items(peers) { peer -> Text(stringResource(if (peer.online) R.string.devices_online else R.string.devices_offline, peer.name)) }
                    }
                }
            }
        }
    }
}
