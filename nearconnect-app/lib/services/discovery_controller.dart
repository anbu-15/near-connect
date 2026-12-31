import 'dart:async';
import 'package:flutter/foundation.dart';
import '../config/app_config.dart';
import '../models/connection_models.dart';
import '../models/nearby_user.dart';
import '../models/safety_models.dart';
import 'api_client.dart';
import 'ble_transport.dart';
import 'foreground_discovery_service.dart';
import 'permission_service.dart';
import 'push_notification_service.dart';

class DiscoveryController extends ChangeNotifier {
  final ApiClient _apiClient;
  final BleTransport _bleTransport;
  final ForegroundDiscoveryService _foregroundService;
  final PermissionService _permissionService;
  final PushNotificationService _pushService;

  bool _discoverable = false;
  bool _busy = false;
  String? _errorMessage;
  String? _activeTokenHex;

  final Map<String, _TrackedBeacon> _beaconsByToken = {};
  final Map<String, NearbyUser> _nearbyByUserId = {};
  final Set<String> _pendingResolveTokens = {};

  List<IncomingConnectionRequest> _incomingRequests = const [];
  List<MatchedUser> _matches = const [];
  List<BlockedUser> _blockedUsers = const [];

  StreamSubscription<BleScanSighting>? _scanSub;
  StreamSubscription<void>? _pushSub;
  Timer? _resolveTimer;
  Timer? _tokenRotateTimer;
  Timer? _pruneTimer;

  DiscoveryController({
    required ApiClient apiClient,
    required BleTransport bleTransport,
    required ForegroundDiscoveryService foregroundService,
    required PermissionService permissionService,
    required PushNotificationService pushService,
  })  : _apiClient = apiClient,
        _bleTransport = bleTransport,
        _foregroundService = foregroundService,
        _permissionService = permissionService,
        _pushService = pushService {
    _pushSub = _pushService.onConnectionUpdated.listen((_) {
      refreshConnections();
    });
  }

  bool get discoverable => _discoverable;
  bool get busy => _busy;
  String? get errorMessage => _errorMessage;
  String? get activeTokenHex => _activeTokenHex;
  List<NearbyUser> get nearbyUsers {
    final list = _nearbyByUserId.values.toList()
      ..sort((a, b) => b.smoothedRssi.compareTo(a.smoothedRssi));
    return list;
  }

  List<IncomingConnectionRequest> get incomingRequests => _incomingRequests;
  List<MatchedUser> get matches => _matches;
  List<BlockedUser> get blockedUsers => _blockedUsers;

  void clearError() {
    _errorMessage = null;
    notifyListeners();
  }

  Future<void> setDiscoverable(bool enable) async {
    _busy = true;
    _errorMessage = null;
    notifyListeners();

    try {
      if (enable) {
        final granted = await _permissionService.requestDiscoveryPermissions();
        if (!granted) {
          _errorMessage =
              'Bluetooth permissions are required to become discoverable.';
          return;
        }

        final json = await _apiClient.patchJson(
          '/api/discovery/status',
          body: {'discoverable': true},
        );
        final tokenHex = json['tokenHex'] as String?;
        if (tokenHex == null) {
          throw const ApiException(
            statusCode: 500,
            code: 'MISSING_TOKEN',
            message: 'Server did not return a discovery token.',
          );
        }

        _activeTokenHex = tokenHex;
        await _foregroundService.start();
        await _bleTransport.startAdvertising(tokenHex);
        await _bleTransport.startScanning();

        _startDiscoveryLoops();
        _discoverable = true;
      } else {
        await _stopLocalDiscovery();
        await _apiClient.patchJson(
          '/api/discovery/status',
          body: {'discoverable': false},
        );
      }
    } catch (e) {
      await _stopLocalDiscovery();
      _errorMessage = e.toString();
    } finally {
      _busy = false;
      notifyListeners();
    }
  }

  Future<void> forceStopLocal() async {
    await _stopLocalDiscovery();
    notifyListeners();
  }

