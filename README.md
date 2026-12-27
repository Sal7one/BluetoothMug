# Still

An Android companion for Ember mugs. Set a temperature, change the light and keep a separate history for each mug. The app runs on a reusable [Kotlin Multiplatform queue](pipeline/) and [Bluetooth LE session](ble/).

**[Download Still 0.1.0 for Android](https://github.com/Sal7one/BluetoothMug/releases/download/v0.1.0/Still-0.1.0.apk)** · [SHA-256](https://github.com/Sal7one/BluetoothMug/releases/download/v0.1.0/Still-0.1.0.apk.sha256) · [Verify the signature](docs/releasing.md#verify-a-download) · [Release notes](CHANGELOG.md)

<p align="center">
  <img src="docs/images/dawn.png" width="31%" alt="Daylight scene with the coffee preset and a 52 °C live reading">
  <img src="docs/images/porcelain.png" width="31%" alt="Porcelain mug under the aurora with Tea set to 61 °C">
  <img src="docs/images/pipeline.png" width="31%" alt="Android BLE operation timings including a confirmed target change">
</p>

[Watch the Android recording](docs/images/walkthrough.mp4) · [Explore the architecture](docs/architecture/) · [Reproduce the Bluetooth test](docs/verification.md#two-android-emulators)

**Tested on Android 15 emulators.** These are app screenshots. Live sessions here use Android Bluetooth and a separate [virtual mug](test-peripheral/). Physical Ember hardware, firmware compatibility and vendor provisioning remain unverified. The supported targets are off or 49–62.5 °C. A higher existing target can prevent setup.

## Try it

Install the signed APK on Android 9 or later. Still starts in **Demo**. Explore without granting Bluetooth permission. Drag the ruler or choose a preset. The large number shows the current temperature and the ruler shows the target. Tap the mug for light, finish, motion and licenses. The moon and sun change the scenery.

1. **Connect a mug.** Disconnect other apps, put the mug in pairing mode, tap the Bluetooth badge and allow scanning. Select the mug and confirm Android pairing. Each scan lasts up to 15 seconds.
2. **Check Live.** Still waits for discovery and initial readings. The °C/°F switch changes the display. Target and light changes use acknowledged writes and readback. Open **Pipeline** to see timings. The burst demonstration is available in Demo only.
3. **Change mugs.** Tap the badge to open **My mugs**. Select a saved mug or scan for a new one. A switch closes the current connection. Each new session starts with fresh readings. Pending edits stay with their original session.
4. **Disconnect.** Choose **Disconnect and return to demo**. After a dropped connection, you can start a fresh session with **Reconnect**.

### One history per mug

<p align="center">
  <img src="docs/images/mugs.png" width="30%" alt="Desk connected at 52 °C with Kitchen available at 56 °C">
  <img src="docs/images/history.png" width="30%" alt="Kitchen temperature chart, confirmed targets and battery history">
  <img src="docs/images/night.png" width="30%" alt="Charcoal demo mug in the night theme">
</p>

Still remembers the 12 most recently connected mugs and up to 120 readings per mug on this phone. Choose **History** to rename a mug, check its chart, clear readings or forget the mug. Local names help distinguish mugs with the same Bluetooth name. Forgetting a mug leaves Android pairing intact. [Privacy and permissions](docs/privacy.md).

## On a foldable

<p align="center">
  <img src="docs/images/book.png" width="55%" alt="Pixel Fold in book posture with controls and simulated activity beside the mug">
  <img src="docs/images/tabletop.png" width="38%" alt="Pixel Fold tabletop with the mug above the hinge and controls below">
</p>

The app uses WindowManager folding features and available space. A horizontal hinge separates the landscape from the controls. Book posture keeps one pane on each side. Tall control panels include recent operation timings. See the [capture and test notes](docs/verification.md).

## Use the modules separately

| Module | Purpose | Targets |
| --- | --- | --- |
| [pipeline](pipeline/) | Single-flight typed operations, bounded backlog, priority fairness, keyed replacement, cancellation and timeouts | Kotlin Multiplatform |
| [ble](ble/) | Connected BLE session, capability checks, reads, acknowledged writes, subscriptions and readback | Kotlin Multiplatform |
| [ble-android](ble-android/) | Scanning, optional bonding, discovery, GATT callbacks and teardown | Android |
| [mug](mug/) | Ember UUIDs, advertisement and payload parsing, push events, drink state and simulated device | Kotlin Multiplatform |
| [app](app/) | Compose, saved mugs, history, connection lifecycle and pipeline inspector | Android |
| [test-peripheral](test-peripheral/) | Standalone emulator GATT server with independent protocol fixtures | Android test tool |

[Follow a temperature change from Compose to the Android GATT callback](docs/architecture/). The [interactive HTML](docs/architecture/still.html) includes guided paths and source links. Download the raw file to run it locally.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/architecture/dark.png">
  <img src="docs/architecture/light.png" alt="Still architecture and shared Kotlin boundaries">
</picture>

Shared modules compile for JVM, macOS Arm64, iOS Arm64 and iOS Simulator Arm64. Android uses their JVM artifacts. An Apple radio adapter and Apple UI are future work.

### A queue without Bluetooth

```kotlin
val lane = Pipeline(connectionScope, capacity = 32, burstLimit = 3)

suspend fun refresh() = lane.execute("Read state", Priority.Background) {
    device.readState()
}

suspend fun setBrightness(value: Int) = lane.execute("Set brightness", key = "light") {
    device.writeAndAwaitAcknowledgement(value)
}
```

The worker owns the active operation. If the caller goes away, the next operation still waits for acknowledgement. A newer request with the same key replaces only waiting work. A timeout closes the lane. Use a fresh connection after a missing acknowledgement. [API details and a complete example](pipeline/README.md).

## Build from source

Use JDK 17, Android SDK 36 and the included Gradle wrapper. Set `ANDROID_HOME` or put `sdk.dir` in the ignored `local.properties`. The debug app can coexist with the release.

```sh
./gradlew :app:installDebug
./scripts/check
```

On Apple Silicon with Xcode, `./scripts/check --apple` adds native tests and iOS compilation. See [Contributing](CONTRIBUTING.md), [module boundaries](AGENTS.md), [verification](docs/verification.md), [release builds](docs/releasing.md) and [the roadmap](docs/roadmap.md).

## License and credits

Still is source-available under [MIT + No Capture 1.1](LICENSE). Read its exclusions and redistribution terms before reuse. Third-party components retain their own licenses. See the [artwork and font credits](docs/design.md) and [Archify viewer notice](docs/architecture/ARCHIFY-LICENSE.txt).

Still is an independent project with no affiliation to Ember Technologies.
