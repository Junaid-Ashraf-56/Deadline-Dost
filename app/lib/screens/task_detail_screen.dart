import 'dart:async';

import 'package:flutter/material.dart';

import '../core/karachi_time.dart';
import '../core/native_bridge.dart';
import '../models/task.dart';
import '../models/task_event.dart';

class TaskDetailScreen extends StatefulWidget {
  final NativeBridge bridge;
  final Task task;

  const TaskDetailScreen({super.key, required this.bridge, required this.task});

  @override
  State<TaskDetailScreen> createState() => _TaskDetailScreenState();
}

class _TaskDetailScreenState extends State<TaskDetailScreen> {
  late Task _task = widget.task;
  List<TaskEvent> _history = [];
  bool _loading = true;
  bool _saving = false;
  Object? _error;
  StreamSubscription<void>? _subscription;

  @override
  void initState() {
    super.initState();
    _loadHistory();
    _subscription = widget.bridge.onChange.listen((_) => _loadHistory());
  }

  @override
  void dispose() {
    _subscription?.cancel();
    super.dispose();
  }

  Future<void> _loadHistory() async {
    try {
      final events = await widget.bridge.getTaskHistory(_task.id);
      if (!mounted) return;
      setState(() {
        _history = events;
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

  Future<void> _editDueAt() async {
    final initialDate = KarachiTime.pickerDate(_task.dueAt);
    final date = await showDatePicker(
      context: context,
      initialDate: initialDate,
      firstDate: DateTime(2020),
      lastDate: DateTime(2100),
    );
    if (date == null || !mounted) return;

    final time = await showTimePicker(
      context: context,
      initialTime: KarachiTime.pickerTime(_task.dueAt),
    );
    if (time == null || !mounted) return;
    await _saveDueAt(KarachiTime.toEpochMillis(date, time));
  }

  Future<void> _saveDueAt(int dueAt) async {
    setState(() => _saving = true);
    try {
      await widget.bridge.confirmTask(_task.id, dueAt);
      if (!mounted) return;
      setState(() {
        _task = _task.copyWith(
          dueAt: dueAt,
          confirmed: true,
          updatedAt: DateTime.now().millisecondsSinceEpoch,
        );
      });
      await _loadHistory();
    } catch (error) {
      if (mounted) _showError('Could not update task: $error');
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  Future<void> _completeTask() async {
    final shouldComplete = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Mark task done?'),
        content: const Text('Its future reminders will be stopped.'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Keep task'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Mark done'),
          ),
        ],
      ),
    );
    if (shouldComplete != true || !mounted) return;

    setState(() => _saving = true);
    try {
      await widget.bridge.completeTask(_task.id);
      if (mounted) Navigator.pop(context, true);
    } catch (error) {
      if (mounted) _showError('Could not complete task: $error');
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  void _showError(String message) {
    ScaffoldMessenger.of(context)
        .showSnackBar(SnackBar(content: Text(message)));
  }

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(title: const Text('Task details')),
      body: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          Card(
            child: Padding(
              padding: const EdgeInsets.all(20),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    _task.title,
                    style: Theme.of(context).textTheme.headlineSmall,
                  ),
                  const SizedBox(height: 8),
                  Text(
                    [
                      _task.type,
                      if (_task.course != null) _task.course!,
                      _task.groupKey,
                    ].join(' · '),
                    style: Theme.of(context).textTheme.bodyMedium,
                  ),
                  const SizedBox(height: 16),
                  Row(
                    children: [
                      Icon(Icons.event, color: colors.primary),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          KarachiTime.format(_task.dueAt),
                          style: Theme.of(context).textTheme.titleMedium,
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 12),
                  Chip(
                    avatar: Icon(
                      _task.confirmed ? Icons.verified : Icons.help_outline,
                      size: 18,
                    ),
                    label: Text(_task.confirmed ? 'Confirmed' : 'Unconfirmed'),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 16),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              OutlinedButton.icon(
                onPressed: _saving ? null : _editDueAt,
                icon: const Icon(Icons.edit_calendar),
                label: Text(
                  _task.confirmed ? 'Edit deadline' : 'Confirm deadline',
                ),
              ),
              FilledButton.tonalIcon(
                onPressed: _saving ? null : _completeTask,
                icon: const Icon(Icons.check_circle_outline),
                label: const Text('Mark done'),
              ),
            ],
          ),
          const SizedBox(height: 24),
          Text(
            'Source and history',
            style: Theme.of(context).textTheme.titleLarge,
          ),
          const SizedBox(height: 8),
          if (_loading)
            const Padding(
              padding: EdgeInsets.all(24),
              child: Center(child: CircularProgressIndicator()),
            )
          else if (_error != null)
            Card(
              child: ListTile(
                leading: const Icon(Icons.error_outline),
                title: const Text('Could not load task history'),
                subtitle: Text('$_error'),
                trailing: IconButton(
                  tooltip: 'Retry',
                  onPressed: _loadHistory,
                  icon: const Icon(Icons.refresh),
                ),
              ),
            )
          else if (_history.isEmpty)
            const Card(
              child: ListTile(
                leading: Icon(Icons.history),
                title: Text('No source history available'),
              ),
            )
          else
            ..._history.reversed.map(_historyCard),
        ],
      ),
    );
  }

  Widget _historyCard(TaskEvent event) {
    final details = <String>[];
    if (event.oldDueAt != null) {
      details.add('From ${KarachiTime.format(event.oldDueAt!)}');
    }
    if (event.newDueAt != null) {
      details.add('To ${KarachiTime.format(event.newDueAt!)}');
    }
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(event.action, style: Theme.of(context).textTheme.titleSmall),
            const SizedBox(height: 4),
            Text(KarachiTime.format(event.createdAt)),
            if (details.isNotEmpty) ...[
              const SizedBox(height: 4),
              Text(details.join('\n')),
            ],
            if (event.sourceText != null) ...[
              const Divider(height: 24),
              if (event.sourceSender != null)
                Text(
                  event.sourceSender!,
                  style: Theme.of(context).textTheme.labelMedium,
                ),
              const SizedBox(height: 4),
              SelectableText(event.sourceText!),
            ],
          ],
        ),
      ),
    );
  }
}
