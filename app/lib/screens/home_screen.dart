import 'dart:async';
import 'package:flutter/material.dart';
import '../core/native_bridge.dart';
import 'groups_screen.dart';
import 'setup_screen.dart';

/// Temporary debug home screen for Phase 1.
/// Shows captured messages from enabled groups.
class HomeScreen extends StatefulWidget {
  final NativeBridge bridge;

  const HomeScreen({super.key, required this.bridge});

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  List<Map<String, dynamic>> _messages = [];
  bool _loading = true;
  StreamSubscription? _sub;

  @override
  void initState() {
    super.initState();
    _load();
    _sub = widget.bridge.onChange.listen((_) => _load());
  }

  @override
  void dispose() {
    _sub?.cancel();
    super.dispose();
  }

  Future<void> _load() async {
    try {
      final messages = await widget.bridge.listMessages();
      if (mounted) {
        setState(() {
          _messages = messages;
          _loading = false;
        });
      }
    } catch (e) {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Deadline Dost'),
        actions: [
          IconButton(
            icon: const Icon(Icons.group),
            tooltip: 'Groups',
            onPressed: () => Navigator.push(
              context,
              MaterialPageRoute(
                builder: (_) => GroupsScreen(bridge: widget.bridge),
              ),
            ),
          ),
          IconButton(
            icon: const Icon(Icons.settings),
            tooltip: 'Setup',
            onPressed: () => Navigator.push(
              context,
              MaterialPageRoute(
                builder: (_) => SetupScreen(
                  bridge: widget.bridge,
                  onSetupComplete: () => Navigator.pop(context),
                ),
              ),
            ),
          ),
        ],
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _messages.isEmpty
              ? const Center(
                  child: Padding(
                    padding: EdgeInsets.all(32),
                    child: Text(
                      'No messages captured yet.\n\n'
                      'Enable a WhatsApp group in Groups, '
                      'then wait for a deadline-related message.',
                      textAlign: TextAlign.center,
                      style: TextStyle(fontSize: 16, color: Colors.grey),
                    ),
                  ),
                )
              : RefreshIndicator(
                  onRefresh: _load,
                  child: ListView.builder(
                    itemCount: _messages.length,
                    itemBuilder: (context, index) {
                      final msg = _messages[index];
                      final sentAt = DateTime.fromMillisecondsSinceEpoch(
                        msg['sentAt'] as int,
                      );
                      return ListTile(
                        title: Text(
                          msg['text'] as String? ?? '(empty)',
                          maxLines: 2,
                          overflow: TextOverflow.ellipsis,
                        ),
                        subtitle: Text(
                          '${msg['groupKey']} · ${msg['sender']} · ${msg['status']}',
                        ),
                        trailing: Text(
                          '${sentAt.hour}:${sentAt.minute.toString().padLeft(2, '0')}',
                          style: const TextStyle(fontSize: 12),
                        ),
                        isThreeLine: true,
                      );
                    },
                  ),
                ),
    );
  }
}
