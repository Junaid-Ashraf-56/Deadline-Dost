import 'dart:async';

import 'package:flutter/material.dart';

import '../core/native_bridge.dart';
import '../models/group.dart';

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
              child: _groups.isEmpty
                  ? _emptyView()
                  : ListView(
                      physics: const AlwaysScrollableScrollPhysics(),
                      padding: const EdgeInsets.all(16),
                      children: [
                        const Card(
                          child: Padding(
                            padding: EdgeInsets.all(16),
                            child: Text(
                              'Only messages from enabled groups are '
                              'captured. Groups appear after a WhatsApp '
                              'notification is received.',
                            ),
                          ),
                        ),
                        const SizedBox(height: 8),
                        ..._groups.map(_groupTile),
                      ],
                    ),
            ),
    );
  }

  Widget _groupTile(WhatsAppGroup group) {
    final isManual = group.groupKey == 'manual';
    final isBusy = _busyKey == group.groupKey;
    return Card(
      child: SwitchListTile(
        title: Text(group.name),
        subtitle: Text(
          isManual
              ? 'Always enabled for pasted messages'
              : group.enabled
              ? 'Messages are being captured'
              : 'Tap to enable message capture',
        ),
        value: isManual || group.enabled,
        onChanged: isManual || isBusy
            ? null
            : (enabled) => _setEnabled(group, enabled),
        secondary: isBusy
            ? const SizedBox(
                width: 24,
                height: 24,
                child: CircularProgressIndicator(strokeWidth: 2),
              )
            : Icon(isManual ? Icons.edit_note : Icons.groups_outlined),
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
            const Text('Could not load groups'),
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
    return ListView(
      physics: const AlwaysScrollableScrollPhysics(),
      children: const [
        SizedBox(height: 140),
        Icon(Icons.groups_outlined, size: 52),
        SizedBox(height: 12),
        Center(child: Text('No groups discovered yet')),
        SizedBox(height: 6),
        Padding(
          padding: EdgeInsets.symmetric(horizontal: 32),
          child: Text(
            'Enable notification access, then receive a WhatsApp group '
            'notification. The group will appear here.',
            textAlign: TextAlign.center,
          ),
        ),
      ],
    );
  }
}
