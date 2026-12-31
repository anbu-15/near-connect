class IncomingConnectionRequest {
  final String requestId;
  final String senderUserId;
  final String senderDisplayName;
  final DateTime createdAt;

  const IncomingConnectionRequest({
    required this.requestId,
    required this.senderUserId,
    required this.senderDisplayName,
    required this.createdAt,
  });

  factory IncomingConnectionRequest.fromJson(Map<String, dynamic> json) {
    return IncomingConnectionRequest(
      requestId: json['requestId'] as String,
      senderUserId: json['senderUserId'] as String,
      senderDisplayName: json['senderDisplayName'] as String,
      createdAt: DateTime.parse(json['createdAt'] as String),
    );
  }
}

class MatchedUser {
  final String requestId;
  final String userId;
  final String displayName;
  final String instagramUsername;
  final DateTime? connectedAt;

  const MatchedUser({
    required this.requestId,
    required this.userId,
    required this.displayName,
    required this.instagramUsername,
    required this.connectedAt,
  });

  Uri get instagramProfileUri =>
      Uri.parse('https://instagram.com/$instagramUsername');

  factory MatchedUser.fromJson(Map<String, dynamic> json) {
    final connectedRaw = json['connectedAt'] as String?;
    return MatchedUser(
      requestId: json['requestId'] as String,
      userId: json['userId'] as String,
      displayName: json['displayName'] as String,
      instagramUsername: json['instagramUsername'] as String,
      connectedAt: connectedRaw != null ? DateTime.parse(connectedRaw) : null,
    );
  }
}
