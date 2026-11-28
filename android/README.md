# Android Scaffold

This is a **scaffold** for the Android device agent. It shows the core pieces needed:

- Device registration with backend
- Periodic heartbeat/location reporting
- Polling pending commands
- Hooks for RING/LOCK/MESSAGE/MARK_LOST

## Reality check

- Background location requires proper permissions, user disclosure, and policy compliance.
- True remote lock/wipe/uninstall resistance requires **Device Admin / Android Enterprise (Device Owner/MDM)**. A normal consumer app has limited control.
- Use FCM for production command delivery instead of polling.

## Key files

- `app/src/main/AndroidManifest.xml` - permissions/components
- `app/src/main/java/com/example/devicetracker/ApiClient.kt` - backend API calls
- `app/src/main/java/com/example/devicetracker/TrackerService.kt` - heartbeat/command polling skeleton
- `app/src/main/java/com/example/devicetracker/MainActivity.kt` - basic UI/registration

## Next steps

1. Create a real Android Studio project and copy these sources in.
2. Add Fused Location Provider, foreground service notification, and WorkManager.
3. Implement secure token storage (EncryptedSharedPreferences).
4. Add FCM for push commands.
5. For enterprise lock/wipe, integrate Android Management API / DevicePolicyManager properly.
