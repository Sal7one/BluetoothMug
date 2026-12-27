# How a temperature edit reaches the mug

[Open the interactive architecture map](still.html) from a local checkout, or download the raw HTML from GitHub and open it in a browser. The viewer works offline. Source links require access to this repository. Use the guided views for connection setup, a target change, switching mugs and Demo. Select any component to see the relevant Kotlin lines.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="dark.png">
  <img src="light.png" alt="Android Compose and device selection drive shared Kotlin drink state, profile, BLE session and operation queue. The session calls an Android adapter or a simulated mug.">
</picture>

## What owns each decision

1. [StillModel](../../app/src/main/kotlin/dev/sal7one/still/StillModel.kt) starts in Demo. It combines Android bonds and fresh scans by peer ID. An explicit switch closes the active link before bonding and discovery. The next device becomes active only after its initial reads succeed. [MugHistory](../../app/src/main/kotlin/dev/sal7one/still/MugHistory.kt) stores confirmed readings by peer ID and local names separately from the shared libraries.
2. [DrinkSession](../../mug/src/commonMain/kotlin/dev/sal7one/mug/DrinkSession.kt) publishes a read-only stream of immutable state. It waits briefly for the ruler to settle, then asks [Mug](../../mug/src/commonMain/kotlin/dev/sal7one/mug/Mug.kt) to encode the target. The confirmed value comes from the device.
3. [BleSession](../../ble/src/commonMain/kotlin/dev/sal7one/ble/BleSession.kt) submits one operation to [Pipeline](../../pipeline/src/commonMain/kotlin/dev/sal7one/pipeline/Pipeline.kt). The queue executes the supplied block. It holds the slot through both the acknowledged write and the readback.
4. [AndroidLink](../../ble-android/src/main/kotlin/dev/sal7one/ble/android/AndroidLink.kt) matches GATT callbacks and forwards unsolicited notifications separately. A push can trigger a later queued read. The Android adapter owns no second scheduler.
5. A failed operation can leave the session usable. An unanswered operation closes it. The app returns to a new Demo on link loss and offers a manual connection attempt. It never transfers pending edits.

## Which parts can be reused

A BLE project that implements a new device profile can depend on `:ble` and `:ble-android` without importing Ember behavior. A non-Bluetooth client can take `:pipeline` alone. The shared drink controller assumes a single UI dispatcher for mutations. The Android host owns the permissions, lifecycle and connection picker. The second emulator in this diagram is a test tool.

## Updating the map

The [Archify input](still.archify.json) pins the implementation revision. After changing the code, update the revision and source ranges together, then regenerate and check the map. Keep the generated HTML, both theme previews and the [Archify notice](ARCHIFY-LICENSE.txt) together. The notice applies to the embedded viewer.
