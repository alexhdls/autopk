# AutoPK Mobile App

Android companion app for **AutoPK** with a **Jetpack Compose** dashboard. In the current BLE-testing branch, the app connects to an **ESP32** running **NimBLE** and displays **live telemetry** (battery %, wheel speed, ride timer) over **Bluetooth Low Energy (BLE)**.

**Security note:** This is a **development / demo** setup. There is **no pairing, bonding, or app-level authentication**. Anyone in radio range could potentially connect to an unmodified peripheral—do not rely on this for sensitive data.

---

## Repository layout

| Path | Purpose |
|------|---------|
| [`app/`](app/) | Android application module (Kotlin, Compose) |
| [`releases/`](releases/) | Versioned **dev APK** output (`AutoPK-dev-<versionName>.apk`); see [`releases/README.md`](releases/README.md) |
| [`ESP32_BLE_Code/BLE_ESP32/BLE_ESP32.ino`](ESP32_BLE_Code/BLE_ESP32/BLE_ESP32.ino) | Reference ESP32 firmware (Arduino + NimBLE) |
| Gradle files at repo root | Build configuration (`settings.gradle.kts`, `build.gradle.kts`, `gradle/`) |

Main BLE logic on Android: [`app/src/main/java/com/example/autopkmobileapp/BleTelemetryClient.kt`](app/src/main/java/com/example/autopkmobileapp/BleTelemetryClient.kt).

---

## Dev APK and `main` branch

**Teammates** can install a **debug APK** from **`main`** when you publish it under [`releases/`](releases/). **Firmware** on `main` should stay in sync via [`ESP32_BLE_Code/BLE_ESP32/BLE_ESP32.ino`](ESP32_BLE_Code/BLE_ESP32/BLE_ESP32.ino).

### Build a versioned APK (maintainer)

1. In [`app/build.gradle.kts`](app/build.gradle.kts), bump **`versionCode`** (integer, must increase for each install over the previous build) and **`versionName`** (string, e.g. `1.2.0`).
2. From the **repository root**:

```bash
./gradlew packageDevApk
```

3. Find **`releases/AutoPK-dev-<versionName>.apk`** (example: `AutoPK-dev-1.1.0.apk`).

On **development branches**, `releases/*.apk` is **gitignored** so APKs are not committed accidentally. Use **`git add -f releases/AutoPK-dev-*.apk`** when you intentionally commit an APK to **`main`**.

### Update `main` with APK + firmware (repeatable)

Before the first run, confirm what **`origin/main`** contains (same layout as this repo vs. a minimal tree):

```bash
git fetch origin
git log origin/main -1 --stat
```

If **`main`** already has the **full project** (typical), add the new APK and refreshed `.ino` **without** deleting the rest of the tree (**approach A**). If you later want **`main`** to contain **only** `releases/` + firmware + a short README, that is a separate **history/default-branch** change—coordinate with the team first.

**Workflow:**

1. On your dev branch: commit and push app/source changes as usual (APK stays ignored).
2. `git fetch origin` then `git checkout main` and `git pull origin main`.
3. Copy **`releases/AutoPK-dev-<versionName>.apk`** and **`ESP32_BLE_Code/BLE_ESP32/BLE_ESP32.ino`** from your dev checkout if they are not already current on `main`.
4. `git add -f releases/AutoPK-dev-*.apk` and `git add ESP32_BLE_Code/BLE_ESP32/BLE_ESP32.ino` (and `releases/README.md` if you changed it).
5. Commit with a **neutral** message (e.g. `Add dev APK 1.1.0 and update BLE firmware`). **Do not** add vendor-specific footers in commit messages.
6. `git push origin main`, then `git checkout` back to your dev branch.

---

## Prerequisites

