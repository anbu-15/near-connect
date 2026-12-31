import 'package:flutter_test/flutter_test.dart';
import 'package:nearconnect_app/models/connection_models.dart';
import 'package:nearconnect_app/models/nearby_user.dart';

void main() {
  test('NearbyUser classifies RSSI into Near and Far bands', () {
    final now = DateTime.now();
    final nearUser = NearbyUser(
      userId: 'u1',
      displayName: 'Alex',
      tokenHex: '0123456789ab',
      smoothedRssi: -62.0,
      lastSeen: now,
      connectionActiveOrPending: false,
    );
    final farUser = nearUser.copyWith(smoothedRssi: -78.0);

    expect(nearUser.proximity, ProximityBand.near);
    expect(farUser.proximity, ProximityBand.far);
  });

  test('MatchedUser builds https://instagram.com/<username> URI', () {
    const match = MatchedUser(
      requestId: 'r1',
      userId: 'u2',
      displayName: 'Maya',
      instagramUsername: 'maya.creates',
      connectedAt: null,
    );

    expect(
      match.instagramProfileUri.toString(),
      'https://instagram.com/maya.creates',
    );
  });
}
