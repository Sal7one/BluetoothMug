# Still

Still is an Android companion for Ember mugs and a working example of a reusable Kotlin Multiplatform BLE session. Set a drink temperature, change the mug light, and inspect the requests behind each interaction.

<p align="center">
  <img src="docs/images/night.png" width="30%" alt="Night scene and coffee preset in demo mode">
  <img src="docs/images/dawn.png" width="30%" alt="Still connected over Android BLE to a test mug at 52 degrees">
  <img src="docs/images/pipeline.png" width="30%" alt="Live BLE request durations and outcomes">
</p>

[Explore the architecture](docs/architecture/) · [Watch the 19-second Android recording](docs/images/walkthrough.mp4) · [Reproduce the BLE test](docs/verification.md#two-android-emulators)

**Development status** — Android BLE works between two Android 15 emulators. One runs Still, the other runs our [GATT test peripheral](test-peripheral/). All screenshots are app captures. A “Live” badge here means a Bluetooth session with the test peripheral. Physical Ember hardware and firmware compatibility remain unverified.

## Try it

Build with JDK 17 and Android SDK 36. Set `ANDROID_HOME` or set `sdk.dir` in the ignored `local.properties` file. Run on Android 9 or newer.

```sh
./gradlew :app:assembleDebug
./gradlew :app:installDebug
```

1. **Explore without a mug.** The app starts in Demo. Drag the ruler or choose a preset, tap the mug for its light and finish, and switch the scenery with the moon or sun. In Pipeline, run a burst to see waiting writes collapse into one.
2. **Connect.** Tap the Bluetooth badge next to Ember Mug. Put your mug in pairing mode, allow scanning, select the device and confirm Android’s pairing dialog. If another app is connected, disconnect it first. Scanning is limited to 15 seconds per attempt.
3. **Check the readings.** The app waits for service discovery and initial reads before showing Live. The °C/°F switch only changes the display. Target and LED changes send acknowledged writes followed by readback. No demo commands carry over. The burst tool is disabled on live devices.
4. **Disconnect.** Tap Live to return to Demo. A lost connection closes the session and shows a reconnect option. Reconnect starts a new session.

## On a foldable

<p align="center">
  <img src="docs/images/book.png" width="55%" alt="Pixel Fold in book posture with controls and live traffic beside the mug">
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
| [app](app/) | Compose, connection picker, lifecycle and pipeline inspector | Android |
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

## Development

Run `./scripts/check` for Android builds, tests and lint. On Apple Silicon with Xcode, `./scripts/check --apple` adds native tests and iOS compilation. See [AGENTS.md](AGENTS.md) for module boundaries and [the roadmap](docs/roadmap.md) for design decisions and source comparisons.

Still is an independent project with no affiliation to Ember Technologies. The repository is private, and a project license has yet to be chosen. [Asset credits](docs/design.md).
