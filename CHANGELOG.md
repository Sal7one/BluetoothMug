# Changelog

## [0.1.0](https://github.com/Sal7one/BluetoothMug/releases/tag/v0.1.0) · 2026-12-28

First Android release of Still. Android 9 and later. Package `dev.sal7one.still`, version code 1.

### Drink controls

- Explore a simulated mug or select a nearby device through Android Bluetooth.
- Switch between saved mugs, give them local names and view a temperature chart. The phone keeps up to 12 mugs with 120 readings each. Clear readings or forget an individual mug.
- See the current reading and battery, adjust a target with the ruler or presets, switch heat off and change the light on supported devices.
- Switch between sunrise and aurora scenes. Select a charcoal or porcelain finish and toggle ambient motion.
- Use a phone, cover screen, book or tabletop layout. Open Pipeline to inspect recent operations and timings.

### For developers

- Reuse the standalone Kotlin Multiplatform queue or the device-independent BLE session. A single operation can hold its slot through a write and readback.
- Exercise Android GATT with a separate test peripheral, inspect the [architecture](docs/architecture/) and run the [checks](docs/verification.md).
- Build an optimized release with R8. Debug builds use a separate application ID. Project and dependency licenses are available from the mug settings.

### Known limits

The signed APK was tested against two virtual GATT servers on Android 15. Physical Ember firmware, vendor provisioning and physical foldables remain unverified. Targets support off or 49–62.5 °C. A mug already set above that range may fail setup. Apple targets have shared libraries only.
