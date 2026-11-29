package dev.xenon.watch

import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import androidx.wear.remote.interactions.RemoteActivityHelper
import dev.xenon.DeviceActivity

class MainActivity : DeviceActivity() {
    private val main = Handler(Looper.getMainLooper())

    // Set only after a few seconds without a network, so a brief drop doesn't flash the note.
    private var offline by mutableStateOf(false)
    private val goneOffline = Runnable { offline = true }
    private val connectivity = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            main.removeCallbacks(goneOffline)
            main.post { offline = false }
        }

        override fun onLost(network: Network) {
            main.postDelayed(goneOffline, OFFLINE_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WatchApp
        setContent {
            WatchTheme {
                AppScaffold {
                    val nav = rememberSwipeDismissableNavController()
                    SwipeDismissableNavHost(nav, startDestination = HOME) {
                        composable(HOME) { Home(app, offline, ::signIn, ::wifi) { nav.navigate(DEVICES) } }
                        composable(DEVICES) { Devices(app.network) }
                    }
                }
            }
        }
    }

    // The watch has no Continue button, so the gate is done once DeviceActivity
    // has asked the person.
    override fun onStart() {
        super.onStart()
        (application as WatchApp).gate.continued()
        // Offline until the network says otherwise, so a watch with none says so.
        main.postDelayed(goneOffline, OFFLINE_MS)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(connectivity)
    }

    override fun onStop() {
        main.removeCallbacks(goneOffline)
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(connectivity)
        super.onStop()
    }

    // A watch has no browser, so the page opens on the paired phone.
    private fun signIn(link: String) {
        val browse = Intent(Intent.ACTION_VIEW, Uri.parse(link)).addCategory(Intent.CATEGORY_BROWSABLE)
        RemoteActivityHelper(this).startRemoteActivity(browse)
    }

    private fun wifi() {
        startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
    }

    private companion object {
        const val HOME = "home"
        const val DEVICES = "devices"
        const val OFFLINE_MS = 5_000L
    }
}