- **Computer** with USB ports (macOS, Windows, or Linux).
- **Android phone** with **BLE** (essentially any phone from the last several years).
- **USB cable** for the phone (data-capable, not charge-only).
- **ESP32** dev board (e.g. ESP32 Dev Module) and **USB cable** for flashing.
- **Android Studio** (latest stable recommended): [developer.android.com/studio](https://developer.android.com/studio)
- **Arduino IDE** 2.x (or 1.8.x): [arduino.cc/en/software](https://www.arduino.cc/en/software)

---

## Part A — Android app (clone to running on a phone)

### 1. Install Android Studio

1. Download and install **Android Studio** from the link above.
2. Open Android Studio and complete the setup wizard (install **Android SDK** components when prompted).

### 2. Open this project

1. **File → Open** and select the **repository root** folder (the directory that contains `settings.gradle.kts` and `app/`).
2. Wait for **Gradle sync** to finish. The first sync may take several minutes (downloads dependencies).

### 3. JDK 11

This project targets **Java 11** for compile options (`compileOptions` in `app/build.gradle.kts`).

- Android Studio usually ships with a suitable JDK. If Gradle reports a JDK error, set **Gradle JDK** to an embedded or installed JDK 11+:
  - **Android Studio → Settings** (or **Preferences** on macOS) → **Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK**.

### 4. Install required SDK / platform (if prompted)

From **File → Project Structure → SDK** (or the SDK Manager), ensure you can build against the project’s **compileSdk** (API **36** as configured in `app/build.gradle.kts`). Install the corresponding **Android SDK Platform** if Studio asks.

### 5. Enable USB debugging on the phone

1. On the phone, open **Settings → About phone** and tap **Build number** repeatedly until **Developer options** is enabled (typically 7 taps).
2. Open **Settings → System → Developer options** (path varies by OEM).
3. Enable **USB debugging**.
4. Connect the phone to the computer with USB.
5. On the phone, accept the **“Allow USB debugging?”** prompt (check **Always allow** if this is your machine).

### 6. Verify the device (optional)

If `adb` is on your PATH (Android Studio’s SDK `platform-tools`):

```bash
adb devices
```

You should see your device as **device** (not **unauthorized**). If **unauthorized**, revoke USB debugging authorizations on the phone and reconnect.

**Windows:** If the device never appears, install the OEM **USB driver** (Google / Samsung / etc.).

### 7. Run the app

1. In Android Studio, open the **device dropdown** in the toolbar and select your **physical phone** (not an emulator—see below).
2. Click **Run** (green triangle) for the **`app`** configuration.

**Why a physical phone?** BLE behavior on emulators is limited or unavailable. You need a real device to scan, connect, and receive GATT notifications.

### 8. App expectations

- **Dashboard** with **Battery**, **Wheel speed**, **Ride time**.
- **Connect to AutoPK** starts a BLE scan (filtered by service UUID), connects, subscribes to notifications, and updates metrics about **once per second** when the ESP32 firmware is running.
- **Cancel** stops an in-progress connection attempt; **Disconnect** closes the GATT connection.
- **Appearance:** **System**, **Light**, or **Dark** theme (persisted in app preferences).

---

## Part B — Runtime permissions and Bluetooth

### Android 12+ (API 31+)

The app declares **BLUETOOTH_SCAN** (with `neverForLocation` where applicable) and **BLUETOOTH_CONNECT**. Grant them when prompted.

### Android 11 and below (API 30 and lower)

BLE scanning often requires **ACCESS_FINE_LOCATION** and sometimes **Location** turned **on** in system settings. Grant location permission if the app requests it.

### General

- Turn **Bluetooth** **on** on the phone.
- Keep the phone within **1–2 meters** of the ESP32 during testing.
- Only **one phone** should be connected to the board at a time for predictable behavior.

---

## Part C — ESP32 firmware (Arduino + NimBLE)

### 1. Install Arduino IDE

Install **Arduino IDE 2.x** from [arduino.cc](https://www.arduino.cc/en/software).

### 2. Add ESP32 board support

1. Open **Arduino IDE → Settings → Additional boards manager URLs** and add the URL from the official Espressif documentation (Arduino ESP32 package), for example:

   `https://espressif.github.io/arduino-esp32/package_esp32_index.json`

2. **Tools → Board → Boards Manager**, search for **esp32** by **Espressif Systems**, and **Install**.

### 3. Select board and port

1. **Tools → Board** → choose a matching board (e.g. **ESP32 Dev Module**).
2. **Tools → Port** → select the serial port for your ESP32 (on macOS often `/dev/cu.usbserial-*` or `/dev/cu.SLAB_USBtoUART`; on Windows a **COM** port).

### 4. Install NimBLE library

1. **Sketch → Include Library → Manage Libraries…**
2. Search for **NimBLE-Arduino** by **h2zero**.
3. **Install** the latest stable version.

### 5. Open and upload the sketch

1. Open [`ESP32_BLE_Code/BLE_ESP32/BLE_ESP32.ino`](ESP32_BLE_Code/BLE_ESP32/BLE_ESP32.ino) in Arduino IDE (you can copy the folder into your Arduino sketchbook if needed).
2. Click **Upload** and wait for success.
3. Press the **EN** (reset) button on the ESP32 **once** after the upload finishes. That restarts the board so the BLE stack comes up cleanly; without this reset you may not see the expected serial banner. You should then see **`BLE advertising started`** in the Serial Monitor (open it first or right after reset, at **115200** baud).

### 6. Serial Monitor

1. **Tools → Serial Monitor**.
2. Set baud rate to **115200**.
3. After upload, if you do not see **`BLE advertising started`**, press **EN** once while the monitor is open (or open the monitor immediately after pressing **EN**).
4. You should then see **`BLE advertising started`**, then **Device connected** when the phone connects, and periodic **BLE notify** lines with speed and battery while a central is connected.

---

## BLE contract (app and firmware must match)

These values are defined in code—**keep them identical** if you change either side.

| Item | Value |
|------|--------|
| **Service UUID** | `12345678-1234-1234-1234-1234567890ab` |
| **Telemetry characteristic UUID** | `abcdefab-1234-1234-1234-abcdefabcdef` |
| **Properties** | Read + Notify |
| **Notify payload (current firmware)** | **7 bytes binary:** `0xA5`, `0x01`, **4 bytes** IEEE-754 **float32 little-endian** (speed), **1 byte** unsigned **battery** (0–255) |

The Android app also accepts **legacy UTF-8 JSON** payloads of the form `{"speed":<number>,"battery":<int>,...}` if you use older firmware; the **current** `.ino` uses the **binary** format above.

Advertising name in firmware: **BikeESP32** (scan response).

---

## End-to-end test checklist

1. Flash the ESP32 with `BLE_ESP32.ino` and confirm **Serial Monitor** shows advertising / connection logs.
2. Install and launch the app on a **physical** Android device; enable Bluetooth and permissions.
3. Tap **Connect to AutoPK**; wait until status shows **Connected** (scan timeout is about **30 seconds** if no device is found).
4. Confirm **Battery** and **Wheel speed** update roughly **every second**; **Ride time** counts up while connected.
5. Tap **Disconnect from AutoPK**; confirm status **Disconnected** and the ESP32 serial log shows disconnect.

**Optional debugging:** In Android Studio **Logcat**, filter by tag **`BleTelemetry`** for BLE-related messages.

---

## Troubleshooting

| Problem | Things to try |
|--------|----------------|
| Gradle sync fails | Stable internet; correct JDK; **File → Invalidate Caches**; delete `.gradle` in project only as a last resort after consulting team leads. |
| Phone not listed in Studio | Different USB cable/port; **USB debugging** on; authorize RSA prompt; Windows USB drivers. |
| Stuck on “Connecting…” | ESP32 powered and flashed; phone close to board; Bluetooth on; try **Cancel** and connect again; reset ESP32. |
| Connected but no / frozen numbers | Ensure **firmware and app** use the **same UUIDs and payload format**; reflash ESP32 after changing `.ino`; pull latest branch. |
| Serial Monitor garbage | Baud **115200**; avoid flooding Serial with huge prints. |
| No **`BLE advertising started`** after upload | Press the **EN** (reset) button **once** with Serial Monitor open at **115200**; the board must restart after flashing for a clean BLE/serial startup. |

---

## Clone this branch for teammates

After the branch exists on GitHub:

```bash
git clone git@github.com:alexhdls/autopk.git
cd autopk   # or your repo folder name
git fetch origin
git checkout matias-BLE-testing
```

Then follow **Part A** and **Part C** above.

---

## Project metadata (reference)

| Setting | Value |
|---------|--------|
| `applicationId` / `namespace` | `com.example.autopkmobileapp` |
| `minSdk` | 24 |
| `targetSdk` | 36 |
| `compileSdk` | 36 |
| Java (compile) | 11 |
| `versionName` / `versionCode` | See `defaultConfig` in `app/build.gradle.kts` (bump both when publishing a new dev APK) |

---

## License

No `LICENSE` file is included in this branch by default. Add one (e.g. MIT, Apache-2.0) if the team open-sources or redistributes the project.

**Do not commit** machine-specific `local.properties` (paths to your Android SDK)—it is listed in [`.gitignore`](.gitignore).
