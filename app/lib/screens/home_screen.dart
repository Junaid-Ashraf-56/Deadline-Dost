import 'dart:async';
import 'package:flutter/material.dart';
import '../core/native_bridge.dart';
import 'groups_screen.dart';
import 'setup_screen.dart';

class HomeScreen extends StatefulWidget {
  final NativeBridge bridge;

  const HomeScreen({super.key, required this.bridge});

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  List<Map<String, dynamic>> _tasks = [];
  List<Map<String, dynamic>> _reviews = [];
  Object? _error;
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
      final tasks = await widget.bridge.listTasks();
      final reviews = await widget.bridge.listReviews();
      if (mounted) {
        setState(() {
          _tasks = tasks.where((task) => task['status'] == 'ACTIVE').toList();
          _reviews = reviews;
          _error = null;
          _loading = false;
        });
      }
    } catch (e) {
      if (mounted) setState(() {
        _error = e;
        _loading = false;
      });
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
          : _error != null
              ? Center(
                  child: Padding(
                    padding: const EdgeInsets.all(32),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const Icon(Icons.error_outline, size: 40),
                        const SizedBox(height: 12),
                        const Text('Could not load tasks'),
                        const SizedBox(height: 8),
                        FilledButton(
                          onPressed: _load,
                          child: const Text('Retry'),
                        ),
                      ],
                    ),
                  ),
                )
              : RefreshIndicator(
                  onRefresh: _load,
                  child: ListView(
                    padding: const EdgeInsets.all(16),
                    children: [
                      if (_reviews.isNotEmpty)
                        Card(
                          color: Theme.of(context).colorScheme.errorContainer,
                          child: ListTile(
                            leading: const Icon(Icons.help_outline),
                            title: Text('${_reviews.length} review item${_reviews.length == 1 ? '' : 's'}'),
                            subtitle: const Text('Open the review queue when review resolution is available'),
                          ),
                        ),
                      if (_tasks.isEmpty)
                        const Padding(
                          padding: EdgeInsets.symmetric(vertical: 48),
                          child: Column(
                            children: [
                              Icon(Icons.task_alt, size: 48),
                              SizedBox(height: 12),
                              Text('No upcoming tasks'),
                              SizedBox(height: 4),
                              Text('Enable a group or paste a message to begin'),
                            ],
                          ),
                        )
                      else
                        ..._tasks.map((task) {
                          final dueAt = DateTime.fromMillisecondsSinceEpoch(task['dueAt'] as int);
                          final confirmed = task['confirmed'] == true;
                          return Card(
                            child: ListTile(
                              title: Text(task['title'] as String? ?? 'Untitled task'),
                              subtitle: Text(
                                '${task['type']} · ${task['course'] ?? 'No course'}\n'
                                '${dueAt.toLocal()}${confirmed ? '' : ' · Unconfirmed'}',
                              ),
                              isThreeLine: true,
                            ),
                          );
                        }),
                    ],
                  ),
                ),
    );
  }
}
