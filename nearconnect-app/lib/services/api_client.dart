import 'dart:convert';
import 'package:http/http.dart' as http;
import '../config/app_config.dart';
import 'token_storage.dart';

class ApiException implements Exception {
  final int statusCode;
  final String code;
  final String message;

  const ApiException({
    required this.statusCode,
    required this.code,
    required this.message,
  });

  @override
  String toString() => message;
}

class ApiClient {
  final TokenStorage _tokenStorage;
  final http.Client _http;
  Future<bool>? _refreshFuture;

  ApiClient({
    required TokenStorage tokenStorage,
    http.Client? httpClient,
  })  : _tokenStorage = tokenStorage,
        _http = httpClient ?? http.Client();

  Future<Map<String, dynamic>> getJson(String path) =>
      _requestJson('GET', path);

  Future<Map<String, dynamic>> postJson(
    String path, {
    Map<String, dynamic>? body,
    bool authenticated = true,
  }) =>
      _requestJson('POST', path, body: body, authenticated: authenticated);

  Future<Map<String, dynamic>> putJson(
    String path, {
    Map<String, dynamic>? body,
  }) =>
      _requestJson('PUT', path, body: body);

  Future<Map<String, dynamic>> patchJson(
    String path, {
    Map<String, dynamic>? body,
  }) =>
      _requestJson('PATCH', path, body: body);

  Future<void> putNoContent(String path, {Map<String, dynamic>? body}) async {
    await _send('PUT', path, body: body, authenticated: true);
  }

  Future<void> postNoContent(String path, {Map<String, dynamic>? body}) async {
    await _send('POST', path, body: body, authenticated: true);
  }

  Future<void> deleteNoContent(String path) async {
    await _send('DELETE', path, authenticated: true);
  }

  Future<Map<String, dynamic>> _requestJson(
    String method,
    String path, {
    Map<String, dynamic>? body,
    bool authenticated = true,
  }) async {
    final response = await _send(
      method,
      path,
      body: body,
      authenticated: authenticated,
    );
    if (response.body.isEmpty) {
      return const {};
    }
    return jsonDecode(response.body) as Map<String, dynamic>;
  }

  Future<http.Response> _send(
    String method,
    String path, {
    Map<String, dynamic>? body,
    required bool authenticated,
    bool allowRefresh = true,
  }) async {
    final uri = Uri.parse('${AppConfig.apiBaseUrl}$path');
    final headers = <String, String>{
      'Content-Type': 'application/json',
      'Accept': 'application/json',
    };

    if (authenticated) {
      final token = await _tokenStorage.getAccessToken();
      if (token != null && token.isNotEmpty) {
        headers['Authorization'] = 'Bearer $token';
      }
    }

    final encodedBody = body != null ? jsonEncode(body) : null;
    late http.Response response;

    switch (method) {
      case 'GET':
        response = await _http.get(uri, headers: headers);
        break;
      case 'POST':
        response = await _http.post(uri, headers: headers, body: encodedBody);
        break;
      case 'PUT':
        response = await _http.put(uri, headers: headers, body: encodedBody);
        break;
      case 'PATCH':
        response = await _http.patch(uri, headers: headers, body: encodedBody);
        break;
      case 'DELETE':
        response = await _http.delete(uri, headers: headers);
        break;
      default:
        throw UnsupportedError('Unsupported HTTP method: $method');
    }

    if (response.statusCode == 401 && authenticated && allowRefresh) {
      final refreshed = await _tryRefresh();
      if (refreshed) {
        return _send(
          method,
          path,
          body: body,
          authenticated: true,
          allowRefresh: false,
        );
      }
    }

    if (response.statusCode >= 200 && response.statusCode < 300) {
      return response;
    }

    String code = 'HTTP_${response.statusCode}';
    String message = 'Request failed (${response.statusCode})';
    if (response.body.isNotEmpty) {
      try {
        final decoded = jsonDecode(response.body) as Map<String, dynamic>;
        code = (decoded['code'] as String?) ?? code;
        message = (decoded['message'] as String?) ?? message;
        final fields = decoded['fields'];
        if (fields is Map && fields.isNotEmpty) {
          message = fields.values.first.toString();
        }
      } catch (_) {
        // Ignore malformed error body and fall back to status code.
      }
    }

    throw ApiException(
      statusCode: response.statusCode,
      code: code,
      message: message,
    );
  }

  Future<bool> _tryRefresh() async {
    _refreshFuture ??= _performRefresh();
    try {
      return await _refreshFuture!;
    } finally {
      _refreshFuture = null;
    }
  }

  Future<bool> _performRefresh() async {
    final refreshToken = await _tokenStorage.getRefreshToken();
    if (refreshToken == null || refreshToken.isEmpty) {
      return false;
    }
    try {
      final uri = Uri.parse('${AppConfig.apiBaseUrl}/api/auth/refresh');
      final response = await _http.post(
        uri,
        headers: const {'Content-Type': 'application/json'},
        body: jsonEncode({'refreshToken': refreshToken}),
      );
      if (response.statusCode == 200) {
        final json = jsonDecode(response.body) as Map<String, dynamic>;
        await _tokenStorage.saveTokens(
          accessToken: json['accessToken'] as String,
          refreshToken: json['refreshToken'] as String,
        );
        return true;
      }
    } catch (_) {
      // Refresh failed; caller will receive the original 401.
    }
    await _tokenStorage.clear();
    return false;
  }
}
