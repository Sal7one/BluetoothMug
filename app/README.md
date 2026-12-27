# Still for Android

[Watch the Android screen recording](../docs/images/walkthrough.mp4) from a phone emulator connected to our [virtual mug](../test-peripheral/). The recording shows the switch to night, two temperature changes, the light and finish controls, the queue history and two saved mugs. The reading comes from a fixed test value.

<p align="center">
  <img src="../docs/images/cover.png" width="26%" alt="Still on a folded cover display">
  <img src="../docs/images/unfolded.png" width="67%" alt="Unfolded view with the controls in their own pane">
</p>

## Where to change things

| Task | Start here |
| --- | --- |
| Theme, units, bottom sheets and foreground collection | [MainActivity](src/main/kotlin/dev/sal7one/still/MainActivity.kt) |
| Screen sizes and Jetpack folding features | [AdaptiveMug](src/main/kotlin/dev/sal7one/still/AdaptiveMug.kt) |
| Landscape, mug and steam | [Scene](src/main/kotlin/dev/sal7one/still/Scene.kt) and [Ceramic](src/main/kotlin/dev/sal7one/still/Ceramic.kt) |
| Ruler, presets and heat toggle | [Controls](src/main/kotlin/dev/sal7one/still/Controls.kt) |
| Permission and connection UI | [DevicePicker](src/main/kotlin/dev/sal7one/still/DevicePicker.kt) |
| Scan results, connection attempts and device switching | [StillModel](src/main/kotlin/dev/sal7one/still/StillModel.kt) |
| Local names and bounded history | [MugHistory](src/main/kotlin/dev/sal7one/still/MugHistory.kt) and [MugHistoryView](src/main/kotlin/dev/sal7one/still/MugHistoryView.kt) |
| Readback, telemetry and pending changes | [Shared DrinkSession](../mug/src/commonMain/kotlin/dev/sal7one/mug/DrinkSession.kt) |

The activity collects one immutable drink snapshot for its current session. Stopping the activity cancels observation. The view model retains the connection across rotation and closes the old session on a switch. Loss returns to a new demo session. A user can explicitly reconnect. Theme, finish, motion and units use saved UI state. A new launch defaults to the daylight demo.

**My mugs** merges paired devices and advertisements by Android peer ID. A fresh scan takes precedence over a cached bond. A saved mug whose ID is missing needs a new scan. Names are local labels, up to 24 characters. The app keeps the most recent 120 readings for each of 12 mugs. The graph spaces observations evenly. Read [privacy and deletion](../docs/privacy.md) before changing storage.

Use `./gradlew :app:assembleDebug` and follow [the verification guide](../docs/verification.md).
