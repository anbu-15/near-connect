import 'package:flutter/material.dart';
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
              margin: const EdgeInsets.all(16),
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
