package dev.xenon

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import dev.xenon.access.Asker

// DeviceActivity is an app's own screen. It keeps Running going, and while
// it's in front the gate asks the person through it.
abstract class DeviceActivity : ComponentActivity() {
    private val gate get() = (application as DeviceApp).gate
    private val asker = Asker(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startForegroundService(Intent(this, Running::class.java))
    }

    override fun onStart() {
        super.onStart()
        gate.asker = asker
        // The gate's notice only leads the person back here.
        gate.clearNotice()
        // Ask for what a tool lacked while xenon was in the background, such as
        // after the person taps the gate's notice, once. Asking at every start
        // would reopen App info or a setting each time the person backs out of
        // it; after this, Continue runs the tool again, which asks again.
        if (gate.waitingToAsk) {
            gate.waitingToAsk = false
            asker.ask(gate.missing)
        }
    }

    override fun onStop() {
        gate.asker = null
        super.onStop()
    }
}
