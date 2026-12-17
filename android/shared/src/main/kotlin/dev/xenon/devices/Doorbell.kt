package dev.xenon.devices

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

// Doorbell is a small Bluetooth LE service on this device that xenon on the
// devices nearby listens to: on an iPhone, which iOS pauses once xenon isn't
// in front, iOS wakes xenon at each ring, and it writes its answer back. Go
// signs each ring and its answer with the secret it keeps for the listener,
// so the service itself trusts no one.
@SuppressLint("MissingPermission")
class Doorbell(private val context: Context, private val keyboardHost: () -> BluetoothDevice?) {
    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val bell = BluetoothGattCharacteristic(
        BELL,
        BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_WRITE,
        BluetoothGattCharacteristic.PERMISSION_WRITE
    ).apply {
        addDescriptor(
            BluetoothGattDescriptor(
                SUBSCRIPTION,
                BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
            )
        )
    }
    private val subscribed = ConcurrentHashMap.newKeySet<BluetoothDevice>()

    // each ring's waiter, by the answer it waits for
    private val waiting = ConcurrentHashMap<String, CompletableFuture<BluetoothDevice>>()

    @Volatile private var server: BluetoothGattServer? = null

    private val callback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, state: Int) {
            if (state == BluetoothProfile.STATE_DISCONNECTED) subscribed.remove(device)
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray
        ) {
            if (responseNeeded) {
                server?.sendResponse(
                    device,
                    requestId,
                    BluetoothGatt.GATT_SUCCESS,
                    0,
                    null
                )
            }
            waiting[String(value)]?.complete(device)
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray
        ) {
            if (value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)) {
                subscribed.add(
                    device
                )
            } else {
                subscribed.remove(device)
            }
            if (responseNeeded) {
                server?.sendResponse(
                    device,
                    requestId,
                    BluetoothGatt.GATT_SUCCESS,
                    0,
                    null
                )
            }
        }
    }

    private val advertised = object : AdvertiseCallback() {}

    /** serve opens the service and shows it nearby, unless it is open already. */
    @Synchronized
    fun serve() {
        if (server != null) return
        val opened = manager.openGattServer(context, callback) ?: throw failure("bluetooth.off")
        opened.addService(
            BluetoothGattService(SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply {
                addCharacteristic(bell)
            }
        )
        server = opened
        // Dropping a stale link has an iPhone subscribe again, but never the keyboard's own link.
        for (device in manager.getConnectedDevices(BluetoothProfile.GATT_SERVER)) {
            if (device.address != keyboardHost()?.address) opened.cancelConnection(device)
        }
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        manager.adapter.bluetoothLeAdvertiser?.startAdvertising(
            settings,
            AdvertiseData.Builder().addServiceUuid(ParcelUuid(SERVICE)).build(),
            advertised
        )
    }

    /** ring tells every subscribed device Go's signed ring, "<number> <signature>", for device, and returns the one that writes answer back. */
    fun ring(ring: String, answer: String, iphone: String): BluetoothDevice {
        if (subscribed.isEmpty()) throw failure("bluetooth.not_listening", "device" to iphone)
        val answered = CompletableFuture<BluetoothDevice>()
        waiting[answer] = answered
        try {
            val value = ring.toByteArray()
            for (device in subscribed) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    server?.notifyCharacteristicChanged(device, bell, false, value)
                } else {
                    @Suppress("DEPRECATION")
                    bell.value = value
                    @Suppress("DEPRECATION")
                    server?.notifyCharacteristicChanged(device, bell, false)
                }
            }
            return answered.get(ANSWER_MS, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            throw failure("bluetooth.no_answer", "device" to iphone)
        } finally {
            waiting.remove(answer)
        }
    }

    @Synchronized
    fun close() {
        manager.adapter.bluetoothLeAdvertiser?.stopAdvertising(advertised)
        server?.close()
        server = null
        subscribed.clear()
    }

    companion object {
        val SERVICE: UUID = UUID.fromString("C7971390-1DA0-4F59-9690-138E1A4FACC4")
        val BELL: UUID = UUID.fromString("369E7DCB-08B1-42DE-B212-8A8842BBE7BB")

        // the standard descriptor a central writes to subscribe
        val SUBSCRIPTION: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val ANSWER_MS = 10_000L // iOS gives a woken app about 10 s
    }
}
