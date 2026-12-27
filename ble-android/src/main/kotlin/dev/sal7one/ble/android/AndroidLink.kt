@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package dev.sal7one.ble.android

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.BluetoothGattCharacteristic as Characteristic
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import dev.sal7one.ble.*
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.*

private val cccd = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

private fun Characteristic.attribute() = Attribute(
    service.uuid.toString(), uuid.toString(), service.instanceId, instanceId,
)

private fun Characteristic.has(flag: Int) = (properties and flag) != 0

/** Every callback belongs to exactly one connection attempt. Reconnect with a fresh object. */
@SuppressLint("MissingPermission")
internal class AndroidLink : BluetoothGattCallback(), BleLink {
    private val client = AtomicReference<BluetoothGatt?>()
    private val connected = CompletableDeferred<Unit>()
    private val discovered = CompletableDeferred<Unit>()
    private val replies = GattReplies()
    private val ended = MutableStateFlow(false)
    private val events = MutableSharedFlow<Notification>(
        extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val disconnected = ended.asStateFlow()
    override val notifications = events.asSharedFlow()

    // Registration and callback delivery use the same looper, including a fast cached connection.
    suspend fun open(context: Context, device: BluetoothDevice) = withContext(Dispatchers.Main.immediate) {
        val gatt = device.connectGatt(context, false, this@AndroidLink, BluetoothDevice.TRANSPORT_LE,
            BluetoothDevice.PHY_LE_1M_MASK, Handler(Looper.getMainLooper()))
        client.set(checkNotNull(gatt) { "Android couldn't open the device" })
        connected.await()
    }

    suspend fun discover() {
        check(requireClient().discoverServices()) { "Service discovery could not start" }
        discovered.await()
    }

    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, state: Int) {
        if (client.get() !== gatt) return
        when {
            // Connection failures use a different status namespace from ATT operations.
            status != BluetoothGatt.GATT_SUCCESS -> end(IllegalStateException("Bluetooth connection failed ($status)"))
            state == BluetoothProfile.STATE_CONNECTED -> connected.complete(Unit)
            state == BluetoothProfile.STATE_DISCONNECTED -> close()
        }
    }

    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
        if (client.get() !== gatt) return
        if (status == BluetoothGatt.GATT_SUCCESS) discovered.complete(Unit)
        else discovered.completeExceptionally(GattFailure(status))
    }

    override fun onServiceChanged(gatt: BluetoothGatt) {
        if (client.get() === gatt) close()
    }

    private fun requireClient() = checkNotNull(client.get()) { "Device disconnected" }

    private fun find(a: Attribute): Characteristic? = client.get()?.services
        ?.filter { it.uuid.toString() == a.service && (a.serviceInstance == null || a.serviceInstance == it.instanceId) }
        ?.flatMap { it.characteristics }
        ?.singleOrNull { it.uuid.toString() == a.characteristic &&
            (a.characteristicInstance == null || a.characteristicInstance == it.instanceId) }

    private fun resolve(a: Attribute) = checkNotNull(find(a)) { "Missing or ambiguous characteristic" }

    override fun supports(attribute: Attribute, access: Access): Boolean {
        val c = find(attribute) ?: return false
        return when (access) {
            Access.Read -> c.has(Characteristic.PROPERTY_READ)
            Access.Write -> c.has(Characteristic.PROPERTY_WRITE)
            Access.Notify -> c.getDescriptor(cccd) != null &&
                (c.has(Characteristic.PROPERTY_NOTIFY) || c.has(Characteristic.PROPERTY_INDICATE))
        }
    }

    // Android may revoke access between a permission check and any platform call.
    private inline fun <T> withAccess(block: () -> T): T = try {
        block()
    } catch (denied: SecurityException) {
        end(denied)
        throw denied
    }

    @androidx.annotation.RequiresApi(33)
    private fun accepted(status: Int): Boolean = when (status) {
        BluetoothStatusCodes.SUCCESS -> true
        BluetoothStatusCodes.ERROR_MISSING_BLUETOOTH_CONNECT_PERMISSION ->
            throw SecurityException("Bluetooth permission required")
        BluetoothStatusCodes.ERROR_BLUETOOTH_NOT_ENABLED,
        BluetoothStatusCodes.ERROR_PROFILE_SERVICE_NOT_BOUND -> {
            close()
            false
        }
        else -> false
    }

    override suspend fun read(attribute: Attribute): ByteArray = withAccess {
        val c = resolve(attribute)
        check(c.has(Characteristic.PROPERTY_READ)) { "Bluetooth characteristic is not readable" }
        replies.await(ReplyKey(Operation.Read, c.attribute())) {
            requireClient().readCharacteristic(c)
        }
    }

    override suspend fun write(attribute: Attribute, value: ByteArray): Unit = withAccess {
        val c = resolve(attribute)
        check(c.has(Characteristic.PROPERTY_WRITE)) { "Acknowledged writes are unavailable" }
        replies.await(ReplyKey(Operation.Write, c.attribute())) {
            val gatt = requireClient()
            if (Build.VERSION.SDK_INT >= 33) {
                accepted(gatt.writeCharacteristic(c, value, Characteristic.WRITE_TYPE_DEFAULT))
            } else {
                c.writeType = Characteristic.WRITE_TYPE_DEFAULT
                c.value = value
                gatt.writeCharacteristic(c)
            }
        }
    }

    override suspend fun subscribe(attribute: Attribute): Unit = withAccess {
        val gatt = requireClient()
        val c = resolve(attribute)
        val descriptor = checkNotNull(c.getDescriptor(cccd)) { "Missing notification descriptor" }
        val bytes = when {
            c.has(Characteristic.PROPERTY_NOTIFY) -> BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            c.has(Characteristic.PROPERTY_INDICATE) -> BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            else -> error("Bluetooth notifications unavailable")
        }
        check(gatt.setCharacteristicNotification(c, true)) { "Cannot enable notifications" }
        try {
            replies.await(ReplyKey(Operation.Configure, c.attribute(), cccd.toString())) {
                if (Build.VERSION.SDK_INT >= 33) {
                    accepted(gatt.writeDescriptor(descriptor, bytes))
                } else {
                    descriptor.value = bytes
                    gatt.writeDescriptor(descriptor)
                }
            }
        } catch (failure: Throwable) {
            runCatching { gatt.setCharacteristicNotification(c, false) }
            throw failure
        }
    }

    override fun onCharacteristicRead(gatt: BluetoothGatt, c: Characteristic, value: ByteArray, status: Int) {
        if (client.get() === gatt) replies.deliver(ReplyKey(Operation.Read, c.attribute()), status, value)
    }

    override fun onCharacteristicRead(gatt: BluetoothGatt, c: Characteristic, status: Int) =
        onCharacteristicRead(gatt, c, c.value ?: byteArrayOf(), status)

    override fun onCharacteristicWrite(gatt: BluetoothGatt, c: Characteristic, status: Int) {
        if (client.get() === gatt) replies.deliver(ReplyKey(Operation.Write, c.attribute()), status)
    }

    override fun onDescriptorWrite(gatt: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
        if (client.get() === gatt) replies.deliver(
            ReplyKey(Operation.Configure, d.characteristic.attribute(), d.uuid.toString()), status,
        )
    }

    override fun onCharacteristicChanged(gatt: BluetoothGatt, c: Characteristic, value: ByteArray) {
        if (client.get() === gatt) events.tryEmit(Notification(c.attribute(), value.copyOf()))
    }

    override fun onCharacteristicChanged(gatt: BluetoothGatt, c: Characteristic) {
        c.value?.let { onCharacteristicChanged(gatt, c, it) }
    }

    override fun close() = end(IllegalStateException("Device disconnected"))

    private fun end(reason: Throwable) {
        val gatt = client.getAndSet(null) ?: return
        ended.value = true
        connected.completeExceptionally(reason)
        discovered.completeExceptionally(reason)
        replies.fail(reason)
        runCatching { gatt.disconnect() }
        runCatching { gatt.close() }
    }
}
