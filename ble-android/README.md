# Android BLE adapter

[AndroidRadio](src/main/kotlin/dev/sal7one/ble/android/AndroidRadio.kt) scans for connectable peripherals and opens a [BleSession](../ble/) after service discovery. The library supports API 28 and newer. It contains no mug UUIDs or filtering rules.

## Connect a selected device

1. Check `radio.status()`. If permission is required, request `radio.permissions` through your activity and check again. The [library manifest](src/main/AndroidManifest.xml) declares scan and connect permissions on Android 12+, and fine location for earlier releases. The host handles disabled Bluetooth, legacy location settings and missing BLE hardware.
2. Collect `radio.scan()` while the picker is visible. Each collection starts a low-latency scan. Filter advertisements by profile, deduplicate by `Peer.id`, and cancel collection when the user picks a device or leaves the screen. The caller sets the scan duration.
3. Connect the selected peer. Keep the owner scope alive for the session. Enable bonding only when the device requires it and the user has chosen to pair.

```kotlin
import dev.sal7one.ble.BleSession
import dev.sal7one.ble.android.AndroidRadio
import dev.sal7one.ble.android.Peer
import kotlinx.coroutines.CoroutineScope

suspend fun openDevice(
    radio: AndroidRadio,
    owner: CoroutineScope,
    selected: Peer,
    requiresPairing: Boolean,
): BleSession = radio.connect(owner, selected, bond = requiresPairing)
```

The optional `phase` callback reports pairing, connecting and discovery. Pairing allows 45 seconds. Connection and service discovery share 20 seconds. Call `session.close()` or cancel the owner on teardown. Reconnect by opening a new session.

## Previously paired devices

Call `radio.pairedPeers()` while the picker is open to get a synchronous snapshot of Android bonds without starting a scan. Classic-only devices are excluded. Android can report an unknown device type or a missing name. Check `radio.status()` before interpreting an empty result, since an unavailable radio or revoked permission also returns an empty list.

Paired devices may be out of range. These entries have no advertisement data and use `rssi = 0` for an unavailable reading. Filter by your application's saved device IDs or profile hints, and prefer a current scan result for the same ID. Pass the returned `Peer` to `connect` so Android retains the device's LE address type. If a bond or address has changed, ask the user to scan again and choose the device. Removing an app's local history leaves Android bonds intact.

## Callback behavior

[AndroidLink](src/main/kotlin/dev/sal7one/ble/android/AndroidLink.kt) accepts callbacks from its own GATT object. [GattReplies](src/main/kotlin/dev/sal7one/ble/android/GattReplies.kt) matches the operation, attribute instances and descriptor UUID. Android supplies no per-request ID for identical operations. A missed deadline ends the session so a late response cannot satisfy a request on a new connection.

- Writes require acknowledged write support. The adapter sends one payload per operation and does not split long values.
- Subscriptions require notification or indication support and a client configuration descriptor. Collect before subscribing if the first event matters. The flow has no replay and can drop older events when collectors fall behind.
- A failed acknowledgement raises `GattFailure` with the platform status. A disconnect or service change ends the link. The app owns retries and user messaging.

Run `./gradlew :ble-android:testDebugUnitTest` to exercise callback matching without hardware. Pairing, radio behavior and firmware compatibility need separate device verification.
