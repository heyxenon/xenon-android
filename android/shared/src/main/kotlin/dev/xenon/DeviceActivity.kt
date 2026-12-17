package dev.xenon

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import dev.xenon.access.Asker
import dev.xenon.devices.bluetoothPermissions

// DeviceActivity is an app's own screen. It keeps Running going, and while
// it's in front the gate asks the person through it.
abstract class DeviceActivity : ComponentActivity() {
    private val gate get() = (application as DeviceApp).gate
    private val asker = Asker(this)
    private val allowing =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextCompat.startForegroundService(this, Intent(this, Running::class.java))
        allowBluetooth(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        allowBluetooth(intent)
    }

    // allowBluetooth asks for Nearby devices when Radio opened xenon for it,
    // as Android asks only over a screen of the app.
    private fun allowBluetooth(intent: Intent) {
        if (intent.action == ALLOW_BLUETOOTH) allowing.launch(bluetoothPermissions)
    }

    override fun onStart() {
        super.onStart()
        gate.asker = asker
        // The gate's notice only leads the person back here, to the card.
        gate.clearNotice()
    }

    override fun onStop() {
        gate.asker = null
        super.onStop()
    }

    companion object {
        /** ALLOW_BLUETOOTH opens the screen to ask for Nearby devices. */
        const val ALLOW_BLUETOOTH = "dev.xenon.ALLOW_BLUETOOTH"
    }
}
