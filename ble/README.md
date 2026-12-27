# BLE sessions

[**BleSession**](src/commonMain/kotlin/dev/sal7one/ble/BleSession.kt) coordinates GATT operations for one connected peripheral. Its Kotlin Multiplatform API accepts any device profile. The [Android adapter](../ble-android/) handles discovery and returns a ready session.

## Read a standard battery characteristic

```kotlin
import dev.sal7one.ble.Access
import dev.sal7one.ble.Attribute
import dev.sal7one.ble.BleSession

suspend fun readBattery(session: BleSession): Int? {
    val level = Attribute(
        service = "0000180f-0000-1000-8000-00805f9b34fb",
        characteristic = "00002a19-0000-1000-8000-00805f9b34fb",
    )
    if (!session.supports(level, Access.Read)) return null
    val raw = session.read(level, "Read battery").single().toInt() and 0xff
    return raw.also { require(it <= 100) }
}
```

Use canonical lowercase UUIDs. Supply service and characteristic instance IDs when UUIDs repeat. Check capabilities after each discovery.

| Operation | Scheduling and result |
| --- | --- |
| `read` | Background priority. Returns bytes for the profile to decode. |
| `write` | Interactive priority. Copies the input and waits for acknowledgement. |
| `writeAndRead` | Keeps the write and readback together in one slot. Returns the actual bytes for the profile to verify. |
| `subscribe` | Configures notifications through the same queue. Collect `notifications` in a connection-scoped job. Collection ends when the session closes. |

A write key replaces only waiting work with the same key. In-flight work still owns the slot after caller cancellation. A six-second deadline covers the entire operation, including both halves of a write with readback. A timeout can leave the device's state unknown. Watch `snapshot` for closure and reconnect with a new session. See [Pipeline](../pipeline/) for exception behavior.

## Add a platform adapter

Implement `BleLink` for one connected device with services already discovered. Transfer ownership to `BleSession(owner, link)`. Complete each suspending operation only on the matching callback or a definite rejection. Publish unsolicited changes separately, signal disconnect through `disconnected`, and make `close()` release platform resources safely. Avoid adding a second operation queue.

The shared module targets JVM, iOS Arm64, iOS Simulator Arm64 and macOS Arm64. Apple targets still need a platform radio adapter for physical I/O.

Run `./gradlew :ble:jvmTest` from the repository root.
