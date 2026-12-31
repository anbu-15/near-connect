import 'dart:io';
import 'package:flutter_foreground_task/flutter_foreground_task.dart';

@pragma('vm:entry-point')
void nearConnectForegroundCallback() {
  FlutterForegroundTask.setTaskHandler(_DiscoveryTaskHandler());
}

class _DiscoveryTaskHandler extends TaskHandler {
  @override
  Future<void> onStart(DateTime timestamp, TaskStarter starter) async {}

  @override
  void onRepeatEvent(DateTime timestamp) {
    // Keeps foreground service active; notify main isolate to refresh if needed.
    FlutterForegroundTask.sendDataToMain({'heartbeat': timestamp.toIso8601String()});
  }

  @override
  Future<void> onDestroy(DateTime timestamp) async {}
}

class ForegroundDiscoveryService {
  bool _initialized = false;

  void init() {
    if (_initialized || !Platform.isAndroid) return;
    FlutterForegroundTask.initCommunicationPort();
    FlutterForegroundTask.init(
      androidNotificationOptions: AndroidNotificationOptions(
        channelId: 'nearconnect_discovery',
        channelName: 'NearConnect Discovery',
        channelDescription: 'Keeps Bluetooth discovery running while Discoverable is on.',
        channelImportance: NotificationChannelImportance.LOW,
        priority: NotificationPriority.LOW,
        onlyAlertOnce: true,
      ),
      iosNotificationOptions: const IOSNotificationOptions(
        showNotification: false,
        playSound: false,
      ),
      foregroundTaskOptions: ForegroundTaskOptions(
        eventAction: ForegroundTaskEventAction.repeat(15000),
        autoRunOnBoot: false,
        autoRunOnMyPackageReplaced: false,
        allowWakeLock: true,
        allowWifiLock: false,
      ),
    );
    _initialized = true;
  }

  Future<void> start() async {
    if (!Platform.isAndroid) return;
    init();
    if (await FlutterForegroundTask.isRunningService) {
      return;
    }
    await FlutterForegroundTask.startService(
      serviceId: 401,
      notificationTitle: 'NearConnect is Discoverable',
      notificationText: 'Scanning & broadcasting temporary Bluetooth ID',
      callback: nearConnectForegroundCallback,
    );
  }

  Future<void> stop() async {
    if (!Platform.isAndroid) return;
    if (await FlutterForegroundTask.isRunningService) {
      await FlutterForegroundTask.stopService();
    }
  }
}
