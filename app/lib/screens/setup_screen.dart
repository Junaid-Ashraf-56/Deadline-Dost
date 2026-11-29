import 'dart:async';

import 'package:flutter/material.dart';

import '../core/native_bridge.dart';

class SetupScreen extends StatefulWidget {
  final NativeBridge bridge;
  final VoidCallback onSetupComplete;

  const SetupScreen({
    super.key,
    required this.bridge,
    required this.onSetupComplete,
  });

  @override
  State<SetupScreen> createState() => _SetupScreenState();
}

class _SetupScreenState extends State<SetupScreen> with WidgetsBindingObserver {
  Map<String, dynamic> _status = {};
  final _apiUrlController = TextEditingController();
  final _accessCodeController = TextEditingController();
  bool _saving = false;
  bool _editingSettings = false;
  Timer? _refreshTimer;
  Object? _statusError;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _loadStatus();
    // Refresh status periodically to detect permission changes
    _refreshTimer = Timer.periodic(
      const Duration(seconds: 2),
      (_) => _loadStatus(),
    );
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _refreshTimer?.cancel();
    _apiUrlController.dispose();
    _accessCodeController.dispose();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _loadStatus();
    }
  }

  Future<void> _loadStatus() async {
    try {
      final status = await widget.bridge.getStatus();
      if (!mounted) return;
      setState(() {
        _status = status;
        _statusError = null;
      });
    } catch (error) {
      if (mounted) setState(() => _statusError = error);
    }
  }

  bool get _listenerEnabled => _status['listenerEnabled'] == true;
  bool get _notificationPermission => _status['notificationPermission'] == true;
  bool get _exactAlarmPermission => _status['exactAlarmPermission'] == true;
  bool get _settingsConfigured => _status['settingsConfigured'] == true;
  String get _workerError => (_status['workerError'] as String? ?? '').trim();

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Deadline Dost Setup'),
        centerTitle: true,
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          const Text(
            'Complete these steps to get started:',
            style: TextStyle(fontSize: 16, fontWeight: FontWeight.w500),
          ),
          const SizedBox(height: 24),

          if (_statusError != null)
            Card(
              color: Theme.of(context).colorScheme.errorContainer,
              child: ListTile(
                leading: const Icon(Icons.error_outline),
                title: const Text('Could not read setup status'),
                subtitle: Text('$_statusError'),
                trailing: IconButton(
                  tooltip: 'Retry',
                  onPressed: _loadStatus,
                  icon: const Icon(Icons.refresh),
                ),
              ),
            ),

          // Step 1: Notification Access
          _buildStep(
            number: 1,
            title: 'Notification Access',
            subtitle: _listenerEnabled
                ? 'Enabled ✓'
                : 'Required to read WhatsApp notifications',
            done: _listenerEnabled,
            action: _listenerEnabled
                ? null
                : () => widget.bridge.openNotificationAccess(),
            actionLabel: 'Open Settings',
          ),

          const SizedBox(height: 16),

          if (_workerError.isNotEmpty)
            Card(
              color: Colors.red.shade50,
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Icon(Icons.error_outline, color: Colors.red),
                    const SizedBox(width: 8),
                    Expanded(child: Text(_workerError)),
                  ],
                ),
              ),
            ),

          // Step 2: Notification Permission
          _buildStep(
            number: 2,
            title: 'Notification Permission',
            subtitle: _notificationPermission
                ? 'Granted ✓'
                : 'Required for alarm notifications',
            done: _notificationPermission,
            action: _notificationPermission
                ? null
                : () async {
                    await widget.bridge.requestNotificationPermission();
                    _loadStatus();
                  },
            actionLabel: 'Grant Permission',
          ),

          const SizedBox(height: 16),

          _buildStep(
            number: 3,
            title: 'Exact Alarm Access',
            subtitle: _exactAlarmPermission
                ? 'Available for precise reminders ✓'
                : 'Not allowed; reminders may be delayed',
            done: _exactAlarmPermission,
            action: _exactAlarmPermission
                ? null
                : () => widget.bridge.openExactAlarmSettings(),
            actionLabel: 'Open Settings',
          ),

          const SizedBox(height: 16),

          _buildStep(
            number: 4,
            title: 'API Settings',
            subtitle: _settingsConfigured
                ? 'Configured ✓'
                : 'Enter your Lambda URL and access code',
            done: _settingsConfigured,
            action: _settingsConfigured && !_editingSettings
                ? () => setState(() => _editingSettings = true)
                : null,
            actionLabel: 'Edit',
          ),

          if (!_settingsConfigured || _editingSettings) ...[
            const SizedBox(height: 8),
            Padding(
              padding: const EdgeInsets.only(left: 48),
              child: Column(
                children: [
                  TextField(
                    controller: _apiUrlController,
                    decoration: const InputDecoration(
                      labelText: 'API URL',
                      hintText: 'https://...lambda-url...',
                      border: OutlineInputBorder(),
                    ),
                    keyboardType: TextInputType.url,
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    controller: _accessCodeController,
                    decoration: const InputDecoration(
                      labelText: 'Access Code',
                      border: OutlineInputBorder(),
                    ),
                    obscureText: true,
                  ),
                  if (_settingsConfigured)
                    const Padding(
                      padding: EdgeInsets.only(top: 8),
                      child: Text(
                        'Enter both values again to replace the saved settings.',
                      ),
                    ),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      FilledButton(
                        onPressed: _saving ? null : _saveSettings,
                        child: _saving
                            ? const SizedBox(
                                width: 20,
                                height: 20,
                                child: CircularProgressIndicator(
                                  strokeWidth: 2,
                                ),
                              )
                            : const Text('Save settings'),
                      ),
                      if (_settingsConfigured) ...[
                        const SizedBox(width: 8),
                        TextButton(
                          onPressed: _saving
                              ? null
                              : () => setState(() {
                                  _editingSettings = false;
                                  _apiUrlController.clear();
                                  _accessCodeController.clear();
                                }),
                          child: const Text('Cancel'),
                        ),
                      ],
                    ],
                  ),
                ],
              ),
            ),
          ],

          const SizedBox(height: 16),

          Card(
            child: ListTile(
              leading: const Icon(Icons.alarm),
              title: const Text('Test alarm'),
              subtitle: const Text('Schedule a notification in 5 seconds'),
              trailing: FilledButton(
                onPressed: () async {
                  try {
                    await widget.bridge.scheduleTestAlarm(5);
                    if (!context.mounted) return;
                    ScaffoldMessenger.of(context).showSnackBar(
                      const SnackBar(content: Text('Test alarm scheduled')),
                    );
                  } catch (e) {
                    if (!context.mounted) return;
                    ScaffoldMessenger.of(context).showSnackBar(
                      SnackBar(content: Text('Could not schedule alarm: $e')),
                    );
                  }
                },
                child: const Text('Test'),
              ),
            ),
          ),

          const SizedBox(height: 16),

          // Info card about restricted settings
          Card(
            color: Colors.amber.shade50,
            child: const Padding(
              padding: EdgeInsets.all(12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    '⚠️ Restricted Settings (Android 13+)',
                    style: TextStyle(fontWeight: FontWeight.bold),
                  ),
                  SizedBox(height: 4),
                  Text(
                    'If notification access toggle is greyed out:\n'
                    '1. Long-press the app icon → App info\n'
                    '2. Tap ⋮ menu → Allow restricted settings\n'
                    '3. Return here and try again',
                    style: TextStyle(fontSize: 13),
                  ),
                ],
              ),
            ),
          ),

          const SizedBox(height: 24),

          if (_listenerEnabled &&
              _notificationPermission &&
              _settingsConfigured)
            FilledButton.icon(
              onPressed: widget.onSetupComplete,
              icon: const Icon(Icons.check),
              label: const Text('Continue to App'),
            ),
        ],
      ),
    );
  }

  Widget _buildStep({
    required int number,
    required String title,
    required String subtitle,
    required bool done,
    VoidCallback? action,
    String? actionLabel,
  }) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        CircleAvatar(
          radius: 16,
          backgroundColor: done ? Colors.green : Colors.grey.shade300,
          child: done
              ? const Icon(Icons.check, size: 18, color: Colors.white)
              : Text('$number', style: const TextStyle(color: Colors.black87)),
        ),
        const SizedBox(width: 16),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                title,
                style: const TextStyle(
                  fontSize: 16,
                  fontWeight: FontWeight.w600,
                ),
              ),
              const SizedBox(height: 2),
              Text(
                subtitle,
                style: TextStyle(color: Colors.grey.shade600, fontSize: 14),
              ),
              if (action != null) ...[
                const SizedBox(height: 8),
                OutlinedButton(
                  onPressed: action,
                  child: Text(actionLabel ?? 'Enable'),
                ),
              ],
            ],
          ),
        ),
      ],
    );
  }

  Future<void> _saveSettings() async {
    final url = _apiUrlController.text.trim();
    final code = _accessCodeController.text.trim();
    if (url.isEmpty || code.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Please fill in both fields')),
      );
      return;
    }
    setState(() => _saving = true);
    try {
      await widget.bridge.saveSettings(apiUrl: url, accessCode: code);
      _editingSettings = false;
      _apiUrlController.clear();
      _accessCodeController.clear();
      await _loadStatus();
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text('Error: $e')));
      }
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }
}
