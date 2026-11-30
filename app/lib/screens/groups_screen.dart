import 'dart:async';

import 'package:flutter/material.dart';

import '../core/native_bridge.dart';
import '../models/group.dart';
import '../widgets/app_components.dart';

class GroupsScreen extends StatefulWidget {
  final NativeBridge bridge;

  const GroupsScreen({super.key, required this.bridge});

  @override
  State<GroupsScreen> createState() => _GroupsScreenState();
}

class _GroupsScreenState extends State<GroupsScreen> {
  List<WhatsAppGroup> _groups = [];
  bool _loading = true;
  String? _busyKey;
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
      final groups = await widget.bridge.listGroups();
      if (!mounted) return;
      setState(() {
        _groups = groups;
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

  Future<void> _setEnabled(WhatsAppGroup group, bool enabled) async {
    setState(() => _busyKey = group.groupKey);
    try {
      await widget.bridge.setGroupEnabled(group.groupKey, enabled);
      await _load();
    } catch (error) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Could not update group: $error')),
        );
      }
    } finally {
      if (mounted) setState(() => _busyKey = null);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('WhatsApp groups')),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null
          ? _errorView()
          : RefreshIndicator(
              onRefresh: _load,
              child: ListView(
                physics: const AlwaysScrollableScrollPhysics(),
                padding: const EdgeInsets.fromLTRB(20, 12, 20, 28),
                children: [
                  AppSectionHeader(
                    title: 'Choose your groups',
                    subtitle:
                        'Only selected groups are checked for class deadlines.',
                  ),
                  const SizedBox(height: 16),
                  const AppInfoBanner(
                    message: 'Groups appear here after a WhatsApp group notification is received.',
                  ),
                  const SizedBox(height: 24),
                  const AppSectionHeader(title: 'Manual messages'),
                  const SizedBox(height: 10),
                  _manualRow(),
                  const SizedBox(height: 24),
                  const AppSectionHeader(title: 'WhatsApp groups'),
                  const SizedBox(height: 8),
                  if (_whatsappGroups.isEmpty)
                    const Padding(
                      padding: EdgeInsets.only(top: 8),
                      child: AppEmptyState(
                        icon: Icons.groups_outlined,
                        title: 'No groups discovered yet',
                        message: 'Receive a WhatsApp group notification to add a group here.',
                        compact: true,
                      ),
                    )
                  else
                    ..._whatsappGroups.map(_groupTile),
                ],
              ),
            ),
    );
  }

  List<WhatsAppGroup> get _whatsappGroups =>
      _groups.where((group) => group.groupKey != 'manual').toList();

  Widget _manualRow() {
    final colors = Theme.of(context).colorScheme;
    return Container(
      constraints: const BoxConstraints(minHeight: 76),
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      decoration: BoxDecoration(
        color: colors.surface,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: Theme.of(context).dividerColor),
      ),
      child: Row(
        children: [
          _GroupAvatar(
            icon: Icons.edit_note_rounded,
            background: colors.primary.withValues(alpha: 0.1),
            foreground: colors.primary,
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                Text(
                  'Paste a message',
                  style: Theme.of(context).textTheme.titleSmall,
                ),
                const SizedBox(height: 3),
                Text(
                  'Manual input is always available',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              ],
            ),
          ),
          Icon(Icons.check_circle, color: colors.primary, size: 20),
        ],
      ),
    );
  }

  Widget _groupTile(WhatsAppGroup group) {
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final isBusy = _busyKey == group.groupKey;
    final indicator = group.enabled
        ? colors.primary
        : colors.onSurfaceVariant.withValues(alpha: 0.5);

    return AnimatedContainer(
      duration: const Duration(milliseconds: 180),
      curve: Curves.easeOut,
      margin: const EdgeInsets.only(bottom: 8),
      decoration: BoxDecoration(
        color: colors.surface,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: theme.dividerColor),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
        child: Row(
          children: [
            _GroupAvatar(
              icon: Icons.groups_outlined,
              initials: group.name.trim().isEmpty
                  ? '?'
                  : group.name.trim().characters.first.toUpperCase(),
              background: indicator.withValues(alpha: 0.1),
              foreground: indicator,
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Text(
                    group.name,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: theme.textTheme.titleSmall,
                  ),
                  const SizedBox(height: 4),
                  Row(
                    children: [
                      Container(
                        width: 7,
                        height: 7,
                        decoration: BoxDecoration(
                          color: indicator,
                          shape: BoxShape.circle,
                        ),
                      ),
                      const SizedBox(width: 6),
                      Flexible(
                        child: Text(
                          group.enabled
                              ? 'Capturing messages'
                              : 'Message capture off',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: theme.textTheme.bodySmall,
                        ),
                      ),
                    ],
                  ),
                ],
              ),
            ),
            const SizedBox(width: 8),
            SizedBox(
              width: 56,
              child: Center(
                child: isBusy
                    ? const SizedBox(
                        width: 20,
                        height: 20,
                        child: CircularProgressIndicator(strokeWidth: 2),
                      )
                    : Switch.adaptive(
                        value: group.enabled,
                        onChanged: (enabled) => _setEnabled(group, enabled),
                      ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _errorView() {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: AppEmptyState(
          icon: Icons.error_outline,
          title: 'Could not load groups',
          message: 'Please try again.',
          actionLabel: 'Retry',
          onAction: _load,
        ),
      ),
    );
  }
}

class _GroupAvatar extends StatelessWidget {
  final IconData icon;
  final String? initials;
  final Color background;
  final Color foreground;

  const _GroupAvatar({
    required this.icon,
    required this.background,
    required this.foreground,
    this.initials,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 42,
      height: 42,
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(14),
      ),
      alignment: Alignment.center,
      child: initials == null
          ? Icon(icon, size: 21, color: foreground)
          : Text(
              initials!,
              style: Theme.of(context).textTheme.titleSmall
                  ?.copyWith(color: foreground, fontWeight: FontWeight.w700),
            ),
    );
  }
}
