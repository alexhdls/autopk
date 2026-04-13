# Install the AutoPK dev APK (Android)

This folder holds **debug builds** of the AutoPK mobile app. Use the file whose name matches **`AutoPK-dev-<version>.apk`** (for example **`AutoPK-dev-1.1.0.apk`**). Pick the **highest version** if several APKs are listed.

---

## 1. Download the APK

**From GitHub (browser)**

1. Open the **autopk** repo on GitHub and go to **`releases/`** on the **`main`** branch.
2. Open the **`AutoPK-dev-*.apk`** file you want.
3. Click the **Download** or **Raw** / **View raw** control so the file saves to your computer (not the HTML page).

**From Git (optional)**

```bash
git clone https://github.com/alexhdls/autopk.git
cd autopk
git checkout main
```

The APK path is **`releases/AutoPK-dev-<version>.apk`** inside that folder.

---

## 2. Get the file onto your phone

Use any method you already use for files:

- **USB:** copy the APK to the phone’s **Downloads** folder.
- **Google Drive / Dropbox / email:** upload from the computer, open the link or attachment on the phone, download.
- **AirDrop / Nearby Share:** send the APK to the device.

---

## 3. Allow installing apps outside the Play Store

The first time you install from a file manager or browser, Android may block it.

1. Open **Settings**.
2. Search for **Install unknown apps** (or **Unknown apps** / **Special app access**; wording varies by phone).
3. Choose the app you use to open the APK (**Files**, **Chrome**, **Drive**, etc.).
4. Turn on **Allow from this source**.

Then open the APK again from that app.

---

## 4. Install and open

1. In **Files** (or **Downloads**), tap the **`AutoPK-dev-*.apk`** file.
2. Tap **Install**. If **Play Protect** warns you, you can still choose **Install anyway** if you trust this team build.
3. Tap **Open**, or find **AutoPK** (or the app name shown) in the app drawer.

---

## 5. After install (BLE testing)

- Turn **Bluetooth** **on**.
- On **Android 12+**, grant **Nearby devices** / **Bluetooth** permissions when the app asks.
- For **older Android**, you may need **Location** permission (and sometimes **Location** on in system settings) for BLE scanning.

Then use the app with the ESP32 firmware as described in your team’s setup (see **`ESP32_BLE_Code/BLE_ESP32/BLE_ESP32.ino`** in this repo).

---

## Version in the filename

The **`1.1.0`** part of **`AutoPK-dev-1.1.0.apk`** is the app’s **version label** for that build. Newer teammate drops will use a higher version (e.g. **`1.2.0`**).

---

## Maintainers

New APKs are built from the **mobile app** branch (Gradle: **`./gradlew packageDevApk`**) and committed here on **`main`** for distribution. This **`main`** tree does not include the full Android Studio project.
