import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';

import '../core/karachi_time.dart';
import '../core/native_bridge.dart';
import '../models/review_item.dart';
import '../models/task.dart';

class ReviewScreen extends StatefulWidget {
  final NativeBridge bridge;

  const ReviewScreen({super.key, required this.bridge});

  @override
  State<ReviewScreen> createState() => _ReviewScreenState();
}

class _ReviewScreenState extends State<ReviewScreen> {
  List<ReviewItem> _reviews = [];
  List<Task> _activeTasks = [];
  bool _loading = true;
  int? _busyId;
  Object? _error;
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
        widget.bridge.listReviews(),
        widget.bridge.listTasks(),
      ]);
      if (!mounted) return;
      setState(() {
        _reviews = values[0] as List<ReviewItem>;
        _activeTasks = (values[1] as List<Task>)
            .where((task) => task.isActive)
            .toList();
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

  Map<String, dynamic>? _extraction(ReviewItem item) {
    final json = item.extractionJson;
    if (json == null) return null;
    try {
      final decoded = jsonDecode(json);
      return decoded is Map<String, dynamic> ? decoded : null;
    } on FormatException {
      return null;
    }
  }

  Future<int?> _chooseDueAt({int? initialDueAt}) async {
    final initial = initialDueAt == null
        ? DateTime.now().add(const Duration(days: 1))
        : KarachiTime.wallTime(initialDueAt);
    final initialDate = DateTime(initial.year, initial.month, initial.day);
    final date = await showDatePicker(
      context: context,
      initialDate: initialDate,
      firstDate: DateTime(2020),
      lastDate: DateTime(2100),
    );
    if (date == null || !mounted) return null;
    final time = await showTimePicker(
      context: context,
      initialTime: initialDueAt == null
          ? const TimeOfDay(hour: 23, minute: 59)
          : KarachiTime.pickerTime(initialDueAt),
    );
    if (time == null) return null;
    return KarachiTime.toEpochMillis(date, time);
  }

  Future<void> _create(ReviewItem item) async {
    final extraction = _extraction(item);
    if (extraction == null) {
      _showError(
        'Extraction details are unavailable. You can ignore this item.',
      );
      return;
    }
    int? dueAt;
    final dueDate = extraction['dueDate'] as String?;
    if (dueDate == null) {
      dueAt = await _chooseDueAt();
      if (dueAt == null || !mounted) return;
    }
    await _resolve(
      item,
      decision: 'CREATE',
      dueAtMillis: dueAt,
      confirmed: dueAt == null ? null : true,
    );
  }

  Future<void> _update(ReviewItem item) async {
    final candidates = _activeTasks
        .where((task) => task.groupKey == item.groupKey)
        .toList();
    if (candidates.isEmpty) {
      _showError('There are no active tasks in this group to update.');
      return;
    }
    final selectedTaskId = await showDialog<int>(
      context: context,
      builder: (context) => SimpleDialog(
        title: const Text('Choose the task to update'),
        children: candidates
            .map(
              (task) => SimpleDialogOption(
                onPressed: () => Navigator.pop(context, task.id),
                child: ListTile(
                  contentPadding: EdgeInsets.zero,
                  title: Text(task.title),
                  subtitle: Text(KarachiTime.format(task.dueAt)),
                ),
              ),
            )
            .toList(),
      ),
    );
    if (selectedTaskId == null || !mounted) return;

    final extraction = _extraction(item);
    if (extraction == null) {
      _showError(
        'Extraction details are unavailable. You can ignore this item.',
      );
      return;
    }
    final hasDateOrTime =
        extraction['dueDate'] != null || extraction['dueTime'] != null;
    int? dueAt;
    if (!hasDateOrTime) {
      final task = candidates.firstWhere((task) => task.id == selectedTaskId);
      dueAt = await _chooseDueAt(initialDueAt: task.dueAt);
      if (dueAt == null || !mounted) return;
    }
    await _resolve(
      item,
      decision: 'UPDATE',
      taskId: selectedTaskId,
      dueAtMillis: dueAt,
      confirmed: dueAt == null ? null : true,
    );
  }

  Future<void> _ignore(ReviewItem item) => _resolve(item, decision: 'IGNORE');

  Future<void> _resolve(
    ReviewItem item, {
    required String decision,
    int? taskId,
    int? dueAtMillis,
    bool? confirmed,
  }) async {
    setState(() => _busyId = item.id);
    try {
      await widget.bridge.resolveReview(
        messageId: item.id,
        decision: decision,
        taskId: taskId,
        dueAtMillis: dueAtMillis,
        confirmed: confirmed,
      );
      await _load();
    } catch (error) {
      if (mounted) _showError('Could not resolve review: $error');
    } finally {
      if (mounted) setState(() => _busyId = null);
    }
  }

  void _showError(String message) {
    ScaffoldMessenger.of(context)
        .showSnackBar(SnackBar(content: Text(message)));
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Needs review')),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null
          ? _errorView()
          : _reviews.isEmpty
          ? _emptyView()
          : RefreshIndicator(
              onRefresh: _load,
              child: ListView.builder(
                padding: const EdgeInsets.all(16),
                itemCount: _reviews.length,
                itemBuilder: (context, index) => _reviewCard(_reviews[index]),
              ),
            ),
    );
  }

  Widget _errorView() {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.error_outline, size: 40),
            const SizedBox(height: 12),
            const Text('Could not load review items'),
            const SizedBox(height: 8),
            Text('$_error', textAlign: TextAlign.center),
            const SizedBox(height: 12),
            FilledButton.icon(
              onPressed: _load,
              icon: const Icon(Icons.refresh),
              label: const Text('Retry'),
            ),
          ],
        ),
      ),
    );
  }

  Widget _emptyView() {
    return RefreshIndicator(
      onRefresh: _load,
      child: ListView(
        children: const [
          SizedBox(height: 140),
          Icon(Icons.task_alt, size: 52),
          SizedBox(height: 12),
          Center(child: Text('Nothing needs review')),
        ],
      ),
    );
  }

  Widget _reviewCard(ReviewItem item) {
    final extraction = _extraction(item);
    final dueDate = extraction?['dueDate'] as String?;
    final dueTime = extraction?['dueTime'] as String?;
    final type = extraction?['type'] as String?;
    final course = extraction?['course'] as String?;
    final isBusy = _busyId == item.id;

    return Card(
      margin: const EdgeInsets.only(bottom: 12),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                const Icon(Icons.help_outline),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    [type, course].whereType<String>().join(' · ').isEmpty
                        ? 'Unclear deadline'
                        : [type, course].whereType<String>().join(' · '),
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                ),
                Text(item.groupKey),
              ],
            ),
            const SizedBox(height: 10),
            SelectableText(item.text),
            const SizedBox(height: 8),
            Text(
              'Received ${KarachiTime.format(item.sentAt)}',
              style: Theme.of(context).textTheme.bodySmall,
            ),
            if (extraction == null)
              Padding(
                padding: const EdgeInsets.only(top: 8),
                child: Text(
                  'Extraction details could not be read; ignore this item or retry later.',
                  style: TextStyle(color: Theme.of(context).colorScheme.error),
                ),
              )
            else
              Padding(
                padding: const EdgeInsets.only(top: 8),
                child: Text(
                  'Detected: ${dueDate ?? 'date unclear'}'
                  '${dueTime == null ? '' : ' at $dueTime'}',
                ),
              ),
            const SizedBox(height: 12),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                FilledButton.tonal(
                  onPressed: isBusy || extraction == null
                      ? null
                      : () => _create(item),
                  child: const Text('Create task'),
                ),
                OutlinedButton(
                  onPressed: isBusy || extraction == null
                      ? null
                      : () => _update(item),
                  child: const Text('Update task'),
                ),
                TextButton(
                  onPressed: isBusy ? null : () => _ignore(item),
                  child: const Text('Ignore'),
                ),
                if (isBusy)
                  const SizedBox(
                    width: 20,
                    height: 20,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
