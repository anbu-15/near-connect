import 'package:flutter/material.dart';
import '../models/user_profile.dart';
import '../services/api_client.dart';
import '../services/auth_service.dart';
import '../services/discovery_controller.dart';

class SettingsScreen extends StatefulWidget {
  final UserProfile profile;
  final AuthService authService;
  final DiscoveryController controller;
  final ValueChanged<UserProfile> onProfileUpdated;
  final VoidCallback onSignedOut;

  const SettingsScreen({
    super.key,
    required this.profile,
    required this.authService,
    required this.controller,
    required this.onProfileUpdated,
    required this.onSignedOut,
  });

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  late final TextEditingController _nameCtrl;
  late final TextEditingController _igCtrl;
  bool _saving = false;

  @override
  void initState() {
    super.initState();
    _nameCtrl = TextEditingController(text: widget.profile.displayName);
    _igCtrl = TextEditingController(text: widget.profile.instagramUsername);
    widget.controller.refreshBlockedUsers();
  }

  @override
  void dispose() {
    _nameCtrl.dispose();
    _igCtrl.dispose();
    super.dispose();
  }

  Future<void> _saveProfile() async {
    setState(() => _saving = true);
    try {
      final updated = await widget.authService.updateProfile(
        displayName: _nameCtrl.text,
        instagramUsername: _igCtrl.text,
      );
      widget.onProfileUpdated(updated);
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Profile updated')),
        );
      }
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(e.message)),
        );
      }
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  Future<void> _confirmDeleteAccount() async {
    final confirm = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Delete Account?'),
        content: const Text(
          'This permanently deletes your profile, connections, blocks, and active discovery tokens.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('Cancel'),
          ),
          FilledButton(
            style: FilledButton.styleFrom(
              backgroundColor: Theme.of(ctx).colorScheme.error,
            ),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Delete Forever'),
          ),
        ],
      ),
    );
    if (confirm != true) return;

    await widget.controller.forceStopLocal();
    await widget.authService.deleteAccount();
    if (mounted) widget.onSignedOut();
  }

  @override
  Widget build(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text('Profile', style: Theme.of(context).textTheme.titleMedium),
        const SizedBox(height: 12),
        TextField(
          controller: _nameCtrl,
          maxLength: 40,
          decoration: const InputDecoration(
            labelText: 'Display Name',
            border: OutlineInputBorder(),
          ),
        ),
        const SizedBox(height: 12),
        TextField(
          controller: _igCtrl,
          maxLength: 30,
          decoration: const InputDecoration(
            labelText: 'Instagram Username',
            prefixText: '@',
            border: OutlineInputBorder(),
          ),
        ),
        const SizedBox(height: 8),
        FilledButton(
          onPressed: _saving ? null : _saveProfile,
          child: Text(_saving ? 'Saving...' : 'Save Changes'),
        ),
        const Divider(height: 36),
        Text('Blocked Users', style: Theme.of(context).textTheme.titleMedium),
        const SizedBox(height: 8),
        ListenableBuilder(
          listenable: widget.controller,
          builder: (context, _) {
            final blocked = widget.controller.blockedUsers;
            if (blocked.isEmpty) {
              return const Text('No blocked users.');
            }
            return Column(
              children: blocked
                  .map(
                    (b) => ListTile(
                      contentPadding: EdgeInsets.zero,
                      title: Text(b.displayName),
                      trailing: TextButton(
                        onPressed: () => widget.controller.unblockUser(b.userId),
                        child: const Text('Unblock'),
                      ),
                    ),
                  )
                  .toList(),
            );
          },
        ),
        const Divider(height: 36),
        OutlinedButton.icon(
          onPressed: () async {
            await widget.controller.forceStopLocal();
            await widget.authService.signOut();
            if (mounted) widget.onSignedOut();
          },
          icon: const Icon(Icons.logout),
          label: const Text('Sign Out'),
        ),
        const SizedBox(height: 12),
        TextButton.icon(
          style: TextButton.styleFrom(
            foregroundColor: Theme.of(context).colorScheme.error,
          ),
          onPressed: _confirmDeleteAccount,
          icon: const Icon(Icons.delete_forever),
          label: const Text('Delete Account'),
        ),
      ],
    );
  }
}
