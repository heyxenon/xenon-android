package dev.xenon.devices

import android.annotation.SuppressLint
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
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import dev.xenon.MainActivity
import dev.xenon.bluetoothAllowed
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

// Radio makes this phone another device's Bluetooth keyboard and mouse, with
// a doorbell beside it for an iPhone's xenon. The Bluetooth HID device came in
// Android 9, so run refuses before it.
@SuppressLint("MissingPermission", "NewApi")
class Radio(private val context: Context) {
    private val adapter = context.getSystemService(BluetoothManager::class.java).adapter
    private val callbacks = Executors.newSingleThreadExecutor()
    private val names = context.getSharedPreferences("bluetooth-names", Context.MODE_PRIVATE) // pair's devices, by Go's name
    private val network = context.getSharedPreferences("bluetooth-network", Context.MODE_PRIVATE) // this phone's address on the network, for the doorbell
    private val sent = ConcurrentHashMap<Int, ByteArray>()
    private val doorbell = Doorbell(context)
    @Volatile private var hid: BluetoothHidDevice? = null
    @Volatile private var registered = false
    @Volatile private var refused = false
    @Volatile private var host: BluetoothDevice? = null
    @Volatile private var answered: BluetoothDevice? = null
    @Volatile private var bonded: BluetoothDevice? = null

