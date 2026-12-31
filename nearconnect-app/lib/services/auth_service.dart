import '../config/app_config.dart';
import '../models/user_profile.dart';
import 'api_client.dart';
import 'token_storage.dart';

class AuthService {
  final ApiClient _apiClient;
  final TokenStorage _tokenStorage;

  AuthService({
    required ApiClient apiClient,
    required TokenStorage tokenStorage,
  })  : _apiClient = apiClient,
        _tokenStorage = tokenStorage;

  Future<void> setServerUrl(String url) async {
    final cleaned = url.trim().replaceAll(RegExp(r'/+$'), '');
    if (cleaned.isEmpty) return;
    AppConfig.apiBaseUrl = cleaned;
    await _tokenStorage.saveServerUrl(cleaned);
  }

  Future<UserProfile?> restoreSession() async {
    final token = await _tokenStorage.getAccessToken();
    if (token == null || token.isEmpty) {
      return null;
    }
    try {
      final json = await _apiClient.getJson('/api/users/me');
      return UserProfile.fromJson(json);
    } on ApiException {
      return null;
    }
  }

  Future<UserProfile> continueToApp() async {
    final deviceKey = await _tokenStorage.getOrCreateDeviceKey();
    final json = await _apiClient.postJson(
      '/api/auth/guest',
      body: {'deviceKey': deviceKey},
      authenticated: false,
    );

    await _tokenStorage.saveTokens(
      accessToken: json['accessToken'] as String,
      refreshToken: json['refreshToken'] as String,
    );

    return UserProfile.fromJson(json['user'] as Map<String, dynamic>);
  }

  Future<UserProfile> completeOnboarding({
    required bool adultConfirmed,
    required String displayName,
    required String instagramUsername,
  }) async {
    final json = await _apiClient.putJson(
      '/api/users/me/onboarding',
      body: {
        'adultConfirmed': adultConfirmed,
        'displayName': displayName.trim(),
        'instagramUsername': instagramUsername.trim().replaceFirst('@', ''),
      },
    );
    return UserProfile.fromJson(json);
  }

  Future<UserProfile> updateProfile({
    required String displayName,
    required String instagramUsername,
  }) async {
    final json = await _apiClient.patchJson(
      '/api/users/me/profile',
      body: {
        'displayName': displayName.trim(),
        'instagramUsername': instagramUsername.trim().replaceFirst('@', ''),
      },
    );
    return UserProfile.fromJson(json);
  }

  Future<void> signOut() async {
    await _tokenStorage.clear();
  }

  Future<void> deleteAccount() async {
    await _apiClient.deleteNoContent('/api/users/me');
    await _tokenStorage.clearAll();
  }
}
