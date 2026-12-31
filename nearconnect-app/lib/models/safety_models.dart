class BlockedUser {
  final String userId;
  final String displayName;
  final DateTime blockedAt;

  const BlockedUser({
    required this.userId,
    required this.displayName,
    required this.blockedAt,
  });

  factory BlockedUser.fromJson(Map<String, dynamic> json) {
    return BlockedUser(
      userId: json['userId'] as String,
      displayName: json['displayName'] as String,
      blockedAt: DateTime.parse(json['blockedAt'] as String),
    );
  }
}

enum ReportReason {
  harassment('HARASSMENT', 'Harassment or unwanted behavior'),
  spam('SPAM', 'Spam or promotional solicitation'),
  underage('UNDERAGE', 'Suspected underage user (under 18)'),
  fakeProfile('FAKE_PROFILE', 'Fake or impersonation profile'),
  other('OTHER', 'Other safety concern');

  final String apiValue;
  final String label;

  const ReportReason(this.apiValue, this.label);
}