    private val heard = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0)) {
                    BluetoothAdapter.STATE_ON -> runCatching { serveDoorbell() }
                    BluetoothAdapter.STATE_TURNING_OFF -> doorbell.close() // its service ends with Bluetooth
                }
                return
            }
            val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
            when (intent.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> answered = device
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> if (device.bondState == BluetoothDevice.BOND_BONDED) bonded = device
            }
        }
    }

    // Made when the proxy connects: Android 8 has no BluetoothHidDevice.Callback.
    private val callback by lazy {
        object : BluetoothHidDevice.Callback() {
            override fun onAppStatusChanged(plugged: BluetoothDevice?, registered: Boolean) {
                if (registered) this@Radio.registered = true
            }

            override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                when (state) {
                    BluetoothProfile.STATE_CONNECTED -> host = device
                    BluetoothProfile.STATE_DISCONNECTED -> if (host == device) host = null
                }
            }

            override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, size: Int) {
                hid?.replyReport(device, type, id, sent[id.toInt()] ?: ByteArray(size))
            }

            override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) {
                hid?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
            }
        }
    }

    init {
        val events = IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED).apply {
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(context, heard, events, ContextCompat.RECEIVER_EXPORTED)
        runCatching { serveDoorbell() } // a doorbell that can't open now opens once Bluetooth turns on
    }

    /** serve keeps this phone's address on the network, which the doorbell shows, and opens the doorbell if it can now. */
    fun serve(address: String) {
        network.edit().putString("address", address).apply()
        runCatching { serveDoorbell() }
    }

    // serveDoorbell opens the doorbell when this phone is someone's keyboard
    // and Nearby devices is allowed; it never asks for that itself.
    private fun serveDoorbell() {
        val address = network.getString("address", null) ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !adapter.isEnabled || !context.bluetoothAllowed() || names.all.isEmpty()) return
        doorbell.serve(address)
    }

    /** run does one of Go's radio ops and returns once it is done. */
    fun run(op: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) throw failure("bluetooth.cant_be_keyboard")
        if (!adapter.isEnabled) throw failure("bluetooth.off")
        allowed()
        val o = JSONObject(op)
        val name = o.optString("name")
        when (o.getString("do")) {
            "pair" -> {
                up(o.getString("descriptor"))
                pair(name)
                serveDoorbell()
            }
            "link" -> {
                up(o.getString("descriptor"))
                linked(name)
            }
            "send" -> send(name, o.getJSONArray("reports"))
            "unlink" -> unlink(name)
            "forget" -> forget(name)
            "ring" -> {
                serveDoorbell()
                doorbell.ring(o.getString("bell"))
            }
        }
    }

    // allowed has xenon ask for Nearby devices, as Go may need Bluetooth before
    // the person opened xenon here, and waits up to 2 minutes for a yes.
    private fun allowed() {
        if (context.bluetoothAllowed()) return
        context.startActivity(Intent(context, MainActivity::class.java).setAction(MainActivity.ALLOW_BLUETOOTH)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        val end = SystemClock.elapsedRealtime() + PAIR_MS
        while (!context.bluetoothAllowed()) {
            if (SystemClock.elapsedRealtime() >= end) throw failure("bluetooth.allow_nearby")
            Thread.sleep(POLL_MS)
        }
    }

    /** close lets go of Bluetooth when the app goes. */
    fun close() {
        context.unregisterReceiver(heard)
        doorbell.close()
        down()
    }

    // up makes this phone a Bluetooth keyboard with Go's descriptor, within 10 s.
    private fun up(base64: String) {
        if (registered) return
        val descriptor = Base64.getDecoder().decode(base64)
        if (descriptor.isEmpty()) throw failure("bluetooth.cant_be_keyboard")
        val proxy = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                hid = proxy as BluetoothHidDevice
                val sdp = BluetoothHidDeviceAppSdpSettings("xenon hands", "Keyboard, mouse and touchscreen", context.applicationInfo.loadLabel(context.packageManager).toString(), BluetoothHidDevice.SUBCLASS1_COMBO, descriptor)
                refused = !proxy.registerApp(sdp, null, null, callbacks, callback)
            }

            override fun onServiceDisconnected(profile: Int) {
                hid = null
                host = null
            }
        }
        adapter.getProfileProxy(context, proxy, BluetoothProfile.HID_DEVICE)
        val end = SystemClock.elapsedRealtime() + STARTING_MS
        while (!registered && !refused && SystemClock.elapsedRealtime() < end) Thread.sleep(POLL_MS)
        if (registered) return
        down()
        throw failure("bluetooth.cant_be_keyboard")
    }

    private fun down() {
        hid?.let {
            host?.let(it::disconnect)
            it.unregisterApp()
            adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, it)
        }
        hid = null
        host = null
        registered = false
        refused = false
    }

    // pair shows this phone as a keyboard nearby and takes the device that
    // pairs from its own Bluetooth settings within 2 minutes, under name.
    private fun pair(name: String) {
        if (paired(name) != null) return
        bonded = null
        context.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
            .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, (PAIR_MS / 1000).toInt())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val end = SystemClock.elapsedRealtime() + PAIR_MS
        while (SystemClock.elapsedRealtime() < end) {
            bonded?.let {
                names.edit().putString(name, it.address).apply()
                return
            }
            Thread.sleep(POLL_MS)
        }
        throw failure("bluetooth.didnt_pair", "device" to name, "computer" to adapter.name)
    }

    private fun linked(name: String): BluetoothDevice {
        val device = paired(name) ?: throw failure("bluetooth.forgotten", "device" to name)
        if (host == device) return device
        host?.let { hid?.disconnect(it) }
        answered = null
        val end = SystemClock.elapsedRealtime() + LINK_MS
        while (host != device && SystemClock.elapsedRealtime() < end) {
            if (hid?.getConnectionState(device) == BluetoothProfile.STATE_DISCONNECTED) hid?.connect(device)
            Thread.sleep(POLL_MS)
        }
        if (host == device) return device
        hid?.disconnect(device)
        if (answered != device && device.bondState == BluetoothDevice.BOND_BONDED) throw failure("bluetooth.out_of_reach", "device" to name)
        throw failure("bluetooth.forgotten", "device" to name)
    }

    private fun send(name: String, reports: JSONArray) {
        val to = linked(name)
        for (at in 0 until reports.length()) {
            val report = reports.getJSONObject(at)
            val id = report.getInt("id")
            val data = Base64.getDecoder().decode(report.getString("data"))
            if (hid?.sendReport(to, id, data) != true) throw failure("bluetooth.out_of_reach", "device" to name)
            sent[id] = data
        }
    }

    private fun unlink(name: String) {
        val linked = host
        if (linked == null || linked == paired(name)) down()
    }

    // Only the system may remove a pairing; the hidden call that does it is refused on newer Android.
    private fun forget(name: String) {
        val device = paired(name) ?: return
        if (host == device) hid?.disconnect(device)
        val removed = runCatching { device.javaClass.getMethod("removeBond").invoke(device) == true }.getOrDefault(false)
        if (!removed) throw failure("bluetooth.unpair_here", "device" to name)
    }

    // paired is the bonded device pair took under name: going by its Bluetooth
    // name would take another phone of the same name.
    private fun paired(name: String): BluetoothDevice? {
        val address = names.getString(name, null) ?: return null
        return adapter.bondedDevices.firstOrNull { it.address == address }
    }

    private companion object {
        const val PAIR_MS = 120_000L
        const val STARTING_MS = 10_000L
        const val LINK_MS = 10_000L
        const val POLL_MS = 500L
    }
}

/** failure is an error Go hands the app as a word, e.g. {"word":"bluetooth.off"}, so it shows in the person's language. */
fun failure(word: String, vararg args: Pair<String, String>) =
    Exception(JSONObject().put("word", word).put("args", JSONObject(args.toMap())).toString())
