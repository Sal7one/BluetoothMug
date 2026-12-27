# Shipping Still for Android

Releases use a single APK for arm64-v8a, armeabi-v7a, x86 and x86_64. The production ID is `dev.sal7one.still`. The debug ID ends with `.debug`. Android 9 (API 28) is the minimum. The independent test peripheral stays out of the release.

## Verify a download

Download the APK and the matching checksum file from the [release page](https://github.com/Sal7one/BluetoothMug/releases). In the download directory, use Android SDK Build Tools to verify the signer as well as the file hash.

```sh
shasum -a 256 -c Still-0.1.0.apk.sha256
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --verbose --print-certs Still-0.1.0.apk
```

The certificate SHA-256 fingerprint for Still releases is

```text
dc7219c6865cb36f3a6ce2365ac9669cf51686567a82adec177da42048524e42
```

A file hash changes on each release. The fingerprint identifies the signing certificate. A development build or fork has its own signer. If Android reports a conflict with a pre-release debug installation using the original package name, check its source first. Removing an old installation clears its local data.

## Build a release candidate

1. Increase the version code and set the version name in [app/build.gradle.kts](../app/build.gradle.kts). Update [the changelog](../CHANGELOG.md) and any version-specific download links. Use a clean checkout and JDK 17 with SDK 36.
2. Run the tests, build both development apps and check the optimized application.

```sh
./scripts/check
./gradlew :app:assembleRelease :app:lintRelease :ble-android:lintRelease
```

Use `./scripts/check --apple` on an Apple Silicon Mac with Xcode for native tests and iOS compilation. The CI job uses no signing secrets. R8 optimizes the production build and removes unused resources. The unsigned APK is in `app/build/outputs/apk/release/`.

## Sign locally

Use the original release keystore for updates. Store it outside the repository and maintain a separate encrypted backup with recovery information. Forks should use their own application ID and signing key. Never commit passwords, signing files or the R8 mapping.

The [signing script](../scripts/sign-release) expects a PKCS12 or JKS keystore whose key and store passwords are the same. Supply the password on standard input from a password manager or use the interactive prompt. Set `ANDROID_HOME` and, if necessary, `BUILD_TOOLS_VERSION` (default `36.0.0`).

```sh
./scripts/sign-release /absolute/path/to/release.p12 release-alias
```

The script checks the manifest, embedded license and alignment, signs the APK, verifies the certificate and writes a matching checksum into `build/release/v<version>/`. Compare the signer fingerprint with the one above. Archive `app/build/outputs/mapping/release/mapping.txt` privately with the matching version, commit and APK digest for crash diagnosis.

## Publish on GitHub

- Test the exact signed APK using [the emulator procedures](verification.md). Check cold launch, permissions, discovery, readback, link loss, the license viewer and phone and foldable layouts. Record physical results separately.
- Verify CI, commit the release documentation and tag the tested commit. Push the annotated tag. Create a draft GitHub release with the APK, checksum and license. Use the matching changelog entry and describe unverified hardware.
- Download the draft assets and compare them with the signed originals. Publish the release, then verify the tag, download links and checksum. Never replace an already published APK with different bytes at the same version.
