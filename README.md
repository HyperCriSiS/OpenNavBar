# OpenNavBar

Open source alternative navigation bar for Android.

## Features

- Auto-hide
- Custom images
- Custom long-press actions
- Custom width, height and colors
- Low resource and storage usage

## Requirements

- **Android 8.0**
- **4 MB storage**

> Is it possible to install this app on `Android 7.0`.
> Although overlays work, the Settings UI is **extremely buggy**.

> Monet theming is supported on Android 12 and above.

> The `Open Apps Menu` action requires Android 11 or higher.

# Build

<details>

## Prerequisites

- **Java Development Kit (JDK):** Version 17
- **Android SDK:** API Level 35
- **Gradle:** (Included via `./gradlew` wrapper)


## 1. Generate a Signing Key

Before you can create a production build, you need a Keystore file (`.jks`). Run the following command in your terminal to generate one:

<details>

```bash
keytool -genkey -v -keystore app/my-release-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias zariep

```

> [!IMPORTANT]  
> This command will prompt you for a password. Set a password and keep note of the **Alias** you choose.  

> The file `my-release-key.jks` will be created inside the `app/` directory.

## 2. Configure Secrets (`local.properties`)

To keep your passwords out of version control, place your secrets in the `local.properties` file. Create a file named `local.properties` in the **root directory** of the project and add the following lines:

```properties
RELEASE_STORE_PASSWORD=111111
RELEASE_KEY_PASSWORD=111111
RELEASE_KEY_ALIAS=zariep
```
> Replace `111111` with your password and `zariep` with your alias

> `local.properties` and `*.jks` are excluded from version control by default

</details>

## 3. Build the Program

### Debug Build (For Development)

> This target doesn't actually require any of the steps described above.

To build an APK for testing on your own device:

```bash
./gradlew assembleDebug
```

**Output:** `app/build/outputs/apk/debug/app-debug.apk`

### Production Release Build (Stripped & Signed)

> This target **requires** the steps described above.

To generate the final, optimized, and signed production APK:

```bash
./gradlew assembleRelease
```

**Output:** `app/build/outputs/apk/release/app-release.apk`

</details>