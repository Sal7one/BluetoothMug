# Privacy and permissions

Still 0.1.0 runs on the device. The release APK has no Internet permission. It does not contain an account system, analytics service, advertising SDK or remote crash reporting.

| Access | Purpose |
| --- | --- |
| Nearby devices on Android 12 and later | Scan for nearby BLE advertisements and communicate with the device you select |
| Fine location on Android 9–11 | Required by the older scan path. Still does not request GPS coordinates |
| Bluetooth and Bluetooth admin on Android 9–11 | Discover and connect to BLE devices |

You can use Demo without granting Bluetooth access. A scan lasts up to 15 seconds. The app processes names, Bluetooth identifiers, signal strength, services and manufacturer bytes in memory to identify and deduplicate nearby devices. Android manages bonding and may retain the pairing after you disconnect. Use the system Bluetooth settings to forget a device.

## What stays on this phone

After a successful connection and initial readings, Still saves the Bluetooth identifier, local display name and last connection time for the 12 most recently connected mugs. Connecting a thirteenth removes the least recently connected mug and its readings. Scanning alone creates no saved mug. The app stores these records in private Android preferences with backup disabled.

Each mug keeps up to 120 readings, newest first. A reading contains a timestamp, current temperature, confirmed target or heat off, and battery percentage. Still records a fresh reading on connection, then records changes to the target, battery percentage or current temperature by at least 0.1 °C. Demo is excluded. Recent queue outcomes stay in memory. Android may retain UI preferences in activity state.

Polling stops when the app leaves the foreground. The connection can stay open while Android retains the view model. Tap **Live** and disconnect to end it. A fresh launch starts in Demo.

## Manage or delete records

Open **My mugs → History** for the device. **Rename** changes the name on this phone only. **Clear readings** keeps the mug and its name. While connected, new readings can start a fresh history. **Forget mug** removes its history and name and disconnects it if active. It can appear again in a scan or as a paired device. Remove the Android pairing separately in system Bluetooth settings. Clearing Still’s app storage removes all local records.

The separate [test peripheral](../test-peripheral/) displays synthetic writes and requires advertising permission. It is not bundled with the Still release APK.
