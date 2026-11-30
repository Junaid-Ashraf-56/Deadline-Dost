import 'dart:async';

import 'package:flutter/material.dart';

import '../core/native_bridge.dart';
import '../widgets/app_components.dart';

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
  bool get _apiConfigured => _status['apiConfigured'] == true;
  String get _workerError => (_status['workerError'] as String? ?? '').trim();

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Deadline Dost Setup')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          const AppSectionHeader(
            title: 'Get started',
            subtitle: 'A few permissions help Deadline Dost work reliably.',
          ),
          const SizedBox(height: 20),

          if (_statusError != null)
            AppInfoBanner(
              message: 'Could not read setup status: $_statusError',
              icon: Icons.error_outline,
              isError: true,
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
            AppInfoBanner(
              message: _workerError,
              icon: Icons.error_outline,
              isError: true,
              actionLabel: 'Retry',
              onAction: _retryMessages,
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
            title: 'Message extraction',
            subtitle: _apiConfigured
                ? 'Ready to process messages automatically'
                : 'The extraction service is not configured in this app build',
            done: _apiConfigured,
          ),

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
          const AppInfoBanner(
            icon: Icons.warning_amber_rounded,
            message: 'Restricted Settings (Android 13+): if notification access is greyed out, open App info from the app icon menu, allow restricted settings, then return here.',
          ),

          const SizedBox(height: 24),

          if (_listenerEnabled &&
              _notificationPermission &&
              _apiConfigured)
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
    final colors = Theme.of(context).colorScheme;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        CircleAvatar(
          radius: 16,
          backgroundColor: done ? colors.tertiary : colors.surfaceContainerHigh,
          child: done
              ? Icon(Icons.check, size: 18, color: colors.onTertiary)
              : Text(
                  '$number',
                  style: TextStyle(color: colors.onSurfaceVariant),
                ),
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
              Text(subtitle, style: Theme.of(context).textTheme.bodySmall),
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

  Future<void> _retryMessages() async {
    try {
      await widget.bridge.retryPendingMessages();
      await _loadStatus();
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text("Couldn't retry right now. Please try again."),
          ),
        );
      }
    }
  }
}
