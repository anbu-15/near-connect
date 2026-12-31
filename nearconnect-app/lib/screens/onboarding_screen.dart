import 'package:flutter/material.dart';
import '../models/user_profile.dart';
import '../services/api_client.dart';
import '../services/auth_service.dart';

class OnboardingScreen extends StatefulWidget {
  final AuthService authService;
  final ValueChanged<UserProfile> onCompleted;
  final VoidCallback onSignedOut;

  const OnboardingScreen({
    super.key,
    required this.authService,
    required this.onCompleted,
    required this.onSignedOut,
  });

  @override
  State<OnboardingScreen> createState() => _OnboardingScreenState();
}

class _OnboardingScreenState extends State<OnboardingScreen> {
  final _formKey = GlobalKey<FormState>();
  final _displayNameController = TextEditingController();
  final _instagramController = TextEditingController();
  bool _adultConfirmed = false;
  bool _submitting = false;
  String? _error;

  @override
  void dispose() {
    _displayNameController.dispose();
    _instagramController.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (!_adultConfirmed) {
      setState(() => _error = 'You must confirm that you are 18 or older.');
      return;
    }
    if (!(_formKey.currentState?.validate() ?? false)) return;

    setState(() {
      _submitting = true;
      _error = null;
    });

    try {
      final profile = await widget.authService.completeOnboarding(
        adultConfirmed: _adultConfirmed,
        displayName: _displayNameController.text,
        instagramUsername: _instagramController.text,
      );
      if (mounted) widget.onCompleted(profile);
    } on ApiException catch (e) {
      setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Complete Your Profile'),
        actions: [
          TextButton(
            onPressed: _submitting
                ? null
                : () async {
                    await widget.authService.signOut();
                    widget.onSignedOut();
                  },
            child: const Text('Sign out'),
          ),
        ],
      ),
      body: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(24),
          child: Form(
            key: _formKey,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  'Your display name is visible to nearby NearConnect users when you turn Discoverable on. Your Instagram handle stays hidden until you both accept.',
                  style: Theme.of(context).textTheme.bodyMedium,
                ),
                const SizedBox(height: 20),
                TextFormField(
                  controller: _displayNameController,
                  maxLength: 40,
                  decoration: const InputDecoration(
                    labelText: 'Display Name',
                    border: OutlineInputBorder(),
                  ),
                  validator: (val) {
                    final v = val?.trim() ?? '';
                    if (v.length < 2) {
                      return 'Enter at least 2 characters';
                    }
                    return null;
                  },
                ),
                const SizedBox(height: 16),
                TextFormField(
                  controller: _instagramController,
                  maxLength: 30,
                  autocorrect: false,
                  decoration: const InputDecoration(
                    labelText: 'Instagram Username',
                    prefixText: '@',
                    border: OutlineInputBorder(),
                  ),
                  validator: (val) {
                    final v = (val ?? '').trim().replaceFirst('@', '');
                    if (!RegExp(r'^[a-zA-Z0-9._]{1,30}$').hasMatch(v)) {
                      return 'Use letters, numbers, dots, or underscores only';
                    }
                    return null;
                  },
                ),
                const SizedBox(height: 12),
                CheckboxListTile(
                  value: _adultConfirmed,
                  onChanged: (v) =>
                      setState(() => _adultConfirmed = v ?? false),
                  contentPadding: EdgeInsets.zero,
                  title: const Text('I confirm that I am 18 years or older'),
                ),
                if (_error != null) ...[
                  const SizedBox(height: 8),
                  Text(
                    _error!,
                    style:
                        TextStyle(color: Theme.of(context).colorScheme.error),
                  ),
                ],
                const SizedBox(height: 20),
                FilledButton(
                  onPressed: _submitting ? null : _submit,
                  child: Text(_submitting ? 'Saving...' : 'Continue'),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
