import 'package:flutter/material.dart';

import 'core/api_config.dart';
import 'core/native_bridge.dart';
import 'screens/home_screen.dart';
import 'screens/setup_screen.dart';
import 'theme/app_theme.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const DeadlineDostApp());
}

class DeadlineDostApp extends StatelessWidget {
  const DeadlineDostApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Deadline Dost',
      debugShowCheckedModeBanner: false,
      theme: AppTheme.light,
      darkTheme: AppTheme.dark,
      themeMode: ThemeMode.system,
      home: const AppShell(),
    );
  }
}

class AppShell extends StatefulWidget {
  const AppShell({super.key});

  @override
  State<AppShell> createState() => _AppShellState();
}

class _AppShellState extends State<AppShell> {
  final _bridge = NativeBridge();
  bool _setupDone = false;
  bool _checking = true;
  Object? _statusError;

  @override
  void initState() {
    super.initState();
    _checkSetup();
  }

  Future<void> _checkSetup() async {
    try {
      await _bridge.configureApiBaseUrl(ApiConfig.baseUrl);
      final status = await _bridge.getStatus();
      final listenerOk = status['listenerEnabled'] == true;
      final notificationsOk = status['notificationPermission'] == true;
      final apiConfigured = status['apiConfigured'] == true;
      if (!mounted) return;
      if (mounted) {
        setState(() {
          _setupDone = listenerOk && notificationsOk && apiConfigured;
          _statusError = null;
          _checking = false;
        });
      }
    } catch (error) {
      if (mounted) {
        setState(() {
          _statusError = error;
          _checking = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_checking) {
      return const Scaffold(body: Center(child: CircularProgressIndicator()));
    }

    if (_statusError != null) {
      return Scaffold(
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                const Icon(Icons.error_outline, size: 44),
                const SizedBox(height: 12),
                const Text('Could not check app setup'),
                const SizedBox(height: 8),
                Text('$_statusError', textAlign: TextAlign.center),
                const SizedBox(height: 16),
                FilledButton.icon(
                  onPressed: () {
                    setState(() {
                      _checking = true;
                      _statusError = null;
                    });
                    _checkSetup();
                  },
                  icon: const Icon(Icons.refresh),
                  label: const Text('Try again'),
                ),
              ],
            ),
          ),
        ),
      );
    }

    if (!_setupDone) {
      return SetupScreen(
        bridge: _bridge,
        onSetupComplete: () => setState(() => _setupDone = true),
      );
    }

    return HomeScreen(bridge: _bridge);
  }
}