  void _startDiscoveryLoops() {
    _scanSub?.cancel();
    _scanSub = _bleTransport.sightings.listen(_onBleSighting);

    _resolveTimer?.cancel();
    _resolveTimer = Timer.periodic(
      const Duration(seconds: 2),
      (_) => _flushPendingResolves(),
    );

    _pruneTimer?.cancel();
    _pruneTimer = Timer.periodic(
      const Duration(seconds: 5),
      (_) => _pruneStaleUsers(),
    );

    _tokenRotateTimer?.cancel();
    _tokenRotateTimer = Timer.periodic(
      AppConfig.tokenRefreshInterval,
      (_) => _rotateToken(),
    );
  }

  Future<void> _rotateToken() async {
    if (!_discoverable) return;
    try {
      final json = await _apiClient.getJson('/api/discovery/token');
      final stillDiscoverable = (json['discoverable'] as bool?) ?? false;
      final tokenHex = json['tokenHex'] as String?;
      if (!stillDiscoverable || tokenHex == null) {
        await _stopLocalDiscovery();
        notifyListeners();
        return;
      }
      if (tokenHex != _activeTokenHex) {
        _activeTokenHex = tokenHex;
        await _bleTransport.startAdvertising(tokenHex);
        notifyListeners();
      }
    } catch (_) {}
  }

  void _onBleSighting(BleScanSighting sighting) {
    final existing = _beaconsByToken[sighting.tokenHex];
    final smoothed = existing == null
        ? sighting.rssi.toDouble()
        : (0.4 * sighting.rssi) + (0.6 * existing.smoothedRssi);

    _beaconsByToken[sighting.tokenHex] = _TrackedBeacon(
      tokenHex: sighting.tokenHex,
      smoothedRssi: smoothed,
      lastSeen: sighting.seenAt,
      resolvedUserId: existing?.resolvedUserId,
    );

    if (existing?.resolvedUserId != null) {
      final user = _nearbyByUserId[existing!.resolvedUserId!];
      if (user != null) {
        _nearbyByUserId[user.userId] = user.copyWith(
          smoothedRssi: smoothed,
          lastSeen: sighting.seenAt,
        );
        notifyListeners();
        return;
      }
    }

    _pendingResolveTokens.add(sighting.tokenHex);
  }

  Future<void> _flushPendingResolves() async {
    if (!_discoverable || _pendingResolveTokens.isEmpty) return;

    final batch = _pendingResolveTokens.take(50).toList();
    _pendingResolveTokens.removeAll(batch);

    try {
      final json = await _apiClient.postJson(
        '/api/nearby/resolve',
        body: {'tokenHexes': batch},
      );
      final usersJson = (json['users'] as List<dynamic>?) ?? const [];
      for (final item in usersJson) {
        final map = item as Map<String, dynamic>;
        final tokenHex = map['tokenHex'] as String;
        final userId = map['userId'] as String;
        final displayName = map['displayName'] as String;
        final activeOrPending =
            (map['connectionActiveOrPending'] as bool?) ?? false;

        final beacon = _beaconsByToken[tokenHex];
        if (beacon != null) {
          beacon.resolvedUserId = userId;
        }
        _nearbyByUserId[userId] = NearbyUser(
          userId: userId,
          displayName: displayName,
          tokenHex: tokenHex,
          smoothedRssi: beacon?.smoothedRssi ?? -80.0,
          lastSeen: beacon?.lastSeen ?? DateTime.now(),
          connectionActiveOrPending: activeOrPending,
        );
      }
      notifyListeners();
    } catch (_) {}
  }

  void _pruneStaleUsers() {
    final cutoff = DateTime.now().subtract(AppConfig.nearbyStaleTimeout);
    var changed = false;

    _beaconsByToken.removeWhere((_, b) => b.lastSeen.isBefore(cutoff));
    _nearbyByUserId.removeWhere((_, user) {
      final stale = user.lastSeen.isBefore(cutoff);
      if (stale) changed = true;
      return stale;
    });

    if (changed) notifyListeners();
  }

