# Working in Still

Start with the [module map](README.md#use-the-modules-separately). Use JDK 17 and Android SDK 36. See [verification](docs/verification.md) for emulator setup.

## Boundaries

- Keep the scheduler independent of Android, Bluetooth, device models and UI. One session owns one lane. A platform adapter supplies callbacks, never a second operation queue.
- Put Android Bluetooth API differences in ble-android. Match callbacks against the connection and full attribute identity. Route unsolicited notifications separately. A missing acknowledgement ends the session. Do not automatically replay a write.
- Keep Ember identifiers, byte handling, and model-specific behavior in mug. Internal temperatures are integer hundredths of °C. Format for display only in the UI. Optional controls require discovered capabilities.
- The Android app owns permission prompts and user choices. Scanning starts by explicit action. Keep simulator traffic isolated from real devices. Never log addresses, pairing information, raw payloads or device keys in the app or libraries. The independent emulator fixture displays its own synthetic test values.
- Match saved devices by peer ID. Keep names and bounded history in the Android host. Never persist demo data, unconfirmed edits or callbacks from old sessions. Check switching with identical display names and a cold restart. Keep history excluded from backup and device transfer.
- Keep local clones under the ignored references directory. The project must build without that directory. Do not commit local SDK paths, signing keys, raw logs or build outputs.

## Verify changes

Run the smallest relevant test task during development. Run `./scripts/check` for integration and add `--apple` for shared code on a configured Mac. For BLE work, exercise disconnect, cancellation, negative acknowledgements, timeout and a fresh session. For layout work, inspect phone, cover, book and tabletop in both themes. Capture screenshots without device identifiers. Label demo, virtual radio and physical hardware results separately.
