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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

// Doorbell is a small Bluetooth LE service beside this phone's keyboard. An
// iPhone's xenon reads whose it is, subscribes to its bell if it is its own
// keyboard's, and iOS wakes xenon there each time it rings, which nothing
// else can do once iOS has paused xenon. Woken, xenon writes back once its
// notification shows.
@SuppressLint("MissingPermission")
class Doorbell(private val context: Context) {
    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val bell = BluetoothGattCharacteristic(
        BELL,
        BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_WRITE,
        BluetoothGattCharacteristic.PERMISSION_READ or BluetoothGattCharacteristic.PERMISSION_WRITE,
    ).apply {
        addDescriptor(BluetoothGattDescriptor(SUBSCRIPTION, BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE))
    }
    private val subscribed = ConcurrentHashMap.newKeySet<BluetoothDevice>()
    private val answers = LinkedBlockingQueue<String>()
    @Volatile private var server: BluetoothGattServer? = null
    @Volatile private var whose = ByteArray(0) // this phone's address on the network

    private val callback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, state: Int) {
            if (state == BluetoothProfile.STATE_DISCONNECTED) subscribed.remove(device)
        }

        override fun onCharacteristicReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, characteristic: BluetoothGattCharacteristic) {
            server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, whose.copyOfRange(minOf(offset, whose.size), whose.size))
        }

        override fun onCharacteristicWriteRequest(device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic, preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray) {
            if (responseNeeded) server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
            answers.offer(String(value))
        }

        override fun onDescriptorWriteRequest(device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor, preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray) {
            if (value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)) subscribed.add(device) else subscribed.remove(device)
            if (responseNeeded) server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
        }
    }

    private val advertised = object : AdvertiseCallback() {}

    /** serve opens the service as this phone's, at address, and shows it nearby, unless it is open already. */
    @Synchronized
    fun serve(address: String) {
        whose = address.toByteArray()
        if (server != null) return
        val opened = manager.openGattServer(context, callback) ?: throw failure("bluetooth.off")
        opened.addService(BluetoothGattService(SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply { addCharacteristic(bell) })
        server = opened
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        manager.adapter.bluetoothLeAdvertiser?.startAdvertising(settings, AdvertiseData.Builder().addServiceUuid(ParcelUuid(SERVICE)).build(), advertised)
    }

    /** ring tells every subscribed iPhone what Go rings, "<iphone> <this device>", and returns once that iPhone answers. */
    fun ring(what: String) {
        val iphone = what.substringBefore(' ')
        if (subscribed.isEmpty()) throw failure("bluetooth.not_listening", "device" to iphone)
        answers.clear()
        val value = what.toByteArray()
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
        while (true) {
            val answer = answers.poll(ANSWER_MS, TimeUnit.MILLISECONDS) ?: throw failure("bluetooth.no_answer", "device" to iphone)
            if (answer == iphone) return
        }
    }

    @Synchronized
    fun close() {
        manager.adapter.bluetoothLeAdvertiser?.stopAdvertising(advertised)
        server?.close()
        server = null
        subscribed.clear()
    }

    private companion object {
        val SERVICE: UUID = UUID.fromString("C7971390-1DA0-4F59-9690-138E1A4FACC4")
        val BELL: UUID = UUID.fromString("369E7DCB-08B1-42DE-B212-8A8842BBE7BB")
        val SUBSCRIPTION: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb") // the standard descriptor a central writes to subscribe
        const val ANSWER_MS = 10_000L // iOS gives a woken app about 10 s
    }
}
