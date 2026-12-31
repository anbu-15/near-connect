import 'package:google_sign_in/google_sign_in.dart';
import '../config/app_config.dart';
import '../models/user_profile.dart';
import 'api_client.dart';
import 'token_storage.dart';

class AuthService {
  final ApiClient _apiClient;
  final TokenStorage _tokenStorage;
  final GoogleSignIn _googleSignIn;

  AuthService({
    required ApiClient apiClient,
    required TokenStorage tokenStorage,
  })  : _apiClient = apiClient,
        _tokenStorage = tokenStorage,
        _googleSignIn = GoogleSignIn(
          scopes: const ['email'],
          serverClientId: AppConfig.googleServerClientId.isEmpty
              ? null
              : AppConfig.googleServerClientId,
        );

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

  Future<UserProfile> signInWithGoogle() async {
    final account = await _googleSignIn.signIn();
    if (account == null) {
      throw const ApiException(
        statusCode: 400,
        code: 'SIGN_IN_CANCELED',
        message: 'Google Sign-In was canceled.',
      );
    }
    final auth = await account.authentication;
    final idToken = auth.idToken;
    if (idToken == null || idToken.isEmpty) {
      throw const ApiException(
        statusCode: 400,
        code: 'MISSING_ID_TOKEN',
        message:
            'Missing Google ID token. Configure GOOGLE_SERVER_CLIENT_ID in Firebase/Google Cloud.',
      );
    }

    final json = await _apiClient.postJson(
      '/api/auth/google',
      body: {'idToken': idToken},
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
    try {
      await _googleSignIn.signOut();
    } catch (_) {}
    await _tokenStorage.clear();
  }

  Future<void> deleteAccount() async {
    await _apiClient.deleteNoContent('/api/users/me');
    await signOut();
  }
}
