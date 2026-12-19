package dev.xenon.watch

import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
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
                        composable(HOME) {
                            Home(
                                app,
                                offline,
                                ::wifi,
                                devices = { nav.navigate(DEVICES) },
                                licences = { nav.navigate(LICENCES) }
                            )
                        }
                        composable(DEVICES) { Devices(app) }
                        composable(LICENCES) { LicencesAndSource() }
                    }
                }
            }
        }
    }

    // A card that came while the watch was in the background asks once it's back.
    override fun onStart() {
        super.onStart()
        (application as WatchApp).allowWhileInFront()
        // Offline until the network says otherwise, so a watch with none says so.
        main.postDelayed(goneOffline, OFFLINE_MS)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
            connectivity
        )
    }

    override fun onStop() {
        main.removeCallbacks(goneOffline)
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(connectivity)
        super.onStop()
    }

    private fun wifi() {
        startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
    }

    private companion object {
        const val HOME = "home"
        const val DEVICES = "devices"
        const val LICENCES = "licences"
        const val OFFLINE_MS = 5_000L
    }
}
