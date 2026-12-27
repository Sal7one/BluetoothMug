# Ember mug profile

[**Mug**](src/commonMain/kotlin/dev/sal7one/mug/Mug.kt) maps device fields and events onto a [BLE session](../ble/). The profile is Kotlin Multiplatform. The Android app owns scanning, pairing and reconnection. The optional [DrinkSession](src/commonMain/kotlin/dev/sal7one/mug/DrinkSession.kt) shares polling, debouncing, confirmed values and write recovery across targets.

## Exercise readback without a radio

```kotlin
import dev.sal7one.ble.BleSession
import dev.sal7one.mug.DemoLink
import dev.sal7one.mug.Mug
import kotlinx.coroutines.coroutineScope

suspend fun previewTarget(): Int = coroutineScope {
    val mug = Mug(BleSession(this, DemoLink()))
    try {
        mug.setTarget(5700) // 57 °C, returns the value read back
    } finally {
        mug.close()
    }
}
```

For a device connection, pass the session returned by [AndroidRadio](../ble-android/) to `Mug`. Read the device's current settings before sending user changes. `DemoLink` simulates temperature drift, battery and light state. It uses polling and cannot validate physical firmware.

## Observe a drink

Use `DrinkSession.open(scope, ble, deviceName)` with a discovered link, or `DrinkSession.demo(scope)` for an isolated preview. Opening owns the link and closes it on setup failure. Use one UI dispatcher for the scope and all controller actions. Collect `state` for immutable readings and `queue` for diagnostics. Run one `observe()` coroutine while visible, cancel it on stop and start a fresh observer on resume. Close the controller on device switch.

The controller refreshes the current temperature every 12 seconds with push enabled, or every 3.5 seconds when unavailable, plus the time spent reading. Other fields refresh every fourth cycle and relevant pushes trigger earlier reads. A live nonzero target waits 260 ms for edits to settle. Heat off bypasses that delay. A failed write or readback triggers a read if the session is still usable. It never resends the command.

## Profile conventions

- All operations use the same service selected during discovery. The standard service and two alternate Travel Mug UUIDs are covered by test doubles. See [hardware limits](../docs/roadmap.md).

- [Temperature](src/commonMain/kotlin/dev/sal7one/mug/Temperature.kt) uses two little-endian bytes in hundredths of a degree Celsius. The target range is 4900–6250. Zero turns heat off. Measured temperatures can fall outside the target range.
- `battery()` returns percent, charging status and optional battery temperature in hundredths of a degree Celsius. `liquid()` returns a state. `liquidLevel()` returns raw device units without assuming a volume or percentage.
- `setLight(0x42CEA6)` writes RGB plus full brightness. Both light and target writes require read and write capability. Return values reflect readback, which may differ from the requested value.
- Use `readable(field)` and `writable(field)` before exposing optional controls. `modelName` takes manufacturer bytes after the company ID and can return null. Actual discovered capabilities guide the UI.

## Refresh after a push

Collect `mug.updates` in a job tied to the connection. Call `mug.subscribe()` to enable push events. A false return means notifications are unavailable. Use polling in that case. Each update identifies a set of fields to re-read. [EmberProfile](src/commonMain/kotlin/dev/sal7one/mug/EmberProfile.kt) defines the identifiers and maps push codes to fields.

Cancel the collector and close the mug when the connection ends. A new connection needs a new session and subscription. Run `./gradlew :mug:jvmTest` for the shared protocol tests.
