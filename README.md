# Device Tracker

[![CI](https://github.com/rahulbscys015/device-tracker/actions/workflows/ci.yml/badge.svg)](https://github.com/rahulbscys015/device-tracker/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

A self-hosted Android device-tracking system with a web dashboard: location, battery,
network and nearby-signal reporting, plus one-click commands (Ring, Message, Mark lost, Lock).

## Architecture

```
android-app/  Kotlin Android agent  ->  backend/ (Express API)  ->  backend/public/ (dashboard)
        ^                                   |
        +---- polls commands, sends heartbeats (device token auth)
```

## Features

- Device registration with per-device token authentication
- Heartbeat reporting: GPS location, battery, network type
- Signals: Wi-Fi SSID/RSSI and paired Bluetooth devices
- Command queue: `RING`, `MESSAGE`, `MARK_LOST`, `LOCK`, `LOCATE_NOW`, with device acknowledgements
- Location history and command audit per device
- Remote lock via Android Device Admin (user must enable it in-app)
- Survives reboot when tracking is enabled (BootReceiver)
- Web dashboard with map, device status, signals, and action buttons

## Quick start

### Backend + dashboard

```bash
cd backend
npm install
npm start
```

Open `http://localhost:3000` (default login `admin@example.com` / `changeme123` - change it).

### Tests

```bash
cd backend
npm test
```

CI runs the backend test suite and builds the Android APK on every push (see `.github/workflows/ci.yml`).

### Android app

Open `android-app/` in Android Studio, or build from the CLI:

```bash
cd android-app
./gradlew assembleDebug
```

APK: `android-app/app/build/outputs/apk/debug/app-debug.apk`
A prebuilt debug APK is also committed at `android-app/dist/app-debug.apk`.

### Configure on a phone

1. Install the APK.
2. Register the device in the dashboard and copy the **Device ID** and **Device Token**.
3. In the app: set Backend URL to your PC/server LAN address (e.g. `http://192.168.1.10:3000`),
   paste the ID/token, tap **Save & Start Tracking**.
4. Grant location (including background), notification, and Bluetooth permissions.
5. For `LOCK`, enable **Device Admin** from the app.

## API

| Method | Endpoint | Auth | Purpose |
|---|---|---|---|
| GET | `/api/health` | - | Health check |
| POST | `/api/auth/login` | - | Get JWT |
| POST | `/api/devices/register` | JWT | Register device |
| GET | `/api/devices` | JWT | List devices |
| GET | `/api/devices/:id` | JWT | Device detail + history |
| DELETE | `/api/devices/:id` | JWT | Remove device |
| POST | `/api/devices/:id/commands` | JWT | Queue command |
| POST | `/api/devices/:id/heartbeat` | device token | Report status/location/signals |
| GET | `/api/devices/:id/commands/pending` | device token | Poll commands |
| POST | `/api/devices/:id/commands/:cmdId/ack` | device token | Acknowledge command |

## Screenshots

_Add dashboard and app screenshots here._

## Limitations

- Offline, powered-off, or factory-reset devices only expose their last known location.
- `LOCK` needs Device Admin; stronger anti-theft control requires Android Enterprise/MDM.
- A simple iOS app cannot provide Find My-style lock/wipe; Apple MDM is the proper path.
- Before exposing the backend publicly: add HTTPS, rotate secrets, enable MFA, use a real database,
  and review privacy/legal requirements. Use only on devices you own or are authorized to manage.

## License

[MIT](LICENSE)
