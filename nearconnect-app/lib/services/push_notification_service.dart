import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';
import 'api_client.dart';
import 'token_storage.dart';

const String _actionAccept = 'nc_accept';
const String _actionDecline = 'nc_decline';
const String _channelId = 'nearconnect_requests';

final FlutterLocalNotificationsPlugin _localNotifications =
    FlutterLocalNotificationsPlugin();

@pragma('vm:entry-point')
Future<void> firebaseMessagingBackgroundHandler(RemoteMessage message) async {
  try {
    await Firebase.initializeApp();
  } catch (_) {}
  await PushNotificationService.showRemoteNotification(message);
}

@pragma('vm:entry-point')
Future<void> onBackgroundNotificationResponse(NotificationResponse response) async {
  await PushNotificationService.handleActionResponse(response);
}

class PushNotificationService {
  final ApiClient _apiClient;
  final StreamController<void> _updatesController =
      StreamController<void>.broadcast();
  bool _firebaseAvailable = false;

  PushNotificationService({required ApiClient apiClient})
      : _apiClient = apiClient;

  Stream<void> get onConnectionUpdated => _updatesController.stream;

  Future<void> initialize() async {
    const androidInit = AndroidInitializationSettings('@mipmap/ic_launcher');
    const darwinInit = DarwinInitializationSettings();
    const initSettings = InitializationSettings(
      android: androidInit,
      iOS: darwinInit,
    );

    await _localNotifications.initialize(
      initSettings,
      onDidReceiveNotificationResponse: (response) async {
        await handleActionResponse(response);
        _updatesController.add(null);
      },
      onDidReceiveBackgroundNotificationResponse:
          onBackgroundNotificationResponse,
    );

    final androidPlugin = _localNotifications
        .resolvePlatformSpecificImplementation<
            AndroidFlutterLocalNotificationsPlugin>();
    await androidPlugin?.createNotificationChannel(
      const AndroidNotificationChannel(
        _channelId,
        'Connection Requests',
        description: 'Notifications when someone nearby wants to connect',
        importance: Importance.max,
      ),
    );

    try {
      await Firebase.initializeApp();
      _firebaseAvailable = true;
    } catch (_) {
      // Allows local testing before google-services.json is added.
      _firebaseAvailable = false;
      return;
    }

    FirebaseMessaging.onBackgroundMessage(firebaseMessagingBackgroundHandler);

    FirebaseMessaging.onMessage.listen((message) async {
      await showRemoteNotification(message);
      _updatesController.add(null);
    });

    FirebaseMessaging.onMessageOpenedApp.listen((_) {
      _updatesController.add(null);
    });

    FirebaseMessaging.instance.onTokenRefresh.listen((token) async {
      await _uploadFcmToken(token);
    });
  }

  Future<void> syncFcmToken() async {
    if (!_firebaseAvailable) return;
    try {
      final token = await FirebaseMessaging.instance.getToken();
      if (token != null && token.isNotEmpty) {
        await _uploadFcmToken(token);
      }
    } catch (_) {}
  }

  Future<void> _uploadFcmToken(String token) async {
    final platform = Platform.isIOS ? 'IOS' : 'ANDROID';
    try {
      await _apiClient.putNoContent(
        '/api/users/me/fcm-token',
        body: {'fcmToken': token, 'platform': platform},
      );
    } catch (_) {}
  }

  static Future<void> showRemoteNotification(RemoteMessage message) async {
    final data = message.data;
    final type = data['type'];
    final requestId = data['requestId'];
    final senderName = data['senderDisplayName'] ?? 'Someone nearby';

    if (type == 'CONNECTION_REQUEST' && requestId != null) {
      const androidInit = AndroidInitializationSettings('@mipmap/ic_launcher');
      await _localNotifications.initialize(
        const InitializationSettings(android: androidInit),
      );

      final details = NotificationDetails(
        android: AndroidNotificationDetails(
          _channelId,
          'Connection Requests',
          importance: Importance.max,
          priority: Priority.high,
          actions: const [
            AndroidNotificationAction(
              _actionAccept,
              'Accept',
              showsUserInterface: true,
              cancelNotification: true,
            ),
            AndroidNotificationAction(
              _actionDecline,
              'Decline',
              showsUserInterface: false,
              cancelNotification: true,
            ),
          ],
        ),
      );

      await _localNotifications.show(
        requestId.hashCode,
        'New NearConnect request',
        '$senderName wants to share Instagram handles',
        details,
        payload: jsonEncode({'requestId': requestId}),
      );
      return;
    }

    if (type == 'CONNECTION_ACCEPTED') {
      final matchedName = data['matchedDisplayName'] ?? 'Someone nearby';
      await _localNotifications.show(
        (requestId ?? matchedName).hashCode,
        'Connection accepted',
        '$matchedName accepted! Open NearConnect to view their Instagram.',
        const NotificationDetails(
          android: AndroidNotificationDetails(
            _channelId,
            'Connection Requests',
            importance: Importance.high,
            priority: Priority.high,
          ),
        ),
      );
    }
  }

  static Future<void> handleActionResponse(NotificationResponse response) async {
    final actionId = response.actionId;
    if (actionId != _actionAccept && actionId != _actionDecline) {
      return;
    }
    final payloadStr = response.payload;
    if (payloadStr == null || payloadStr.isEmpty) return;

    try {
      final payload = jsonDecode(payloadStr) as Map<String, dynamic>;
      final requestId = payload['requestId'] as String?;
      if (requestId == null || requestId.isEmpty) return;

      final apiClient = ApiClient(tokenStorage: TokenStorage());
      await apiClient.postJson(
        '/api/connections/$requestId/respond',
        body: {
          'action': actionId == _actionAccept ? 'ACCEPT' : 'DECLINE',
        },
      );
    } catch (_) {}
  }

  Future<void> dispose() async {
    await _updatesController.close();
  }
}
