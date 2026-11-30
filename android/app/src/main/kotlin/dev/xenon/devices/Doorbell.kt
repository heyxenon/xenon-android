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

// Doorbell is a small Bluetooth LE service beside this phone's keyboard. An
// iPhone's xenon subscribes to its bell, and iOS wakes xenon there each time
// it rings, which nothing else can do once iOS has paused xenon.
@SuppressLint("MissingPermission")
class Doorbell(private val context: Context) {
    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val bell = BluetoothGattCharacteristic(BELL, BluetoothGattCharacteristic.PROPERTY_NOTIFY, 0).apply {
        addDescriptor(BluetoothGattDescriptor(SUBSCRIPTION, BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE))
    }
    private val subscribed = ConcurrentHashMap.newKeySet<BluetoothDevice>()
    @Volatile private var server: BluetoothGattServer? = null

    private val callback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, state: Int) {
            if (state == BluetoothProfile.STATE_DISCONNECTED) subscribed.remove(device)
        }

        override fun onDescriptorWriteRequest(device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor, preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray) {
            if (value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)) subscribed.add(device) else subscribed.remove(device)
            if (responseNeeded) server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
        }
    }

    private val advertised = object : AdvertiseCallback() {}

    /** serve opens the service and shows it nearby, unless it is open already. */
    @Synchronized
    fun serve() {
        if (server != null) return
        val opened = manager.openGattServer(context, callback) ?: return
        opened.addService(BluetoothGattService(SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply { addCharacteristic(bell) })
        server = opened
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        manager.adapter.bluetoothLeAdvertiser?.startAdvertising(settings, AdvertiseData.Builder().addServiceUuid(ParcelUuid(SERVICE)).build(), advertised)
    }

    /** ring tells every subscribed iPhone what Go rings, "<iphone> <this device>". */
    fun ring(what: String) {
        if (subscribed.isEmpty()) throw Exception(NOBODY)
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
        const val NOBODY = "xenon on the iPhone isn't listening for this phone. Open xenon there once."
    }
}
