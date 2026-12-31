import 'package:flutter/material.dart';
import 'config/app_config.dart';
import 'models/user_profile.dart';
import 'screens/home_shell.dart';
import 'screens/login_screen.dart';
import 'screens/onboarding_screen.dart';
import 'services/api_client.dart';
import 'services/auth_service.dart';
import 'services/ble_transport.dart';
import 'services/discovery_controller.dart';
import 'services/foreground_discovery_service.dart';
import 'services/permission_service.dart';
import 'services/push_notification_service.dart';
import 'services/token_storage.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const NearConnectApp());
}

class NearConnectApp extends StatefulWidget {
  const NearConnectApp({super.key});

  @override
  State<NearConnectApp> createState() => _NearConnectAppState();
}

class _NearConnectAppState extends State<NearConnectApp> {
  late final TokenStorage _tokenStorage;
  late final ApiClient _apiClient;
  late final AuthService _authService;
  late final BleTransport _bleTransport;
  late final ForegroundDiscoveryService _foregroundService;
  late final PermissionService _permissionService;
  late final PushNotificationService _pushService;
  late final DiscoveryController _discoveryController;

  bool _initializing = true;
  UserProfile? _profile;

  @override
  void initState() {
    super.initState();
    _tokenStorage = TokenStorage();
    _apiClient = ApiClient(tokenStorage: _tokenStorage);
    _authService = AuthService(
      apiClient: _apiClient,
      tokenStorage: _tokenStorage,
    );
    _bleTransport = FlutterBleTransport();
    _foregroundService = ForegroundDiscoveryService();
    _permissionService = PermissionService();
    _pushService = PushNotificationService(apiClient: _apiClient);
    _discoveryController = DiscoveryController(
      apiClient: _apiClient,
      bleTransport: _bleTransport,
      foregroundService: _foregroundService,
      permissionService: _permissionService,
      pushService: _pushService,
    );
    _bootstrap();
  }

  Future<void> _bootstrap() async {
    try {
      final savedUrl = await _tokenStorage.getServerUrl();
      if (savedUrl != null && savedUrl.isNotEmpty) {
        AppConfig.apiBaseUrl = savedUrl;
      }
      await _pushService.initialize();
      final session = await _authService.restoreSession();
      if (session != null) {
        await _pushService.syncFcmToken();
      }
      if (mounted) {
        _profile = session;
      }
    } catch (_) {
      // Fall back to LoginScreen if startup initialization fails.
    } finally {
      if (mounted) {
        setState(() => _initializing = false);
      }
    }
  }

  @override
  void dispose() {
    _discoveryController.dispose();
    _pushService.dispose();
    _bleTransport.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'NearConnect',
      theme: ThemeData(
        colorSchemeSeed: Colors.indigo,
        useMaterial3: true,
      ),
      home: _buildHome(),
    );
  }

  Widget _buildHome() {
    if (_initializing) {
      return const Scaffold(
        body: Center(child: CircularProgressIndicator()),
      );
    }

    final profile = _profile;
    if (profile == null) {
      return LoginScreen(
        authService: _authService,
        onSignedIn: (signedIn) async {
          await _pushService.syncFcmToken();
          if (mounted) setState(() => _profile = signedIn);
        },
      );
    }

    if (!profile.onboardingComplete) {
      return OnboardingScreen(
        authService: _authService,
        onCompleted: (updated) => setState(() => _profile = updated),
        onSignedOut: () => setState(() => _profile = null),
      );
    }

    return HomeShell(
      profile: profile,
      authService: _authService,
      controller: _discoveryController,
      onProfileUpdated: (updated) => setState(() => _profile = updated),
      onSignedOut: () => setState(() => _profile = null),
    );
  }
}
