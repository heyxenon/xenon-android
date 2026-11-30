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
import android.os.SystemClock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

// Doorbell is a small Bluetooth LE service beside this phone's keyboard, for
// an iPhone's xenon, which iOS pauses once it isn't in front. Whose reads as
// this phone's address on the network, so xenon finds its own keyboard's
// doorbell without pairing with a stranger's. The bell itself takes only an
// encrypted link from a device this phone is bonded with: xenon subscribes
// to it, iOS wakes xenon at each ring, and xenon writes the ring back once
// its notification shows.
@SuppressLint("MissingPermission")
class Doorbell(private val context: Context) {
    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val whose = BluetoothGattCharacteristic(WHOSE, BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ)
    private val bell = BluetoothGattCharacteristic(
        BELL,
        BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_WRITE,
        BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED,
    ).apply {
        addDescriptor(BluetoothGattDescriptor(SUBSCRIPTION, BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED or BluetoothGattDescriptor.PERMISSION_WRITE_ENCRYPTED))
    }
    private val subscribed = ConcurrentHashMap.newKeySet<BluetoothDevice>()
    private val answers = LinkedBlockingQueue<String>()
    private val rings = AtomicLong()
    @Volatile private var server: BluetoothGattServer? = null
    @Volatile private var address = ByteArray(0)

    private val callback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, state: Int) {
            if (state == BluetoothProfile.STATE_DISCONNECTED) subscribed.remove(device)
        }

        override fun onCharacteristicReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, characteristic: BluetoothGattCharacteristic) {
            server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, address.copyOfRange(minOf(offset, address.size), address.size))
        }

        override fun onCharacteristicWriteRequest(device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic, preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray) {
            val bonded = device.bondState == BluetoothDevice.BOND_BONDED
            if (responseNeeded) server?.sendResponse(device, requestId, if (bonded) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION, 0, null)
            if (bonded) answers.offer(String(value))
        }

        override fun onDescriptorWriteRequest(device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor, preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray) {
            val bonded = device.bondState == BluetoothDevice.BOND_BONDED
            if (responseNeeded) server?.sendResponse(device, requestId, if (bonded) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION, 0, null)
            if (bonded && value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)) subscribed.add(device) else subscribed.remove(device)
        }
    }

    private val advertised = object : AdvertiseCallback() {}

    /** serve opens the service as this phone's, at address on the network, and shows it nearby, unless it is open already. */
    @Synchronized
    fun serve(address: String) {
        this.address = address.toByteArray()
        if (server != null) return
        val opened = manager.openGattServer(context, callback) ?: throw failure("bluetooth.off")
        opened.addService(BluetoothGattService(SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply {
            addCharacteristic(whose)
            addCharacteristic(bell)
        })
        server = opened
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        manager.adapter.bluetoothLeAdvertiser?.startAdvertising(settings, AdvertiseData.Builder().addServiceUuid(ParcelUuid(SERVICE)).build(), advertised)
    }

    /**
     * ring tells every subscribed iPhone what Go rings, "<iphone> <this device>",
     * with this ring's number after it, and returns once that iPhone writes this
     * very ring back, within ANSWER_MS.
     */
    fun ring(what: String) {
        val iphone = what.substringBefore(' ')
        if (subscribed.isEmpty()) throw failure("bluetooth.not_listening", "device" to iphone)
        val rung = "$what ${rings.incrementAndGet()}"
        val value = rung.toByteArray()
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
        val end = SystemClock.elapsedRealtime() + ANSWER_MS
        while (true) {
            val left = end - SystemClock.elapsedRealtime()
            val answer = if (left > 0) answers.poll(left, TimeUnit.MILLISECONDS) else null
            if (answer == null) throw failure("bluetooth.didnt_answer", "device" to iphone)
            if (answer == rung) return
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
        val WHOSE: UUID = UUID.fromString("5D9F0C4E-2B7A-4F1E-9C3D-8A6B1E2F4D70")
        val BELL: UUID = UUID.fromString("369E7DCB-08B1-42DE-B212-8A8842BBE7BB")
        val SUBSCRIPTION: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb") // the standard descriptor a central writes to subscribe
        const val ANSWER_MS = 10_000L // iOS gives a woken app about 10 s
    }
}
