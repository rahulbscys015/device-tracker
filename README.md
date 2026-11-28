# Device Tracker

A real Android device-tracking system with a web dashboard and backend.

## What’s included

- **`backend/`** - Node.js/Express API + web dashboard. Handles device registration, heartbeats, location, command queue, and dashboard UI.
- **`android-app/`** - Real Android app (Kotlin, Gradle). Sends location/battery/network heartbeats, polls commands, and supports Ring/Message/Mark lost/Lock (Lock requires enabling Device Admin on the phone).

## 1. Run the backend

```bash
cd backend
npm install
npm start
```

Open `http://localhost:3000`.

Default login (change before real use):
- Email: `admin@example.com`
- Password: `changeme123`

For a real phone on the same Wi-Fi, run the backend on your PC and use your PC’s LAN IP in the app, e.g. `http://192.168.1.10:3000`. Make sure Windows Firewall allows port 3000.

## 2. Register a device

1. Log into the dashboard.
2. Register a device (platform: `android`).
3. Copy the **Device ID** and **Device Token**.

## 3. Build and install the Android app

### Option A: Android Studio
1. Open `android-app/` in Android Studio.
2. Let Gradle sync.
3. Build > Build APK(s), or run on a connected phone.

### Option B: Command line
Requires JDK 17+ and Android SDK.

```powershell
cd android-app
$env:JAVA_HOME="C:\Path\To\JDK21"
$env:ANDROID_HOME="C:\Users\<you>\AppData\Local\Android\Sdk"
.\gradlew assembleDebug
```

APK output: `android-app/app/build/outputs/apk/debug/app-debug.apk`

## 4. Configure the app on your phone

1. Install the APK.
2. Open **Device Tracker**.
3. Enter Backend URL, Device ID, Device Token.
4. Tap **Save & Start Tracking**.
5. Grant location and notification permissions. For reliable tracking, allow background location.
6. For remote lock, tap **Enable Device Admin (for Lock)** and activate it.

## Commands

- **RING** - shows a high-priority notification on the device.
- **MESSAGE** - shows a dashboard message notification.
- **MARK_LOST** - marks device as lost in dashboard and acknowledges.
- **LOCK** - locks device if Device Admin is enabled; otherwise reports admin required.

## Important limitations

- **Offline/powered off/factory reset** devices only show last known location.
- **Android lock** requires Device Admin to be enabled by the user. Stronger anti-theft control needs Android Enterprise/MDM.
- **iOS** is not included as a real anti-theft app here because Apple restricts remote lock/wipe/always-on tracking for simple consumer apps; MDM/Find My are the proper iOS paths.
- This is a self-hosted tool - secure it before exposing beyond your local network (HTTPS, strong secrets, MFA, proper DB, audit hardening).
- Use only on devices you own or have explicit consent to manage.
