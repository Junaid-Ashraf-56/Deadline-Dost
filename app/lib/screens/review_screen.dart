import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';

import '../core/karachi_time.dart';
import '../core/native_bridge.dart';
import '../models/review_item.dart';
import '../models/task.dart';
import '../widgets/app_components.dart';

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

  List<Map<String, dynamic>> _taskExtractions(
    Map<String, dynamic>? extraction,
  ) {
    final rawTasks = extraction?['tasks'];
    if (rawTasks is List) {
      final tasks = rawTasks
          .whereType<Map>()
          .map((task) => Map<String, dynamic>.from(task))
          .toList();
      if (tasks.isNotEmpty) return tasks;
    }
    return extraction == null ? [] : [extraction];
  }

  int? _suggestedDueAt(Map<String, dynamic> extraction) {
    final dateText = extraction['dueDate'] as String?;
    if (dateText == null) return null;
    try {
      final dateParts = dateText.split('-').map(int.parse).toList();
      final timeParts = (extraction['dueTime'] as String? ?? '23:59')
          .split(':')
          .map(int.parse)
          .toList();
      return KarachiTime.toEpochMillis(
        DateTime(dateParts[0], dateParts[1], dateParts[2]),
        TimeOfDay(hour: timeParts[0], minute: timeParts[1]),
      );
    } on FormatException {
      return null;
    } on RangeError {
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
    final tasks = _taskExtractions(extraction)
        .where((task) => task['action'] == 'CREATE')
        .toList();
    if (tasks.isEmpty) tasks.add(extraction);
    final dueAtMillisList = <int?>[];
    for (final task in tasks) {
      final needsConfirmation = task['needsConfirmation'] == true;
      final needsDate = task['dueDate'] == null;
      if (needsConfirmation || needsDate) {
        final dueAt = await _chooseDueAt(
          initialDueAt: _suggestedDueAt(task),
        );
        if (dueAt == null || !mounted) return;
        dueAtMillisList.add(dueAt);
      } else {
        dueAtMillisList.add(null);
      }
    }
    await _resolve(
      item,
      decision: 'CREATE',
      dueAtMillisList: dueAtMillisList,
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
    List<int?>? dueAtMillisList,
    bool? confirmed,
  }) async {
    setState(() => _busyId = item.id);
    try {
      await widget.bridge.resolveReview(
        messageId: item.id,
        decision: decision,
        taskId: taskId,
        dueAtMillis: dueAtMillis,
        dueAtMillisList: dueAtMillisList,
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
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.fromLTRB(20, 72, 20, 24),
        children: const [
          AppEmptyState(
            icon: Icons.task_alt_rounded,
            title: 'Nothing needs review',
            message: 'New messages that need a decision will show up here.',
            compact: true,
          ),
        ],
      ),
    );
  }

  Widget _reviewCard(ReviewItem item) {
    final extraction = _extraction(item);
    final tasks = _taskExtractions(extraction);
    final dueDate = extraction?['dueDate'] as String?;
    final dueTime = extraction?['dueTime'] as String?;
    final type = extraction?['type'] as String?;
    final course = extraction?['course'] as String?;
    final isBusy = _busyId == item.id;
    final taskSummary = tasks.map((task) {
      final title = task['title'] as String? ??
          [task['type'], task['course']].whereType<String>().join(' ');
      final date = task['dueDate'] as String? ?? 'date unclear';
      final time = task['dueTime'] as String?;
      return '$title — $date${time == null ? '' : ' at $time'}';
    }).join('\n');

    return Card(
      margin: const EdgeInsets.only(bottom: 10),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(
                  Icons.help_outline_rounded,
                  color: Theme.of(context).colorScheme.primary,
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Text(
                    tasks.length > 1
                        ? '${tasks.length} deadlines to review'
                        : [type, course].whereType<String>().join(' · ').isEmpty
                        ? 'Unclear deadline'
                        : [type, course].whereType<String>().join(' · '),
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                ),
                const SizedBox(width: 8),
                Flexible(
                  child: Text(
                    item.groupKey,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelSmall,
                    textAlign: TextAlign.end,
                  ),
                ),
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
                child: AppInfoBanner(
                  message:
                      tasks.length > 1
                          ? 'Detected tasks:\n$taskSummary'
                          : 'Detected: ${dueDate ?? 'date unclear'}'
                                '${dueTime == null ? '' : ' at $dueTime'}',
                  icon: Icons.event_outlined,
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
                  child: Text(tasks.length > 1 ? 'Create tasks' : 'Create task'),
                ),
                if (tasks.length <= 1)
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
