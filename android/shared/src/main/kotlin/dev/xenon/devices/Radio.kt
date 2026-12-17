package dev.xenon.devices

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import dev.xenon.DeviceActivity
import dev.xenon.Keys
import dev.xenon.callAsync
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

// Radio makes this device another device's Bluetooth keyboard, with a doorbell beside it for an iPhone's xenon.
@SuppressLint("MissingPermission", "NewApi")
class Radio(
    private val context: Context,
    private val screen: Class<out Activity>,
    keys: Keys,
    private val found: () -> Unit = {}
) {
    private val adapter = context.getSystemService(BluetoothManager::class.java).adapter
    private val callbacks = Executors.newSingleThreadExecutor()

    // bonded devices' addresses, by their network name
    private val names = context.getSharedPreferences("bluetooth-names", Context.MODE_PRIVATE)
    private val remembered = context.getSharedPreferences("bluetooth", Context.MODE_PRIVATE)
    private val sent = ConcurrentHashMap<Int, ByteArray>()
    private val doorbell = Doorbell(context) { host }
    private val bells = Bells(context, keys)

    @Volatile private var hid: BluetoothHidDevice? = null

    @Volatile private var descriptor: ByteArray? = null

    @Volatile private var registered = false

    // up waits on it for Android's answer
    @Volatile private var starting: CompletableDeferred<Boolean>? = null

    // linked waits on it for the host to connect
    @Volatile private var linking: CompletableDeferred<Unit>? = null

    @Volatile private var host: BluetoothDevice? = null

    /** keyboard is true once this device's Bluetooth has offered the HID device profile, which Android tells only when asked. */
    val keyboard get() = remembered.getBoolean(KEYBOARD, false)

    /** listens is true when this device can listen to the doorbells nearby, so a keyboard learns which bond is it: from Android 12, whose Nearby devices covers scanning. */
    val listens get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && rings

    /** rings is true when this device can show the doorbell nearby, which needs Bluetooth LE. */
    val rings get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)

    private val heard = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0)) {
                BluetoothAdapter.STATE_ON -> runCatching { serveDoorbell() }

                BluetoothAdapter.STATE_TURNING_OFF -> { // its service and links end with Bluetooth
                    doorbell.close()
                    bells.close()
                }
            }
        }
    }

    // Made when the proxy connects: Android 8 has no BluetoothHidDevice.Callback.
    private val callback by lazy {
        object : BluetoothHidDevice.Callback() {
            override fun onAppStatusChanged(plugged: BluetoothDevice?, registered: Boolean) {
                this@Radio.registered = registered
                if (registered) starting?.complete(true)
            }

            override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                when (state) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        host = device
                        linking?.complete(Unit)
                    }

                    BluetoothProfile.STATE_DISCONNECTED -> if (host == device) host = null
                }
            }

            override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, size: Int) {
                hid?.replyReport(device, type, id, sent[id.toInt()] ?: ByteArray(size))
            }

            override fun onSetReport(
                device: BluetoothDevice,
                type: Byte,
                id: Byte,
                data: ByteArray
            ) {
                hid?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
            }
        }
    }

    // Kept open for the app's life: Android connects it only where Bluetooth
    // serves the HID device, and again each time Bluetooth turns on.
    private val profile = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            val connected = proxy as BluetoothHidDevice
            hid = connected
            if (!keyboard) {
                remembered.edit().putBoolean(KEYBOARD, true).apply()
                found()
            }
            descriptor?.let {
                runCatching { register(connected, it) }
            } // Bluetooth turning off dropped the keyboard
        }

        override fun onServiceDisconnected(profile: Int) {
            hid = null
            host = null
            registered = false
        }
    }

    init {
        ContextCompat.registerReceiver(
            context,
            heard,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        callAsync {
            if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.P
            ) {
                runCatching {
                    adapter.getProfileProxy(context, profile, BluetoothProfile.HID_DEVICE)
                }
            }
            // a doorbell that can't open now opens once Bluetooth turns on
            runCatching { serveDoorbell() }
        }
    }

    fun close() = context.unregisterReceiver(heard)

    /** run does one of Go's radio ops and returns once it is done. */
    fun run(op: String) {
        val o = JSONObject(op)
        val device = o.optString("device")
        when (o.getString("do")) {
            "show" -> show(o.getString("descriptor"))

            "link" -> {
                typing()
                up(o.getString("descriptor"))
                linked(device)
            }

            "send" -> {
                typing()
                send(device, o.getJSONArray("reports"))
            }

            "unlink" -> {
                typing()
                unlink(device)
            }

            "ring" -> ring(o, device)

            "know" -> know(device, ring(o, device))

            else -> throw failure("bluetooth.cant_be_keyboard")
        }
    }

    // show keeps this device ready for a pairing from another device's
    // Bluetooth settings, with its doorbell open. It runs unseen, so it fails
    // rather than ask the person anything.
    private fun show(descriptor: String) {
        val served = runCatching {
            serveDoorbell()
        } // the keyboard is shown even when the doorbell can't open
        if (keyboard) up(descriptor)
        served.getOrThrow()
    }

    // serveDoorbell opens the doorbell, and listens to the others', while
    // Bluetooth is on and Nearby devices is allowed; it never asks for that itself.
    private fun serveDoorbell() {
        if (!adapter.isEnabled) throw failure("bluetooth.off")
        if (!context.bluetoothAllowed()) throw failure("bluetooth.allow_nearby")
        doorbell.serve()
        if (listens) bells.listen()
    }

    private fun typing() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
            !keyboard
        ) {
            throw failure("bluetooth.cant_be_keyboard")
        }
        ready()
    }

    private fun ready() {
        if (!adapter.isEnabled) throw failure("bluetooth.off")
        allowed()
    }

    // allowed has xenon ask for Nearby devices, as Go may need Bluetooth before
    // the person opened xenon here, and waits up to 2 minutes for a yes.
    private fun allowed() {
        if (context.bluetoothAllowed()) return
        context.startActivity(
            Intent(context, screen).setAction(DeviceActivity.ALLOW_BLUETOOTH)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        val end = SystemClock.elapsedRealtime() + ASK_MS
        while (!context.bluetoothAllowed()) {
            if (SystemClock.elapsedRealtime() >= end) throw failure("bluetooth.allow_nearby")
            Thread.sleep(POLL_MS)
        }
    }

    // ring rings iphone through the doorbell and returns the device that answered.
    private fun ring(o: JSONObject, iphone: String): BluetoothDevice {
        ready()
        serveDoorbell()
        return doorbell.ring(o.getString("bell"), o.getString("answer"), iphone)
    }

    // know takes the device that answered iphone's ring as iphone, which it
    // can be only once paired with this one.
    private fun know(iphone: String, answered: BluetoothDevice) {
        if (answered.bondState !=
            BluetoothDevice.BOND_BONDED
        ) {
            throw failure("bluetooth.not_paired", "device" to iphone)
        }
        names.edit().putString(iphone, answered.address).apply()
    }

    // up keeps this device a Bluetooth keyboard with Go's descriptor, waiting up to 10 s for Android.
    private fun up(base64: String) {
        val decoded = Base64.getDecoder().decode(base64)
        if (decoded.isEmpty()) throw failure("bluetooth.cant_be_keyboard")
        descriptor = decoded
        if (registered) return
        val started = CompletableDeferred<Boolean>().also { starting = it }
        hid?.let { register(it, decoded) }
        if (runBlocking { withTimeoutOrNull(STARTING_MS) { started.await() } } !=
            true
        ) {
            throw failure("bluetooth.cant_be_keyboard")
        }
    }

    private fun register(hid: BluetoothHidDevice, descriptor: ByteArray) {
        val sdp =
            BluetoothHidDeviceAppSdpSettings(
                "xenon hands",
                "Keyboard, mouse and touchscreen",
                context.applicationInfo.loadLabel(context.packageManager).toString(),
                BluetoothHidDevice.SUBCLASS1_COMBO,
                descriptor
            )
        if (!hid.registerApp(sdp, null, null, callbacks, callback)) starting?.complete(false)
    }

    private fun linked(name: String): BluetoothDevice {
        val device = paired(name) ?: throw failure("bluetooth.forgotten", "device" to name)
        if (host == device) return device
        host?.let { hid?.disconnect(it) }
        val end = SystemClock.elapsedRealtime() + LINK_MS
        while (host != device && SystemClock.elapsedRealtime() < end) {
            if (hid?.getConnectionState(device) ==
                BluetoothProfile.STATE_DISCONNECTED
            ) {
                hid?.connect(device)
            }
            val connected = CompletableDeferred<Unit>().also { linking = it }
            runBlocking { withTimeoutOrNull(POLL_MS) { connected.await() } }
        }
        if (host == device) return device
        hid?.disconnect(device)
        throw failure(
            if (device.bondState ==
                BluetoothDevice.BOND_BONDED
            ) {
                "bluetooth.out_of_reach"
            } else {
                "bluetooth.forgotten"
            },
            "device" to name
        )
    }

    private fun send(name: String, reports: JSONArray) {
        val to = linked(name)
        for (at in 0 until reports.length()) {
            val report = reports.getJSONObject(at)
            val id = report.getInt("id")
            val data = Base64.getDecoder().decode(report.getString("data"))
            if (hid?.sendReport(to, id, data) !=
                true
            ) {
                throw failure("bluetooth.out_of_reach", "device" to name)
            }
            sent[id] = data
        }
    }

    // unlink lets go of name's link; the keyboard stays, so name can link again.
    private fun unlink(name: String) {
        val linked = host ?: return
        if (linked == paired(name)) hid?.disconnect(linked)
    }

    // paired is the bonded device know took under name: going by its Bluetooth
    // name would take another phone of the same name.
    private fun paired(name: String): BluetoothDevice? {
        val address = names.getString(name, null) ?: return null
        return adapter.bondedDevices.firstOrNull { it.address == address }
    }

    private companion object {
        const val KEYBOARD = "keyboard"
        const val ASK_MS = 120_000L
        const val STARTING_MS = 10_000L
        const val LINK_MS = 10_000L
        const val POLL_MS = 500L
    }
}

/** failure is an error Go hands the app as a word, e.g. {"word":"bluetooth.off"}, so it shows in the person's language. */
fun failure(word: String, vararg args: Pair<String, String>) =
    Exception(JSONObject().put("word", word).put("args", JSONObject(args.toMap())).toString())

/** bluetoothPermissions are what Android asks the person before this device uses Bluetooth for xenon: Nearby devices, from Android 12. */
val bluetoothPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    arrayOf(
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_ADVERTISE,
        Manifest.permission.BLUETOOTH_SCAN
    )
} else {
    emptyArray()
}

/** bluetoothAllowed is true once the person allows bluetoothPermissions. */
fun Context.bluetoothAllowed() =
    bluetoothPermissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
