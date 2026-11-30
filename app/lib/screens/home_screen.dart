import 'dart:async';

import 'package:flutter/material.dart';

import '../core/native_bridge.dart';
import '../models/task.dart';
import '../widgets/app_components.dart';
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
  String _workerError = '';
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
        widget.bridge.getStatus(),
      ]);
      if (!mounted) return;
      final tasks =
          (values[0] as List<Task>).where((task) => task.isActive).toList()
            ..sort((a, b) => a.dueAt.compareTo(b.dueAt));
      setState(() {
        _tasks = tasks;
        _reviewCount = (values[1] as List).length;
        _workerError =
            ((values[2] as Map<String, dynamic>)['workerError'] as String? ??
                    '')
                .trim();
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

  Future<void> _openGroups() async {
    await Navigator.push<void>(
      context,
      MaterialPageRoute(builder: (_) => GroupsScreen(bridge: widget.bridge)),
    );
    if (mounted) await _load();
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

  Future<void> _openReviews() async {
    await Navigator.push<void>(
      context,
      MaterialPageRoute(builder: (_) => ReviewScreen(bridge: widget.bridge)),
    );
    if (mounted) await _load();
  }

  Future<void> _retryMessages() async {
    try {
      await widget.bridge.retryPendingMessages();
      await _load();
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text("Couldn't retry right now. Please try again."),
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(
        titleSpacing: 20,
        title: Row(
          children: [
            Container(
              width: 32,
              height: 32,
              decoration: BoxDecoration(
                borderRadius: BorderRadius.circular(11),
              ),
              clipBehavior: Clip.antiAlias,
              child: Image.asset(
                'assets/branding/deadline_dost_icon.png',
                fit: BoxFit.cover,
              ),
            ),
            const SizedBox(width: 10),
            const Text('Deadline Dost'),
          ],
        ),
        actions: [
          IconButton(
            tooltip: 'WhatsApp groups',
            icon: const Icon(Icons.groups_outlined),
            onPressed: _openGroups,
          ),
          IconButton(
            tooltip: 'Settings and permissions',
            icon: const Icon(Icons.tune_rounded),
            onPressed: _openSetup,
          ),
          const SizedBox(width: 8),
        ],
      ),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: _openPaste,
        backgroundColor: colors.primary,
        foregroundColor: colors.onPrimary,
        elevation: 1,
        icon: const Icon(Icons.content_paste_go_rounded),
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
                padding: const EdgeInsets.fromLTRB(20, 20, 20, 112),
                children: [
                  Text(
                    'YOUR ACADEMIC PLANNER',
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                      color: colors.primary,
                      fontWeight: FontWeight.w700,
                      letterSpacing: 1,
                    ),
                  ),
                  const SizedBox(height: 7),
                  Text(
                    'Your deadlines',
                    style: Theme.of(context).textTheme.headlineSmall,
                  ),
                  const SizedBox(height: 4),
                  Text(
                    'A clear view of what’s coming up.',
                    style: Theme.of(context).textTheme.bodyMedium
                        ?.copyWith(color: colors.onSurfaceVariant),
                  ),
                  if (_workerError.isNotEmpty) ...[
                    const SizedBox(height: 16),
                    AppInfoBanner(
                      message: _workerError,
                      icon: Icons.cloud_off_outlined,
                      isError: true,
                      actionLabel: 'Retry',
                      onAction: _retryMessages,
                    ),
                  ],
                  if (_reviewCount > 0) ...[
                    const SizedBox(height: 20),
                    _reviewSummary(colors),
                  ],
                  const SizedBox(height: 28),
                  AppSectionHeader(
                    title: 'Upcoming',
                    trailing: _tasks.isEmpty
                        ? null
                        : Text(
                            '${_tasks.length}',
                            style: Theme.of(context).textTheme.labelLarge
                                ?.copyWith(color: colors.onSurfaceVariant),
                          ),
                  ),
                  const SizedBox(height: 12),
                  if (_tasks.isEmpty)
                    AppEmptyState(
                      icon: Icons.event_available_rounded,
                      title: 'You’re all caught up',
                      message: 'Deadlines from your selected groups will appear here.',
                      actionLabel: 'Paste a message',
                      onAction: _openPaste,
                      compact: true,
                    )
                  else
                    ..._tasks.map(
                      (task) => Padding(
                        padding: const EdgeInsets.only(bottom: 10),
                        child: DeadlineTaskTile(
                          task: task,
                          onTap: () async {
                            await Navigator.push<void>(
                              context,
                              MaterialPageRoute(
                                builder: (_) => TaskDetailScreen(
                                  bridge: widget.bridge,
                                  task: task,
                                ),
                              ),
                            );
                            if (mounted) await _load();
                          },
                        ),
                      ),
                    ),
                  const SizedBox(height: 20),
                  _reviewQueueTile(colors),
                ],
              ),
            ),
    );
  }

  Widget _reviewSummary(ColorScheme colors) {
    return Material(
      color: colors.tertiaryContainer,
      borderRadius: BorderRadius.circular(16),
      child: InkWell(
        onTap: _openReviews,
        borderRadius: BorderRadius.circular(16),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
          child: Row(
            children: [
              Icon(
                Icons.rate_review_outlined,
                color: colors.onTertiaryContainer,
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Text(
                  '$_reviewCount item${_reviewCount == 1 ? '' : 's'} need your review',
                  style: Theme.of(context).textTheme.titleSmall
                      ?.copyWith(color: colors.onTertiaryContainer),
                ),
              ),
              Icon(
                Icons.arrow_forward_rounded,
                color: colors.onTertiaryContainer,
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _reviewQueueTile(ColorScheme colors) {
    return Material(
      color: colors.surface,
      borderRadius: BorderRadius.circular(16),
      child: InkWell(
        onTap: _openReviews,
        borderRadius: BorderRadius.circular(16),
        child: Container(
          constraints: const BoxConstraints(minHeight: 56),
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(16),
            border: Border.all(color: Theme.of(context).dividerColor),
          ),
          child: Row(
            children: [
              Icon(Icons.inbox_outlined, color: colors.onSurfaceVariant),
              const SizedBox(width: 12),
              Expanded(
                child: Text(
                  'Review queue',
                  style: Theme.of(context).textTheme.titleSmall,
                ),
              ),
              if (_reviewCount > 0)
                Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 9,
                    vertical: 4,
                  ),
                  decoration: BoxDecoration(
                    color: colors.primary.withValues(alpha: 0.1),
                    borderRadius: BorderRadius.circular(20),
                  ),
                  child: Text(
                    '$_reviewCount',
                    style: Theme.of(context).textTheme.labelMedium?.copyWith(
                      color: colors.primary,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                )
              else
                Text(
                  'Nothing pending',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              const SizedBox(width: 8),
              Icon(Icons.chevron_right, color: colors.onSurfaceVariant),
            ],
          ),
        ),
      ),
    );
  }

  Widget _errorView() {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: AppEmptyState(
          icon: Icons.cloud_off_outlined,
          title: 'Could not load your deadlines',
          message: 'Check the app and device connection, then try again.',
          actionLabel: 'Try again',
          onAction: _load,
        ),
      ),
    );
  }
}
