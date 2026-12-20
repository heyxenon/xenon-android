package dev.xenon.devices

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import dev.xenon.Keys
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

// Bells listens to the doorbells nearby, as xenon on an iPhone does
// (Doorbell.swift): a keyboard rings this device through its doorbell to learn
// which of its Bluetooth bonds is this device, by the link the answer comes
// on. Anyone can ring a bell, so only a ring signed with the secret of one
// of the network's doorbells, kept by Go under "doorbells", is answered.
@SuppressLint("MissingPermission")
class Bells(private val context: Context, private val keys: Keys) {
    private val manager = context.getSystemService(BluetoothManager::class.java)

    // each doorbell's last ring number
    private val rang = context.getSharedPreferences("doorbell-rang", Context.MODE_PRIVATE)
    private val doors = ConcurrentHashMap<String, BluetoothGatt>() // by address
    private val subscribed = ConcurrentHashMap.newKeySet<String>()

    // Doors whose link dropped before this device subscribed, as one that also
    // serves an encrypted keyboard asks to pair: never connected to again, so
    // the person isn't asked over and over.
    private val refused = ConcurrentHashMap.newKeySet<String>()

    @Volatile private var scanning = false

    private val found = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            if (!doors.containsKey(device.address) &&
                device.address !in refused
            ) {
                device.connectGatt(context, false, listening, BluetoothDevice.TRANSPORT_LE)?.let {
                    doors[device.address] = it
                }
            }
        }
    }

    private val listening = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> gatt.discoverServices()

                BluetoothProfile.STATE_DISCONNECTED -> {
                    val address = gatt.device.address
                    if (!subscribed.remove(address)) refused.add(address)
                    doors.remove(address)
                    gatt.close()
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val bell =
                gatt.getService(Doorbell.SERVICE)?.getCharacteristic(Doorbell.BELL)
                    ?: return gatt.disconnect()
            gatt.setCharacteristicNotification(bell, true)
            val subscription = bell.getDescriptor(Doorbell.SUBSCRIPTION) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(
                    subscription,
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                )
            } else {
                @Suppress("DEPRECATION")
                subscription.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(subscription)
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) subscribed.add(gatt.device.address)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            bell: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            answer(gatt, bell, value)
        }

        @Deprecated("Android 12 and older")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            bell: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) answer(gatt, bell, bell.value)
        }
    }

    /** listen scans for doorbells from now on, while Bluetooth is on and Nearby devices allowed; it never asks. */
    @Synchronized
    fun listen() {
        if (scanning || !manager.adapter.isEnabled || !context.bluetoothAllowed()) return
        val scanner = manager.adapter.bluetoothLeScanner ?: return
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(Doorbell.SERVICE)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build()
        scanner.startScan(listOf(filter), settings, found)
        scanning = true
    }

    @Synchronized
    fun close() {
        if (scanning) runCatching { manager.adapter.bluetoothLeScanner?.stopScan(found) }
        scanning = false
        doors.values.forEach { it.close() }
        doors.clear()
        subscribed.clear()
    }

    // answer writes back the signed answer to "<number> <signature>", a ring
    // signed for this device with one of its doorbells' secrets and later than
    // that doorbell's last.
    private fun answer(gatt: BluetoothGatt, bell: BluetoothGattCharacteristic, value: ByteArray) {
        val parts = String(value).split(" ")
        val number = parts.getOrNull(0)?.toLongOrNull() ?: return
        val signature = parts.getOrNull(1) ?: return
        val doorbells =
            keys["doorbells"]?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return
        val me = doorbells.optString("device")
        val bells = doorbells.optJSONObject("bells") ?: return
        val signer = bells.keys().asSequence().firstOrNull { name ->
            MessageDigest.isEqual(
                sign(secretOf(bells, name), "ring", me, number).toByteArray(),
                signature.toByteArray()
            )
        } ?: return
        if (number <= rang.getLong(signer, 0)) return // a ring heard again gets no answer
        rang.edit().putLong(signer, number).apply()
        val answer = sign(secretOf(bells, signer), "answer", me, number).toByteArray()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(bell, answer, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
        } else {
            @Suppress("DEPRECATION")
            bell.value = answer
            @Suppress("DEPRECATION")
            gatt.writeCharacteristic(bell)
        }
    }

    private fun secretOf(bells: JSONObject, name: String) =
        Base64.getDecoder().decode(bells.getString(name))

    // sign is Go's signature (libxenon/control/bell.go in xenon-core): the first half of
    // HMAC-SHA256 of "<what> <device> <number>", in hex.
    private fun sign(secret: ByteArray, what: String, device: String, number: Long): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(secret, "HmacSHA256")) }
        return mac.doFinal("$what $device $number".toByteArray()).take(16).joinToString("") {
            "%02x".format(it)
        }
    }
}
