# Contributing to Still

Read the [project license](LICENSE) before contributing. Still uses MITNC 1.1. Only submit work you are entitled to distribute under those terms. Keep any third-party attribution intact.

## Report a device problem

Include the app version, Android version, phone model, mug model and firmware if known. State whether you used Demo, a virtual GATT server or physical hardware. Describe the action, expected result and what happened. Include the operation name and outcome shown in Pipeline when useful.

Remove Bluetooth addresses, serial numbers, account information, pairing codes and keys. Do not upload raw Bluetooth logs or private credentials to an issue. For a suspected vulnerability, use GitHub's private vulnerability reporting if available.

## Make a change

1. Follow [the setup guide](README.md#build-from-source) and check [the module boundaries](AGENTS.md).
2. Keep a change focused. Add regression tests for protocol, scheduling and lifecycle behavior. Use synthetic payloads.
3. Run the relevant Gradle task, then `./scripts/check`. See [verification](docs/verification.md) for the emulator procedure and Apple checks.
4. In the pull request, describe what changed, the devices or doubles used, and any remaining limitations. Include both themes for UI changes.

Release signing is a maintainer task. A debug build or an unsigned optimized build is sufficient for a pull request.
