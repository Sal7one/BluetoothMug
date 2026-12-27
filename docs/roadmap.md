# Architecture and release decisions

Still has two entry points for library users. Choose [Pipeline](../pipeline/) for a resource that must handle one request at a time. Choose [BleSession](../ble/) for an already discovered BLE device. The Android adapter implements platform I/O. The mug profile and its optional drink controller sit above the same session.

For a second device profile, start with an attribute and a read in [the battery example](../ble/README.md#read-a-standard-battery-characteristic). Keep a separate session for each connection. A display, profile or platform callback must never start an independent operation queue on that connection.

## What the source comparisons changed

| Source | Decision in Still |
| --- | --- |
| [opensourcechirpy](https://github.com/Sal7one/opensourcechirpy/tree/ca29d76) | Main Android reference. Give user commands priority over telemetry, bound bursts, and wait for acknowledgement. Match the operation and attribute instances within a connection. |
| [EmberMugCompose](https://github.com/Sal7one/EmberMugCompose/tree/64d7cd4) and [Amber](https://github.com/Sal7one/Amber/tree/784d1b8) | Keep wire conversion separate from formatting. Retain a small interface between the profile and the platform. |
| [Nordic Android BLE Library](https://github.com/nordicsemi/Android-BLE-Library) and [Kable](https://github.com/JuulLabs/kable) | Serialize requests through completion. Tie jobs to a connection lifetime. A new connection gets its own callback owner. |
| [Emberio protocol](https://github.com/aleminopuy/emberio/blob/5239a1c/android/app/src/main/java/app/emberio/ember/EmberProtocol.kt) | Try service suffixes 3622, 3621 and 21a1. Bind to one service with readable current and target temperature. Verify capabilities before exposing controls. |
| [python-ember-mug battery model](https://github.com/sopelj/python-ember-mug/blob/676361e/ember_mug/data.py) and [battery field notes](https://github.com/orlopau/ember-mug/blob/8a62bd5/docs/battery.md) | Decode the optional battery temperature independently from drink temperature. Continue accepting short battery replies. |
| [mugctl](https://github.com/zopieux/mugctl/blob/2d14edc/src/Ember.ts) | Cross-check field IDs, little-endian values and light channels. Keep liquid level in raw units until the device model is known. |

There is a real disagreement over maximum temperature. [Chirpy](https://github.com/Sal7one/opensourcechirpy/blob/ca29d76/ember-android/src/main/java/com/sal7one/testingbleandclassic/data/manager/ble/ember_conn/config/EmberConnectionConfig.kt) uses 62.5 °C. [Emberio](https://github.com/aleminopuy/emberio/blob/5239a1c/android/app/src/main/java/app/emberio/ember/EmberProtocol.kt) and [python-ember-mug](https://github.com/sopelj/python-ember-mug/blob/676361e/ember_mug/consts.py) allow 63 °C. The current profile accepts off or 49–62.5 °C for targets, including readback. A mug already set to 63 °C can therefore fail setup. Verify model-specific limits on hardware before widening the range. Current readings have no such restriction.

## After 0.1.0

The Android release includes a signed APK, emulator checks, CI and an [MITNC 1.1 license](../LICENSE). It keeps one active connection and remembers recent mugs locally. The next checks concern physical devices and publishing the shared modules as standalone libraries.

1. **Verify physical devices.** Check a Mug 2 first. Confirm advertisement, bonding, discovery, telemetry, push, target, heat off, light and reconnect. Repeat against the Travel Mug services before claiming support. There is no key provisioning or firmware update path.
2. **Exercise failure paths.** Cover sleep, revoked permissions, disabled radio, repeated services and vendor-specific pairing on physical phones. The Android callback API has no unique request ID for two identical operations. Timeout invalidates the session. A duplicate for an identical later operation on the same active link remains ambiguous.
3. **Test a second profile.** Run two unrelated devices concurrently. Test queue pressure, lifecycle and throughput on both. Introduce a CoreBluetooth adapter and an Apple host if shipping on iOS.
4. **Check accessibility and library compatibility.** Verify TalkBack, large text, RTL and physical hinges. Choose library coordinates and a compatibility policy, maintain a tested device matrix and add binary API validation before publishing libraries.

All reference clones live in ignored local directories. Builds and tests run without those clones.
