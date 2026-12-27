package dev.sal7one.fixture

import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.*
import android.bluetooth.BluetoothGattCharacteristic as Char
import android.bluetooth.le.*
import android.os.*
import android.widget.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private fun uuid(code: String) = UUID.fromString("fc54$code-236c-4c94-8fa9-944a3e5353fa")
private val cccd = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

/** Independent wire fixtures. Install with adb install -g on a second emulator only. */
@SuppressLint("MissingPermission", "SetTextI18n")
class Peripheral : Activity() {
    private val values = ConcurrentHashMap(mapOf(
        uuid("0002") to byteArrayOf(0x50, 0x14), // 52 °C
        uuid("0003") to byteArrayOf(0x44, 0x16), // 57 °C
        uuid("0007") to byteArrayOf(72, 0),
        uuid("0008") to byteArrayOf(5),
        uuid("0014") to byteArrayOf(66, -50, -90, -1),
    ))
    private val push = Char(uuid("0012"), Char.PROPERTY_NOTIFY, 0)
    private val service = BluetoothGattService(uuid("3622"), BluetoothGattService.SERVICE_TYPE_PRIMARY)
    private var server: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    @Volatile private var subscriber: BluetoothDevice? = null
    private lateinit var log: TextView

    private fun note(line: String) = runOnUiThread { log.append("$line\n") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        log = TextView(this).apply { textSize = 17f }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 130, 50, 0)
            addView(Button(context).apply {
                text = "Push 56°C"
                setOnClickListener {
                    values[uuid("0002")] = byteArrayOf(-32, 21)
                    emit(5)
                }
            })
            addView(log)
        })
        if (!Build.FINGERPRINT.contains("generic") && !Build.HARDWARE.startsWith("ranchu")) {
            note("Emulator required")
            return
        }
        val manager = getSystemService(BluetoothManager::class.java)
        advertiser = manager.adapter.bluetoothLeAdvertiser
        if (advertiser == null) {
            note("Enable Bluetooth and restart the fixture")
            return
        }
        server = manager.openGattServer(this, callbacks)
        for (id in values.keys) {
            val writable = id == uuid("0003") || id == uuid("0014")
            service.addCharacteristic(Char(id,
                Char.PROPERTY_READ or (if (writable) Char.PROPERTY_WRITE else 0),
                Char.PERMISSION_READ or (if (writable) Char.PERMISSION_WRITE else 0)))
        }
        push.addDescriptor(BluetoothGattDescriptor(cccd, BluetoothGattDescriptor.PERMISSION_WRITE))
        service.addCharacteristic(push)
        check(server?.addService(service) == true)
    }

    private val advertising = object : AdvertiseCallback() {
        override fun onStartSuccess(settings: AdvertiseSettings) = note("Advertising test service")
        override fun onStartFailure(code: Int) = note("Advertising error $code")
    }

    private fun emit(event: Byte) {
        val device = subscriber ?: return
        note("Push $event")
        server?.notifyCharacteristicChanged(device, push, false, byteArrayOf(event))
    }

    private val callbacks = object : BluetoothGattServerCallback() {
        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            check(status == 0)
            val settings = AdvertiseSettings.Builder().setConnectable(true)
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY).build()
            val data = AdvertiseData.Builder().addServiceUuid(ParcelUuid(service.uuid))
                .addManufacturerData(0xffff, "STILL".toByteArray()).build()
            advertiser?.startAdvertising(settings, data, advertising)
        }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, state: Int) {
            if (state == BluetoothProfile.STATE_DISCONNECTED) subscriber = null
            note("Connection $state / $status")
        }

        override fun onCharacteristicReadRequest(d: BluetoothDevice, request: Int, offset: Int, c: Char) {
            val data = values[c.uuid]
            server?.sendResponse(d, request, if (data == null) 2 else 0, offset, data)
        }

        override fun onCharacteristicWriteRequest(d: BluetoothDevice, request: Int, c: Char,
            prepared: Boolean, respond: Boolean, offset: Int, data: ByteArray) {
            val ok = !prepared && offset == 0 && ((c.uuid == uuid("0003") && data.size == 2) ||
                (c.uuid == uuid("0014") && data.size == 4))
            if (ok) {
                values[c.uuid] = data.copyOf()
                note("Write ${c.uuid.toString().take(8)} · ${data.joinToString { (it.toInt() and 255).toString() }}")
            }
            if (respond) server?.sendResponse(d, request, if (ok) 0 else 3, offset, null)
            if (ok && c.uuid == uuid("0003")) emit(4)
        }

        override fun onDescriptorWriteRequest(d: BluetoothDevice, request: Int, desc: BluetoothGattDescriptor,
            prepared: Boolean, respond: Boolean, offset: Int, data: ByteArray) {
            subscriber = if (data.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)) d else null
            note("Subscribed: ${subscriber != null}")
            if (respond) server?.sendResponse(d, request, 0, offset, null)
        }
    }

    override fun onDestroy() {
        advertiser?.stopAdvertising(advertising)
        server?.close()
        super.onDestroy()
    }
}
