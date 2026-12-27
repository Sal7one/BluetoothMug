# Verifying Still

## Build and automated tests

Use JDK 17, Android SDK 36 and the checked-in Gradle wrapper. Run `./scripts/check` for the JVM and Android unit tests, debug APKs and Android lint. On an Apple Silicon Mac with Xcode, use `./scripts/check --apple` to run shared tests on macOS and compile the shared libraries for iOS device and simulator. The native runs repeat shared tests across platforms.

| Layer | What it verifies |
| --- | --- |
| Pipeline | Ordering, bounded admission, keyed replacement, starvation protection, cancellation, timeout and concurrent callers |
| BLE session | Independent links, owned buffers, subscription, notification lifetime, write plus readback and teardown |
| Android callback tests | Matching operation, instances and descriptor, mismatched replies, negative statuses and disconnect races |
| Mug and drink controller | Protocol fixtures, alternate services, failure during setup, debouncing, reconciliation, no automatic write replay and demo isolation |
| Android application | Filtering advertisements and labeling known models |

## Two Android emulators

Use two running Android 15 emulators on the same host with shared virtual Bluetooth enabled. Run `adb devices` and replace the example serials. Use AVDs reserved for this test. Grant the fixture its permissions at install time. The client requests them through its normal UI.

```sh
CLIENT=emulator-5574
SERVER=emulator-5576
./gradlew :app:assembleDebug :test-peripheral:assembleDebug

adb -s "$SERVER" install -r -g test-peripheral/build/outputs/apk/debug/test-peripheral-debug.apk
adb -s "$SERVER" shell am start -W -n dev.sal7one.fixture/.Peripheral
adb -s "$CLIENT" install -r app/build/outputs/apk/debug/app-debug.apk
adb -s "$CLIENT" shell am start -W -n dev.sal7one.still/.MainActivity
```

1. Wait for **Advertising test service**. In Still, tap **Demo** and scan. Allow Nearby devices, select **Still test mug** and confirm any Android pairing prompts on both emulators.
2. Expect **Connected**, 52 °C, 72% and an active subscription. After a server restart the first attempt sometimes disconnects during setup. A new selection starts a fresh session. Do not proceed to controls until connected.
3. Select Tea. Tap **Push 56°C** on the server. Confirm Still reads 56 °C and keeps its target. Then switch heat off and select Lilac.
4. The fixture displays unsigned decimal bytes. In this run, 61 °C produced `212, 23`, heat off produced `0, 0`, and Lilac produced `177, 151, 252, 255`. Check the readback and timings in Pipeline.
5. Run `adb -s "$SERVER" shell am force-stop dev.sal7one.fixture`. Verify the loss dialog, then return to Demo or reopen the fixture and reconnect. Prior demo edits must never appear on the new link.

<p align="center">
  <img src="images/picker.png" width="23%" alt="Android device picker">
  <img src="images/scanning.png" width="23%" alt="Nearby virtual test mug">
  <img src="images/connected.png" width="23%" alt="Initial reads completed">
  <img src="images/pipeline.png" width="23%" alt="Live pipeline with execution times">
</p>
<p align="center">
  <img src="images/light.png" width="31%" alt="Client at 56 degrees with heating off and Lilac selected">
  <img src="images/peripheral.png" width="31%" alt="Independent server showing subscription, push and actual received bytes">
  <img src="images/loss.png" width="31%" alt="Connection loss after the server stopped">
</p>

The emulator run exercises Android BLE through a virtual radio. It cannot verify a physical Ember mug, actual heating, vendor firmware, radio range or provisioning. Demo exercises only the in-process link.

## Screen captures

The [walkthrough](images/walkthrough.mp4) and PNGs come from running Android builds during development. Capture with `adb -s "$CLIENT" exec-out screencap -p > screen.png`. Keep pairing codes and device addresses out of images.

The phone used a 720 × 1560 display. The Pixel Fold AVD used a 2208 × 1840 inner display. Cover, two-pane, book and tabletop layouts were checked with virtual postures. The AVD initially omitted folding bounds, so a centered fold was supplied through the emulator's display features setting for the hinge checks. Physical foldables remain unverified.