  Future<void> _stopLocalDiscovery() async {
    _discoverable = false;
    _activeTokenHex = null;
    _resolveTimer?.cancel();
    _tokenRotateTimer?.cancel();
    _pruneTimer?.cancel();
    await _scanSub?.cancel();
    _scanSub = null;
    await _bleTransport.stopScanning();
    await _bleTransport.stopAdvertising();
    await _foregroundService.stop();
    _beaconsByToken.clear();
    _nearbyByUserId.clear();
    _pendingResolveTokens.clear();
  }

  Future<({String inviteUrl, DateTime expiresAt})> createWebInvite() async {
    final json = await _apiClient.postJson('/api/invites');
    final sharePath = json['sharePath'] as String;
    final expiresAt = DateTime.parse(json['expiresAt'] as String);
    return (
      inviteUrl: '${AppConfig.apiBaseUrl}$sharePath',
      expiresAt: expiresAt,
    );
  }

  Future<String?> sendConnectRequest(String targetUserId) async {
    try {
      await _apiClient.postJson(
        '/api/connections/request',
        body: {'targetUserId': targetUserId},
      );
      final existing = _nearbyByUserId[targetUserId];
      if (existing != null) {
        _nearbyByUserId[targetUserId] =
            existing.copyWith(connectionActiveOrPending: true);
        notifyListeners();
      }
      return null;
    } on ApiException catch (e) {
      return e.message;
    }
  }

  Future<String?> respondToRequest(String requestId, bool accept) async {
    try {
      await _apiClient.postJson(
        '/api/connections/$requestId/respond',
        body: {'action': accept ? 'ACCEPT' : 'DECLINE'},
      );
      await refreshConnections();
      return null;
    } on ApiException catch (e) {
      return e.message;
    }
  }

  Future<void> refreshConnections() async {
    try {
      final incomingFuture =
          _apiClient.getJson('/api/connections/requests/incoming');
      final matchesFuture = _apiClient.getJson('/api/connections/matches');
      final results = await Future.wait([incomingFuture, matchesFuture]);

      final incomingList = (results[0]['requests'] as List<dynamic>?) ?? [];
      final matchesList = (results[1]['matches'] as List<dynamic>?) ?? [];

      _incomingRequests = incomingList
          .map((e) =>
              IncomingConnectionRequest.fromJson(e as Map<String, dynamic>))
          .toList();
      _matches = matchesList
          .map((e) => MatchedUser.fromJson(e as Map<String, dynamic>))
          .toList();
      notifyListeners();
    } catch (_) {}
  }

  Future<void> blockUser(String targetUserId) async {
    await _apiClient.postNoContent('/api/safety/block/$targetUserId');
    _nearbyByUserId.remove(targetUserId);
    await refreshConnections();
    await refreshBlockedUsers();
    notifyListeners();
  }

  Future<void> unblockUser(String targetUserId) async {
    await _apiClient.deleteNoContent('/api/safety/block/$targetUserId');
    await refreshBlockedUsers();
  }

  Future<void> refreshBlockedUsers() async {
    try {
      final json = await _apiClient.getJson('/api/safety/blocks');
      final list = (json['blockedUsers'] as List<dynamic>?) ?? [];
      _blockedUsers = list
          .map((e) => BlockedUser.fromJson(e as Map<String, dynamic>))
          .toList();
      notifyListeners();
    } catch (_) {}
  }

  Future<void> reportUser({
    required String reportedUserId,
    required ReportReason reason,
    String? details,
  }) async {
    await _apiClient.postNoContent(
      '/api/safety/report',
      body: {
        'reportedUserId': reportedUserId,
        'reason': reason.apiValue,
        if (details != null && details.trim().isNotEmpty)
          'details': details.trim(),
      },
    );
  }

  @override
  void dispose() {
    _pushSub?.cancel();
    _resolveTimer?.cancel();
    _tokenRotateTimer?.cancel();
    _pruneTimer?.cancel();
    _scanSub?.cancel();
    super.dispose();
  }
}

class _TrackedBeacon {
  final String tokenHex;
  double smoothedRssi;
  DateTime lastSeen;
  String? resolvedUserId;

  _TrackedBeacon({
    required this.tokenHex,
    required this.smoothedRssi,
    required this.lastSeen,
    this.resolvedUserId,
  });
}
