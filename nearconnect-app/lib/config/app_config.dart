class AppConfig {
  /// Override at build/run time with:
  /// flutter run --dart-define=API_BASE_URL=https://nearconnect-backend.onrender.com
  /// Default uses 127.0.0.1:8080 (works on emulator & USB phones via `adb reverse tcp:8080 tcp:8080`).
  static const String apiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'http://127.0.0.1:8080',
  );

  /// Optional Web OAuth Client ID so Google Sign-In returns an ID token
  /// verifiable by the Spring Boot backend.
  static const String googleServerClientId = String.fromEnvironment(
    'GOOGLE_SERVER_CLIENT_ID',
    defaultValue: '',
  );

  /// Fixed 128-bit NearConnect BLE Service UUID for discovery filtering.
  static const String bleServiceUuid = '7c3f8a10-4b2d-4c6e-9f1a-8e2d0b4c1001';

  /// Unassigned experimental 16-bit Bluetooth Manufacturer ID used on Android
  /// to carry ONLY the 6-byte rotating ephemeral token.
  static const int bleManufacturerId = 0xFFFF;

  /// RSSI threshold separating "Near" from "Far".
  static const double nearRssiThresholdDbm = -68.0;

  /// Prune nearby users if no BLE advertisement is seen within this window.
  static const Duration nearbyStaleTimeout = Duration(seconds: 25);

  /// Refresh ephemeral token slightly before the 15-minute server TTL.
  static const Duration tokenRefreshInterval = Duration(minutes: 14);
}
