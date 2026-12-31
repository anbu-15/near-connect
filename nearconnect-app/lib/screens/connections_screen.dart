import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';
import '../services/discovery_controller.dart';

class ConnectionsScreen extends StatelessWidget {
  final DiscoveryController controller;

  const ConnectionsScreen({super.key, required this.controller});

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: controller,
      builder: (context, _) {
        final incoming = controller.incomingRequests;
        final matches = controller.matches;

        return RefreshIndicator(
          onRefresh: controller.refreshConnections,
          child: ListView(
            padding: const EdgeInsets.all(16),
            children: [
              Text(
                'Incoming Requests (${incoming.length})',
                style: Theme.of(context).textTheme.titleMedium,
              ),
              const SizedBox(height: 8),
              if (incoming.isEmpty)
                const Card(
                  child: Padding(
                    padding: EdgeInsets.all(16),
                    child: Text('No pending connection requests.'),
                  ),
                )
              else
                ...incoming.map(
                  (req) => Card(
                    child: ListTile(
                      title: Text(req.senderDisplayName),
                      subtitle: const Text('Wants to share Instagram handles'),
                      trailing: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          IconButton(
                            tooltip: 'Decline',
                            icon: const Icon(Icons.close, color: Colors.red),
                            onPressed: () =>
                                controller.respondToRequest(req.requestId, false),
                          ),
                          IconButton(
                            tooltip: 'Accept',
                            icon: const Icon(Icons.check, color: Colors.green),
                            onPressed: () =>
                                controller.respondToRequest(req.requestId, true),
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              const SizedBox(height: 24),
              Text(
                'Connected (${matches.length})',
                style: Theme.of(context).textTheme.titleMedium,
              ),
              const SizedBox(height: 8),
              if (matches.isEmpty)
                const Card(
                  child: Padding(
                    padding: EdgeInsets.all(16),
                    child: Text(
                      'Instagram usernames appear here only after both users accept.',
                    ),
                  ),
                )
              else
                ...matches.map(
                  (match) => Card(
                    child: ListTile(
                      title: Text(match.displayName),
                      subtitle: Text('@${match.instagramUsername}'),
                      trailing: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          FilledButton.tonalIcon(
                            icon: const Icon(Icons.open_in_new, size: 18),
                            label: const Text('Open Instagram'),
                            onPressed: () async {
                              await launchUrl(
                                match.instagramProfileUri,
                                mode: LaunchMode.externalApplication,
                              );
                            },
                          ),
                          PopupMenuButton<String>(
                            onSelected: (action) async {
                              if (action == 'block') {
                                await controller.blockUser(match.userId);
                              }
                            },
                            itemBuilder: (_) => const [
                              PopupMenuItem(
                                value: 'block',
                                child: Text('Block & remove'),
                              ),
                            ],
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
            ],
          ),
        );
      },
    );
  }
}
