class UserProfile {
  final String id;
  final String displayName;
  final String instagramUsername;
  final bool adultConfirmed;
  final bool onboardingComplete;
  final bool discoverable;

  const UserProfile({
    required this.id,
    required this.displayName,
    required this.instagramUsername,
    required this.adultConfirmed,
    required this.onboardingComplete,
    required this.discoverable,
  });

  factory UserProfile.fromJson(Map<String, dynamic> json) {
    return UserProfile(
      id: json['id'] as String,
      displayName: (json['displayName'] as String?) ?? '',
      instagramUsername: (json['instagramUsername'] as String?) ?? '',
      adultConfirmed: (json['adultConfirmed'] as bool?) ?? false,
      onboardingComplete: (json['onboardingComplete'] as bool?) ?? false,
      discoverable: (json['discoverable'] as bool?) ?? false,
    );
  }
}
