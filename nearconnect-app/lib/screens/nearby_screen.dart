import 'dart:async';
import 'package:flutter/material.dart';
import 'package:qr_flutter/qr_flutter.dart';
import 'package:share_plus/share_plus.dart';
import '../models/nearby_user.dart';
import '../models/safety_models.dart';
import '../services/discovery_controller.dart';

class NearbyScreen extends StatelessWidget {
  final DiscoveryController controller;

  const NearbyScreen({super.key, required this.controller});

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: controller,
      builder: (context, _) {
        final users = controller.nearbyUsers;
        return Column(
          children: [
            Card(
              margin: const EdgeInsets.fromLTRB(16, 16, 16, 8),
              child: SwitchListTile(
                value: controller.discoverable,
                onChanged: controller.busy
                    ? null
                    : (val) => controller.setDiscoverable(val),
                title: const Text('Discoverable'),
                subtitle: Text(
                  controller.discoverable
                      ? 'Broadcasting temporary BLE ID (rotates every 15 min)'
                      : 'Off by default · Turn on to find nearby users',
                ),
                secondary: Icon(
                  controller.discoverable
                      ? Icons.bluetooth_connected
                      : Icons.bluetooth_disabled,
                ),
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
              child: OutlinedButton.icon(
                onPressed: () => _showQuickInviteSheet(context),
                icon: const Icon(Icons.qr_code_2_rounded),
                label: const Text('Share QR / Quick Share (No App Needed)'),
                style: OutlinedButton.styleFrom(
                  minimumSize: const Size.fromHeight(46),
                ),
              ),
            ),
            if (controller.errorMessage != null)
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: MaterialBanner(
                  content: Text(controller.errorMessage!),
                  actions: [
                    TextButton(
                      onPressed: controller.clearError,
                      child: const Text('Dismiss'),
                    ),
                  ],
                ),
              ),
            Expanded(
              child: !controller.discoverable
                  ? const Center(
                      child: Padding(
                        padding: EdgeInsets.all(32),
                        child: Text(
                          'Turn on Discoverable to scan for nearby NearConnect users. Discovery keeps running even with the screen off.',
                          textAlign: TextAlign.center,
                        ),
                      ),
                    )
                  : users.isEmpty
                      ? const Center(
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              CircularProgressIndicator(),
                              SizedBox(height: 16),
                              Text('Scanning nearby via Bluetooth...'),
                            ],
                          ),
                        )
                      : ListView.separated(
                          padding: const EdgeInsets.symmetric(horizontal: 16),
                          itemCount: users.length,
                          separatorBuilder: (_, __) => const SizedBox(height: 8),
                          itemBuilder: (context, index) => _NearbyUserCard(
                            user: users[index],
                            controller: controller,
                          ),
                        ),
            ),
          ],
        );
      },
    );
  }

  Future<void> _showQuickInviteSheet(BuildContext context) async {
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (ctx) => _QuickInviteSheet(controller: controller),
    );
  }
}

class _QuickInviteSheet extends StatefulWidget {
  final DiscoveryController controller;

  const _QuickInviteSheet({required this.controller});

  @override
  State<_QuickInviteSheet> createState() => _QuickInviteSheetState();
}

class _QuickInviteSheetState extends State<_QuickInviteSheet> {
  String? _inviteUrl;
  String? _error;
  bool _loading = true;
  int _initialMatchCount = 0;
  Timer? _pollTimer;

