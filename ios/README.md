# iOS Scaffold (Limited)

This is a **feasible-feature scaffold** for iOS. It does **not** claim Find My parity.

## What this scaffold can support

- Device registration with backend
- Location/heartbeat reporting when user grants permission and app is allowed to run
- Polling pending commands and acknowledging them
- "Mark lost" state reporting

## What a simple iOS app cannot do

- **Remote lock/wipe like Apple Find My** - requires Apple MDM / enrolled managed device flows.
- Reliable always-on tracking without careful location/background mode design and App Store justification.
- Uninstall/tamper resistance on consumer devices.

## Key files

- `DeviceTracker/DeviceTrackerApp.swift` - app entry
- `DeviceTracker/ContentView.swift` - basic UI
- `DeviceTracker/LocationManager.swift` - location permission/reporting skeleton
- `DeviceTracker/ApiClient.swift` - backend API

## Next steps

1. Create a real Xcode project and add these files.
2. Add `NSLocationWhenInUseUsageDescription` / background location keys only if justified.
3. Use Keychain for device token storage.
4. Use APNs for command delivery where appropriate.
5. For managed corporate devices, implement MDM enrollment/profile flows separately.
