# Device Tracker (MVP Scaffold)

A prototype anti-theft/device-tracking system with:

- **Backend API** (`backend/`) - Node.js/Express, JSON-file storage, device registration, heartbeats, command queue.
- **Web dashboard** (`backend/public/`) - simple map/list UI served by the backend.
- **Android scaffold** (`android/`) - Kotlin source scaffold for registration, heartbeat, and command polling.
- **iOS scaffold** (`ios/`) - SwiftUI source scaffold for feasible tracking/reporting features.

> **Important:** This is an MVP scaffold, not a production-ready security product. Review platform policies, security, privacy, and legal requirements before real use.

## Platform reality

| Platform | Included in scaffold | Feasible now | Major limitation |
|---|---|---|---|
| Android | Yes | Registration, heartbeat/location, command polling, ring/message hooks | True remote lock/wipe/uninstall protection needs Device Admin / Android Enterprise MDM integration and Play policy compliance. |
| iPhone/iOS | Yes (limited) | Registration, location/heartbeat when app has permission, last seen, command polling hooks | **A simple consumer app cannot remotely lock/wipe an iPhone like Find My.** Full lock/wipe requires Apple MDM/enrolled device management. |

## Quick start (backend + dashboard)

```bash
cd device-tracker/backend
npm install
npm start
```

Open `http://localhost:3000`.

Default demo credentials (change before any real use):
- Email: `admin@example.com`
- Password: `changeme123`

## API overview

- `POST /api/auth/login` - login, returns bearer token.
- `POST /api/devices/register` - register device (device token auth after registration).
- `POST /api/devices/:id/heartbeat` - device heartbeat/location update.
- `GET /api/devices/:id/commands/pending` - device polls pending commands.
- `POST /api/devices/:id/commands/:commandId/ack` - device acknowledges command.
- `GET /api/devices` - dashboard device list.
- `POST /api/devices/:id/commands` - dashboard creates command (`RING`, `LOCK`, `MESSAGE`, `MARK_LOST`).

## Security warnings

- **Use only on devices you own or have explicit consent to manage.**
- Change default credentials and `JWT_SECRET` before any deployment.
- Use HTTPS in production; never send device/location data over plain HTTP.
- Add MFA, rate limiting, proper database, audit review, and secret management before production.
- Remote lock/wipe are sensitive actions - require confirmation, MFA, and audit logs.
- Location/camera/mic data can be legally sensitive. Collect minimum data and define retention/deletion policy.

## What to build next

1. Replace JSON storage with PostgreSQL/SQLite + migrations.
2. Add proper user accounts, MFA, and device ownership model.
3. Implement Android foreground location service + FCM push channel.
4. Implement iOS location permissions/background modes only where justified; document App Store/MDM constraints.
5. Add command signing, device attestation, and tamper/audit logging.
6. Add disk-encryption guidance (BitLocker/FileVault) - tracking alone is not full anti-theft protection.
