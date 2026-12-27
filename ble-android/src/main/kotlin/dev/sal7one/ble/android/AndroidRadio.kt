@file:Suppress("DEPRECATION")

package dev.sal7one.ble.android

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import dev.sal7one.ble.BleSession
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class Peer(
    val id: String,
    val name: String?,
    val rssi: Int,
    val services: Set<String>,
    val manufacturerData: Map<Int, ByteArray>,
    val paired: Boolean,
    // Keep the platform's LE address type for both scanned and bonded devices.
    internal val scannedDevice: BluetoothDevice? = null,
) {
    override fun toString() = "Peer(rssi=$rssi, paired=$paired)"
}

enum class RadioStatus { Unsupported, PermissionRequired, Disabled, LocationDisabled, Ready }
enum class Phase { Pairing, Connecting, Discovering }

/** The host owns the permission prompt and decides which advertisements to display. */
@SuppressLint("MissingPermission")
class AndroidRadio(context: Context) {
    private val app = context.applicationContext
    private val adapter get() = app.getSystemService(BluetoothManager::class.java)?.adapter

    val permissions get() = if (Build.VERSION.SDK_INT >= 31) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun status(): RadioStatus = when {
        adapter == null || !app.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) ->
            RadioStatus.Unsupported
        permissions.any { app.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED } ->
            RadioStatus.PermissionRequired
        adapter?.isEnabled != true -> RadioStatus.Disabled
        Build.VERSION.SDK_INT < 31 && !app.getSystemService(LocationManager::class.java).isLocationEnabled ->
            RadioStatus.LocationDisabled
        else -> RadioStatus.Ready
    }

    /** A snapshot of Android bonds. No scan, connection, or signal measurement is made. */
    fun pairedPeers(): List<Peer> = try {
        if (status() != RadioStatus.Ready) emptyList()
        else adapter?.bondedDevices.orEmpty().mapNotNull { device ->
            if (device.type == BluetoothDevice.DEVICE_TYPE_CLASSIC) return@mapNotNull null
            Peer(
                id = device.address,
                name = device.name,
                rssi = 0,
                services = emptySet(),
                manufacturerData = emptyMap(),
                paired = true,
                scannedDevice = device,
            )
        }
    } catch (_: SecurityException) {
        // Android can revoke access while we are reading a device's cached metadata.
        emptyList()
    }

    /** Cancelling collection always stops this scan, including while choosing a device. */
    fun scan(): Flow<Peer> = callbackFlow {
        check(status() == RadioStatus.Ready) { "Bluetooth isn't ready" }
        val scanner = checkNotNull(adapter?.bluetoothLeScanner) { "Bluetooth is off" }
        val callback = object : ScanCallback() {
            override fun onScanFailed(code: Int) {
                close(IllegalStateException("Scan failed ($code). Wait a moment and retry."))
            }

            override fun onScanResult(type: Int, result: ScanResult) {
                if (!result.isConnectable) return
                try {
                    val ad = result.scanRecord
                    val data = ad?.manufacturerSpecificData
                    val company = buildMap {
                        if (data != null) for (i in 0 until data.size()) {
                            put(data.keyAt(i), data.valueAt(i).copyOf())
                        }
                    }
                    trySend(Peer(
                        id = result.device.address,
                        name = ad?.deviceName ?: result.device.name,
                        rssi = result.rssi,
                        services = ad?.serviceUuids.orEmpty().map { it.toString() }.toSet(),
                        manufacturerData = company,
                        paired = result.device.bondState == BluetoothDevice.BOND_BONDED,
                        scannedDevice = result.device,
                    ))
                } catch (denied: SecurityException) {
                    close(denied)
                }
            }
        }
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            ensureActive()
            scanner.startScan(null, settings, callback)
            awaitClose()
        } finally {
            // The adapter can turn off or lose permission before collection ends.
            runCatching { scanner.stopScan(callback) }
        }
    }

    suspend fun connect(
        owner: CoroutineScope,
        peer: Peer,
        bond: Boolean = false,
        phase: (Phase) -> Unit = {},
    ): BleSession {
        currentCoroutineContext().ensureActive()
        owner.ensureActive()
        check(status() == RadioStatus.Ready) { "Check Bluetooth and Nearby devices access" }
        val device = peer.scannedDevice?.takeIf { it.address == peer.id }
            ?: checkNotNull(adapter).getRemoteDevice(peer.id)
        if (bond && device.bondState != BluetoothDevice.BOND_BONDED) {
            phase(Phase.Pairing)
            pair(device, owner)
        }
        val link = AndroidLink()
        try {
            phase(Phase.Connecting)
            owner.ensureActive()
            withTimeoutOrNull(20_000) {
                link.open(app, device)
                phase(Phase.Discovering)
                owner.ensureActive()
                link.discover()
            } ?: error("Connection timed out. Move closer and try again.")
            currentCoroutineContext().ensureActive()
            owner.ensureActive()
            return BleSession(owner, link)
        } catch (failure: Throwable) {
            link.close()
            throw failure
        }
    }

    private suspend fun pair(device: BluetoothDevice, owner: CoroutineScope) {
        currentCoroutineContext().ensureActive()
        owner.ensureActive()
        var started = device.bondState == BluetoothDevice.BOND_BONDING
        if (!started && device.bondState == BluetoothDevice.BOND_NONE) {
            check(device.createBond()) { "Pairing could not start. Put the device in pairing mode." }
        }
        // createBond returns before the OS updates bondState. Allow that transition.
        withTimeoutOrNull(45_000) {
            while (true) {
                owner.ensureActive()
                when (device.bondState) {
                    BluetoothDevice.BOND_BONDED -> break
                    BluetoothDevice.BOND_BONDING -> started = true
                    BluetoothDevice.BOND_NONE -> check(!started) { "Pairing cancelled. Try again." }
                }
                delay(250)
            }
        } ?: error("Pairing timed out. Check the Android pairing prompt.")
    }
}