  @override
  void initState() {
    super.initState();
    _initialMatchCount = widget.controller.matches.length;
    _generate();
    _pollTimer = Timer.periodic(const Duration(seconds: 3), (_) async {
      await widget.controller.refreshConnections();
      if (!mounted) return;
      if (widget.controller.matches.length > _initialMatchCount) {
        _pollTimer?.cancel();
        Navigator.of(context).pop();
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text('Connected! Check the Connections tab for Instagram.'),
          ),
        );
      }
    });
  }

  @override
  void dispose() {
    _pollTimer?.cancel();
    super.dispose();
  }

  Future<void> _generate() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final result = await widget.controller.createWebInvite();
      if (mounted) {
        setState(() {
          _inviteUrl = result.inviteUrl;
          _loading = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _error = e.toString();
          _loading = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(24, 20, 24, 24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(
              'Connect Without App',
              style: Theme.of(context).textTheme.titleLarge,
            ),
            const SizedBox(height: 8),
            const Text(
              'Ask the other person to scan this QR code or send via Quick Share. Expires in 15 min.',
              textAlign: TextAlign.center,
            ),
            const SizedBox(height: 20),
            if (_loading)
              const Padding(
                padding: EdgeInsets.all(32),
                child: CircularProgressIndicator(),
              )
            else if (_error != null) ...[
              Text(
                _error!,
                style: TextStyle(color: Theme.of(context).colorScheme.error),
                textAlign: TextAlign.center,
              ),
              const SizedBox(height: 12),
              FilledButton(onPressed: _generate, child: const Text('Retry')),
            ] else if (_inviteUrl != null) ...[
              Container(
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: Colors.white,
                  borderRadius: BorderRadius.circular(16),
                ),
                child: QrImageView(
                  data: _inviteUrl!,
                  size: 200,
                ),
              ),
              const SizedBox(height: 16),
              SelectableText(
                _inviteUrl!,
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.bodySmall,
              ),
              const SizedBox(height: 16),
              Row(
                children: [
                  Expanded(
                    child: OutlinedButton.icon(
                      onPressed: _generate,
                      icon: const Icon(Icons.refresh),
                      label: const Text('New Code'),
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: FilledButton.icon(
                      onPressed: () => Share.share(
                        'Connect with me on NearConnect: $_inviteUrl',
                      ),
                      icon: const Icon(Icons.share),
                      label: const Text('Quick Share'),
                    ),
                  ),
                ],
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class _NearbyUserCard extends StatelessWidget {
  final NearbyUser user;
  final DiscoveryController controller;

  const _NearbyUserCard({
    required this.user,
    required this.controller,
  });

  @override
  Widget build(BuildContext context) {
    final isNear = user.proximity == ProximityBand.near;
    return Card(
      child: ListTile(
        leading: CircleAvatar(
          child: Text(
            user.displayName.isNotEmpty
                ? user.displayName[0].toUpperCase()
                : '?',
          ),
        ),
        title: Text(user.displayName),
        subtitle: Row(
          children: [
            Icon(
              isNear ? Icons.near_me : Icons.radar,
              size: 14,
              color: isNear ? Colors.green : Colors.orange,
            ),
            const SizedBox(width: 4),
            Text(isNear ? 'Near' : 'Far'),
          ],
        ),
        trailing: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (user.connectionActiveOrPending)
              const Chip(label: Text('Requested'))
            else
              FilledButton(
                onPressed: () async {
                  final err = await controller.sendConnectRequest(user.userId);
                  if (!context.mounted) return;
                  ScaffoldMessenger.of(context).showSnackBar(
                    SnackBar(
                      content: Text(
                        err ?? 'Connection request sent to ${user.displayName}',
                      ),
                    ),
                  );
                },
                child: const Text('Connect'),
              ),
            PopupMenuButton<String>(
              onSelected: (action) async {
                if (action == 'block') {
                  await controller.blockUser(user.userId);
                  if (context.mounted) {
                    ScaffoldMessenger.of(context).showSnackBar(
                      SnackBar(content: Text('Blocked ${user.displayName}')),
                    );
                  }
                } else if (action == 'report') {
                  await _showReportDialog(context, controller, user);
                }
              },
              itemBuilder: (_) => const [
                PopupMenuItem(value: 'block', child: Text('Block user')),
                PopupMenuItem(value: 'report', child: Text('Report user')),
              ],
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _showReportDialog(
    BuildContext context,
    DiscoveryController controller,
    NearbyUser user,
  ) async {
    ReportReason selected = ReportReason.harassment;
    final detailsController = TextEditingController();

    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: Text('Report ${user.displayName}'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              DropdownButtonFormField<ReportReason>(
                value: selected,
                items: ReportReason.values
                    .map((r) => DropdownMenuItem(value: r, child: Text(r.label)))
                    .toList(),
                onChanged: (val) {
                  if (val != null) setState(() => selected = val);
                },
              ),
              const SizedBox(height: 12),
              TextField(
                controller: detailsController,
                maxLines: 3,
                maxLength: 500,
                decoration: const InputDecoration(
                  labelText: 'Optional details',
                  border: OutlineInputBorder(),
                ),
              ),
            ],
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('Cancel'),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('Submit'),
            ),
          ],
        ),
      ),
    );

    if (confirmed == true) {
      await controller.reportUser(
        reportedUserId: user.userId,
        reason: selected,
        details: detailsController.text,
      );
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Report submitted. Thank you.')),
        );
      }
    }
    detailsController.dispose();
  }
}
