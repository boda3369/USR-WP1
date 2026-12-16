# USR-WP1

An unofficial Android app for controlling a USR-WP1 smart socket locally over Wi-Fi. The app discovers the socket and shows its relay state on a single ON/OFF button.

## Install

Download the APK from the [latest GitHub release](https://github.com/boda3369/USR-WP1/releases/latest/download/USR-WP1.apk) and open it on your Android device. If Android asks, allow your browser or file manager to install unknown apps, then confirm the installation. This APK is distributed outside Google Play; install it only if you trust this project.

The direct download requires a published GitHub release containing the asset `USR-WP1.apk`. For release notes or older versions, see [all releases](https://github.com/boda3369/USR-WP1/releases).

## Features

- Automatically discovers the socket when the app opens.
- Pull down to refresh the current relay state.
- Tap **Connected** to view the socket IP address, control port, and local password.
- Asks for confirmation before turning the socket on.
- Does not use the LonHand cloud service or configure Wi-Fi.

Keep the phone and socket on the same Wi-Fi network. If the socket is not found, check that the router allows local broadcast traffic and try again.

## Password and network privacy

This build uses the device's default local password, `admin`. The password is included in the app and is shown in the connection details dialog. This version does not let you enter a different password. The WP1 protocol sends the password over the local network without transport encryption, so use the app only on a trusted Wi-Fi network.

## Build and test

Requirements: JDK 17 and Android SDK Platform 35. The Gradle wrapper downloads Gradle 8.9 on first use.

On Windows:

```text
gradlew.bat testDebugUnitTest copyReleaseApk
```

On macOS or Linux:

```text
./gradlew testDebugUnitTest copyReleaseApk
```

The release APK is written to `release/USR-WP1.apk` and signed with the machine-local Android debug key so it can be installed for testing. This signing key is not suitable for official distribution or updates to an app signed with another key. Before publishing a release, configure a private release key; never commit signing keys or their passwords to the repository.

## Safety

The app is not a thermostat or an over-temperature safety device. Use only a socket and heater rated for the load; do not rely on Wi-Fi as the sole means of supervising or switching off a heater.

This is an unofficial community project and is not affiliated with USR IOT or LonHand.
