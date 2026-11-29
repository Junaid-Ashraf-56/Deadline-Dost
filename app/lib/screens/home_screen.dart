import 'dart:async';

import 'package:flutter/material.dart';

import '../core/karachi_time.dart';
import '../core/native_bridge.dart';
import '../models/task.dart';
import 'groups_screen.dart';
import 'paste_screen.dart';
import 'review_screen.dart';
import 'setup_screen.dart';
import 'task_detail_screen.dart';

class HomeScreen extends StatefulWidget {
  final NativeBridge bridge;

  const HomeScreen({super.key, required this.bridge});

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  List<Task> _tasks = [];
  int _reviewCount = 0;
  Object? _error;
  bool _loading = true;
  StreamSubscription<void>? _subscription;

  @override
  void initState() {
    super.initState();
    _load();
    _subscription = widget.bridge.onChange.listen((_) => _load());
  }

  @override
  void dispose() {
    _subscription?.cancel();
    super.dispose();
  }

  Future<void> _load() async {
    try {
      final values = await Future.wait([
        widget.bridge.listTasks(),
        widget.bridge.listReviews(),
      ]);
      if (!mounted) return;
      setState(() {
        _tasks = (values[0] as List<Task>)
            .where((task) => task.isActive)
            .toList();
        _reviewCount = (values[1] as List).length;
        _error = null;
        _loading = false;
      });
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _error = error;
        _loading = false;
      });
    }
  }

  Future<void> _openPaste() async {
    final submitted = await Navigator.push<bool>(
      context,
      MaterialPageRoute(builder: (_) => PasteScreen(bridge: widget.bridge)),
    );
    if (!mounted) return;
    if (submitted == true) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text(
            'Message submitted. Extraction will run in background.',
          ),
        ),
      );
      await _load();
    }
  }

  Future<void> _openSetup() async {
    await Navigator.push<void>(
      context,
      MaterialPageRoute(
        builder: (_) => SetupScreen(
          bridge: widget.bridge,
          onSetupComplete: () => Navigator.pop(context),
        ),
      ),
    );
    if (mounted) await _load();
  }

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Deadline Dost'),
        actions: [
          IconButton(
            tooltip: 'Groups',
            icon: const Icon(Icons.groups_outlined),
            onPressed: () => Navigator.push(
              context,
              MaterialPageRoute(
                builder: (_) => GroupsScreen(bridge: widget.bridge),
              ),
            ),
          ),
          IconButton(
            tooltip: 'Setup and permissions',
            icon: const Icon(Icons.settings_outlined),
            onPressed: _openSetup,
          ),
        ],
      ),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: _openPaste,
        icon: const Icon(Icons.content_paste_go),
        label: const Text('Paste message'),
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null
          ? _errorView()
          : RefreshIndicator(
              onRefresh: _load,
              child: ListView(
                physics: const AlwaysScrollableScrollPhysics(),
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 100),
                children: [
                  Card(
                    color: colors.primaryContainer,
                    child: const Padding(
                      padding: EdgeInsets.all(18),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Stay ahead of your deadlines',
                            style: TextStyle(
                              fontSize: 18,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                          SizedBox(height: 4),
                          Text('Reminders from your selected class groups.'),
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(height: 8),
                  if (_reviewCount > 0)
                    Card(
                      child: ListTile(
                        leading: const Icon(Icons.rate_review_outlined),
                        title: Text(
                          '$_reviewCount item${_reviewCount == 1 ? '' : 's'} need review',
                        ),
                        subtitle: const Text(
                          'Choose whether to create, update, or ignore.',
                        ),
                        trailing: const Icon(Icons.chevron_right),
                        onTap: _openReviews,
                      ),
                    ),
                  Padding(
                    padding: const EdgeInsets.fromLTRB(4, 16, 4, 8),
                    child: Text(
                      'Upcoming tasks',
                      style: Theme.of(context).textTheme.titleLarge,
                    ),
                  ),
                  if (_tasks.isEmpty)
                    _emptyTasks()
                  else
                    ..._tasks.map(_taskCard),
                  const SizedBox(height: 12),
                  OutlinedButton.icon(
                    onPressed: _openReviews,
                    icon: const Icon(Icons.inbox_outlined),
                    label: const Text('Review queue'),
                  ),
                ],
              ),
            ),
    );
  }

  Future<void> _openReviews() async {
    await Navigator.push<void>(
      context,
      MaterialPageRoute(builder: (_) => ReviewScreen(bridge: widget.bridge)),
    );
    if (mounted) await _load();
  }

  Widget _errorView() {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.error_outline, size: 44),
            const SizedBox(height: 12),
            Text(
              'Could not load your tasks',
              style: Theme.of(context).textTheme.titleMedium,
            ),
            const SizedBox(height: 8),
            Text('$_error', textAlign: TextAlign.center),
            const SizedBox(height: 16),
            FilledButton.icon(
              onPressed: _load,
              icon: const Icon(Icons.refresh),
              label: const Text('Try again'),
            ),
          ],
        ),
      ),
    );
  }

  Widget _emptyTasks() {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          children: [
            Icon(
              Icons.event_available_outlined,
              size: 44,
              color: Theme.of(context).colorScheme.primary,
            ),
            const SizedBox(height: 12),
            Text(
              'No upcoming tasks',
              style: Theme.of(context).textTheme.titleMedium,
            ),
            const SizedBox(height: 4),
            const Text(
              'Enable a WhatsApp group or paste a deadline message to get started.',
              textAlign: TextAlign.center,
            ),
          ],
        ),
      ),
    );
  }

  Widget _taskCard(Task task) {
    return Card(
      child: ListTile(
        contentPadding: const EdgeInsets.symmetric(horizontal: 18, vertical: 8),
        leading: CircleAvatar(child: Icon(_iconForType(task.type))),
        title: Text(task.title),
        subtitle: Padding(
          padding: const EdgeInsets.only(top: 6),
          child: Text(
            '${task.type}${task.course == null ? '' : ' · ${task.course}'}\n'
            '${KarachiTime.format(task.dueAt)}'
            '${task.confirmed ? '' : ' · Needs confirmation'}',
          ),
        ),
        isThreeLine: true,
        trailing: const Icon(Icons.chevron_right),
        onTap: () async {
          await Navigator.push<void>(
            context,
            MaterialPageRoute(
              builder: (_) =>
                  TaskDetailScreen(bridge: widget.bridge, task: task),
            ),
          );
          if (mounted) await _load();
        },
      ),
    );
  }

  IconData _iconForType(String type) {
    switch (type.toUpperCase()) {
      case 'QUIZ':
        return Icons.quiz_outlined;
      case 'EXAM':
        return Icons.school_outlined;
      case 'PROJECT':
        return Icons.work_outline;
      default:
        return Icons.assignment_outlined;
    }
  }
}
