# Still test peripheral

This Android application provides a GATT server for a second emulator on API 33 or later. It has no dependency on the client or its Kotlin libraries. [Peripheral.kt](src/main/kotlin/dev/sal7one/fixture/Peripheral.kt) defines independent bytes for the service, its readable characteristics and push events. See [setup and paired checks](../docs/verification.md#two-android-emulators).

| Action | Expected result |
| --- | --- |
| Start the fixture | A connectable advertisement with the primary service UUID and a synthetic marker |
| Open a session | 52 °C current, 57 °C target, 72% battery, mint light and heating status |
| Enable notifications | The server records the subscription to the push characteristic |
| Tap Push 56°C | The server changes the temperature and sends event 5. The client reads the value again |
| Write a target | The server stores two bytes, acknowledges the write and sends event 4 |
| Write a light color | The server stores four bytes and acknowledges the write |

The server supports a single subscriber and shows unsigned decimal bytes for its synthetic writes. It has no thermal model, firmware, entitlement checks or hardware controls. Force-stop it to check link loss and restart the activity to restore initial values. Keep it on an isolated emulator and out of production builds.
