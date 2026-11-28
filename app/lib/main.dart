import 'package:flutter/material.dart';
import 'core/native_bridge.dart';
import 'screens/home_screen.dart';
import 'screens/setup_screen.dart';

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
      theme: ThemeData(
        colorSchemeSeed: Colors.indigo,
        useMaterial3: true,
        brightness: Brightness.light,
      ),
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

  @override
  void initState() {
    super.initState();
    _checkSetup();
  }

  Future<void> _checkSetup() async {
    try {
      final status = await _bridge.getStatus();
      final listenerOk = status['listenerEnabled'] == true;
      final settingsOk = status['settingsConfigured'] == true;
      if (mounted) {
        setState(() {
          _setupDone = listenerOk && settingsOk;
          _checking = false;
        });
      }
    } catch (_) {
      if (mounted) setState(() => _checking = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_checking) {
      return const Scaffold(
        body: Center(child: CircularProgressIndicator()),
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
