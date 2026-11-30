package dev.xenon.devices

import android.annotation.SuppressLint
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.ParcelUuid
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import dev.xenon.MainActivity
import dev.xenon.bluetoothAllowed
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

// Radio makes this phone another device's Bluetooth keyboard and mouse. The
// Bluetooth HID device came in Android 9, so run refuses before it.
@SuppressLint("MissingPermission", "NewApi")
class Radio(private val context: Context) {
    private val adapter = context.getSystemService(BluetoothManager::class.java).adapter
    private val callbacks = Executors.newSingleThreadExecutor()
    private val names = context.getSharedPreferences("bluetooth-names", Context.MODE_PRIVATE) // pair's devices, by Go's name
    private val sent = ConcurrentHashMap<Int, ByteArray>()
    @Volatile private var hid: BluetoothHidDevice? = null
    @Volatile private var registered = false
    @Volatile private var refused = false
    @Volatile private var host: BluetoothDevice? = null
    @Volatile private var answered: BluetoothDevice? = null
    @Volatile private var bonded: BluetoothDevice? = null

    private val heard = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
            when (intent.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> answered = device
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> if (device.bondState == BluetoothDevice.BOND_BONDED) bonded = device
            }
        }
    }

    @Volatile private var gatt: BluetoothGattServer? = null

    // readable answers a read of the pairing value, which Android lets
    // through only once the reader paired.
    private val readable = object : BluetoothGattServerCallback() {
        override fun onCharacteristicReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, characteristic: BluetoothGattCharacteristic) {
            gatt?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, byteArrayOf(1))
        }
    }

    private val advertising = object : AdvertiseCallback() {}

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
        ContextCompat.registerReceiver(context, heard, IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED).apply { addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED) }, ContextCompat.RECEIVER_EXPORTED)
    }

    /** run does one of Go's radio ops and returns once it is done. */
    fun run(op: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) throw Exception(CANT)
        if (!adapter.isEnabled) throw Exception("Bluetooth is off.")
        allowed()
        val o = JSONObject(op)
        val name = o.getString("name")
        when (o.getString("do")) {
            "pair" -> {
                up(o.getString("descriptor"))
                pair(name)
            }
            "link" -> {
                up(o.getString("descriptor"))
                linked(name)
            }
            "send" -> send(name, o.getJSONArray("reports"))
            "unlink" -> unlink(name)
            "forget" -> forget(name)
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
            if (SystemClock.elapsedRealtime() >= end) throw Exception("Allow Nearby devices for xenon on this phone.")
            Thread.sleep(POLL_MS)
        }
    }

    /** close lets go of Bluetooth when the app goes. */
    fun close() {
        context.unregisterReceiver(heard)
        down()
    }

    // up makes this phone a Bluetooth keyboard with Go's descriptor, within 10 s.
    private fun up(base64: String) {
        if (registered) return
        val descriptor = Base64.getDecoder().decode(base64)
        if (descriptor.isEmpty()) throw Exception(CANT)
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
        throw Exception(CANT)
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

    // pair shows xenon's pairing service over Bluetooth LE, whose one value
    // only a paired device may read, and takes the device that pairs reading
    // it from xenon there within 2 minutes, under name.
    private fun pair(name: String) {
        if (paired(name) != null) return
        bonded = null
        val served = context.getSystemService(BluetoothManager::class.java).openGattServer(context, readable)
        gatt = served
        served.addService(BluetoothGattService(PAIRING, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply {
            addCharacteristic(BluetoothGattCharacteristic(PAIRED, BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED))
        })
        val advertiser = adapter.bluetoothLeAdvertiser ?: throw Exception(CANT)
        val settings = AdvertiseSettings.Builder().setConnectable(true).setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY).build()
        advertiser.startAdvertising(settings, AdvertiseData.Builder().addServiceUuid(ParcelUuid(PAIRING)).build(), advertising)
        try {
            val end = SystemClock.elapsedRealtime() + PAIR_MS
            while (SystemClock.elapsedRealtime() < end) {
                bonded?.let {
                    names.edit().putString(name, it.address).apply()
                    return
                }
                Thread.sleep(POLL_MS)
            }
            throw Exception("$name didn't pair. Tap Pair in xenon there.")
        } finally {
            advertiser.stopAdvertising(advertising)
            served.close()
            gatt = null
        }
    }

    private fun linked(name: String): BluetoothDevice {
        val device = paired(name) ?: throw Exception(FORGOTTEN)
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
        if (answered != device && device.bondState == BluetoothDevice.BOND_BONDED) throw Exception(AWAY)
        throw Exception(FORGOTTEN)
    }

    private fun send(name: String, reports: JSONArray) {
        val to = linked(name)
        for (at in 0 until reports.length()) {
            val report = reports.getJSONObject(at)
            val id = report.getInt("id")
            val data = Base64.getDecoder().decode(report.getString("data"))
            if (hid?.sendReport(to, id, data) != true) throw Exception(AWAY)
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
        if (!removed) throw Exception("Unpair $name in this phone's Bluetooth settings.")
    }

    // paired is the bonded device pair took under name: going by its Bluetooth
    // name would take another phone of the same name.
    private fun paired(name: String): BluetoothDevice? {
        val address = names.getString(name, null) ?: return null
        return adapter.bondedDevices.firstOrNull { it.address == address }
    }

    private companion object {
        // xenon's Bluetooth LE pairing service and its one value, the same on every buddy and on the iPhone.
        val PAIRING: UUID = UUID.fromString("467fd1c1-b93d-4d88-bf24-dbae665f1920")
        val PAIRED: UUID = UUID.fromString("ca3268b8-20c2-41db-b718-e60cebeb1da3")
        const val CANT = "This device can't be a Bluetooth keyboard."
        const val AWAY = "It's out of reach."
        const val FORGOTTEN = "It forgot this phone. Pair again."
        const val PAIR_MS = 120_000L
        const val STARTING_MS = 10_000L
        const val LINK_MS = 10_000L
        const val POLL_MS = 500L
    }
}
