import 'package:flutter/material.dart';
import 'package:flutter_foreground_task/flutter_foreground_task.dart';
import '../models/user_profile.dart';
import '../services/auth_service.dart';
import '../services/discovery_controller.dart';
import 'connections_screen.dart';
import 'nearby_screen.dart';
import 'settings_screen.dart';

class HomeShell extends StatefulWidget {
  final UserProfile profile;
  final AuthService authService;
  final DiscoveryController controller;
  final ValueChanged<UserProfile> onProfileUpdated;
  final VoidCallback onSignedOut;

  const HomeShell({
    super.key,
    required this.profile,
    required this.authService,
    required this.controller,
    required this.onProfileUpdated,
    required this.onSignedOut,
  });

  @override
  State<HomeShell> createState() => _HomeShellState();
}

class _HomeShellState extends State<HomeShell> {
  int _tabIndex = 0;

  @override
  void initState() {
    super.initState();
    widget.controller.refreshConnections();
  }

  @override
  Widget build(BuildContext context) {
    final pages = [
      NearbyScreen(controller: widget.controller),
      ConnectionsScreen(controller: widget.controller),
      SettingsScreen(
        profile: widget.profile,
        authService: widget.authService,
        controller: widget.controller,
        onProfileUpdated: widget.onProfileUpdated,
        onSignedOut: widget.onSignedOut,
      ),
    ];

    return WithForegroundTask(
      child: Scaffold(
        appBar: AppBar(title: const Text('NearConnect')),
        body: pages[_tabIndex],
        bottomNavigationBar: ListenableBuilder(
          listenable: widget.controller,
          builder: (context, _) {
            final pendingCount = widget.controller.incomingRequests.length;
            return NavigationBar(
              selectedIndex: _tabIndex,
              onDestinationSelected: (idx) {
                setState(() => _tabIndex = idx);
                if (idx == 1) {
                  widget.controller.refreshConnections();
                }
              },
              destinations: [
                const NavigationDestination(
                  icon: Icon(Icons.bluetooth_searching),
                  label: 'Nearby',
                ),
                NavigationDestination(
                  icon: Badge(
                    isLabelVisible: pendingCount > 0,
                    label: Text('$pendingCount'),
                    child: const Icon(Icons.people_outline),
                  ),
                  label: 'Connections',
                ),
                const NavigationDestination(
                  icon: Icon(Icons.shield_outlined),
                  label: 'Safety',
                ),
              ],
            );
          },
        ),
      ),
    );
  }
}
