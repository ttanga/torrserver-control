# TorrServer Control

A small Android app for managing TorrServer locally on a rooted Pixel device.

## Current status

The repository contains the initial Android project and a diagnostic screen that checks whether Magisk `su` is available and whether a process named `TorrServer` is running.

Start/stop/restart and Magisk boot integration are intentionally not implemented yet. We will add them after confirming the exact command line and process behavior on the target Pixel. The existing TorrServer binary and data directory must remain untouched during this stage.

## Requirements

- JDK 17
- Android SDK with Android 35 platform and Build Tools 36.0.0 (or compatible newer versions)
- Android Platform Tools / ADB
- Gradle 8.9

Android Studio is not required.

## Local development on macOS

From the repository root, generate the Gradle Wrapper once:

```bash
gradle wrapper --gradle-version 8.9
```

Commit the generated `gradlew`, `gradlew.bat`, and `gradle/wrapper/` files. Then build and install the debug APK:

```bash
./gradlew assembleDebug
adb devices -l
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The debug application ID is `com.ttanga.torrservercontrol.debug`.

## GitHub Actions

- Every push to `main` builds a release APK and stores it as a 30-day workflow artifact.
- Run manually from **Actions → Android APK → Run workflow** to build an APK artifact.
- Push a version tag such as `v0.1.0` to build the APK and publish a GitHub Release:

```bash
git tag v0.1.0
git push origin v0.1.0
```

The release APK is currently signed with the CI debug signing key so it can be installed for initial testing. This is temporary: the CI debug key is not persistent across runners, so APKs from separate workflow runs may not be installable as in-place updates. Before using GitHub Releases for routine upgrades, configure a persistent private release keystore via GitHub Actions secrets. Never commit a keystore or its passwords.

## Planned first milestone

1. Confirm root access from the app.
2. Implement safe process detection and status reporting.
3. Add start/stop/restart through one root-owned control script.
4. Install and verify Magisk `service.d` boot integration.
