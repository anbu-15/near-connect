import 'dart:io';
import 'package:permission_handler/permission_handler.dart';

class PermissionService {
  Future<bool> requestDiscoveryPermissions() async {
    if (Platform.isAndroid) {
      final statuses = await [
        Permission.bluetoothScan,
        Permission.bluetoothAdvertise,
        Permission.bluetoothConnect,
        Permission.locationWhenInUse, // Needed only on Android <= 11; ignored on 12+ if neverForLocation is set
        Permission.notification,
      ].request();

      final scanOk = statuses[Permission.bluetoothScan]?.isGranted ?? false;
      final advertiseOk =
          statuses[Permission.bluetoothAdvertise]?.isGranted ?? false;
      final connectOk =
          statuses[Permission.bluetoothConnect]?.isGranted ?? false;

      // On Android <= 11, bluetoothScan/Advertise return granted automatically when location is granted.
      return scanOk && advertiseOk && connectOk;
    }

    if (Platform.isIOS) {
      final bluetooth = await Permission.bluetooth.request();
      await Permission.notification.request();
      return bluetooth.isGranted;
    }

    return false;
  }

  Future<void> requestNotificationPermission() async {
    await Permission.notification.request();
  }
}
