import '../config/app_config.dart';

enum ProximityBand { near, far }

class NearbyUser {
  final String userId;
  final String displayName;
  final String tokenHex;
  final double smoothedRssi;
  final DateTime lastSeen;
  final bool connectionActiveOrPending;

  const NearbyUser({
    required this.userId,
    required this.displayName,
    required this.tokenHex,
    required this.smoothedRssi,
    required this.lastSeen,
    required this.connectionActiveOrPending,
  });

  ProximityBand get proximity =>
      smoothedRssi >= AppConfig.nearRssiThresholdDbm
          ? ProximityBand.near
          : ProximityBand.far;

  NearbyUser copyWith({
    String? tokenHex,
    double? smoothedRssi,
    DateTime? lastSeen,
    bool? connectionActiveOrPending,
  }) {
    return NearbyUser(
      userId: userId,
      displayName: displayName,
      tokenHex: tokenHex ?? this.tokenHex,
      smoothedRssi: smoothedRssi ?? this.smoothedRssi,
      lastSeen: lastSeen ?? this.lastSeen,
      connectionActiveOrPending:
          connectionActiveOrPending ?? this.connectionActiveOrPending,
    );
  }
}
