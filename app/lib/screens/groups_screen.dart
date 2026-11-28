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
      final groups = await widget.bridge.listGroups();
      if (mounted) {
        setState(() {
          _groups = groups;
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
      appBar: AppBar(title: const Text('WhatsApp Groups')),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _groups.isEmpty
              ? const Center(
                  child: Padding(
                    padding: EdgeInsets.all(32),
                    child: Text(
                      'No groups discovered yet.\n\n'
                      'Make sure notification access is enabled, '
                      'then wait for a WhatsApp group notification.',
                      textAlign: TextAlign.center,
                      style: TextStyle(fontSize: 16, color: Colors.grey),
                    ),
                  ),
                )
              : ListView.builder(
                  itemCount: _groups.length,
                  itemBuilder: (context, index) {
                    final group = _groups[index];
                    final isManual = group.groupKey == 'manual';
                    return SwitchListTile(
                      title: Text(group.name),
                      subtitle: Text(group.groupKey),
                      value: group.enabled,
                      onChanged: isManual
                          ? null // Manual group cannot be disabled
                          : (enabled) async {
                              await widget.bridge
                                  .setGroupEnabled(group.groupKey, enabled);
                              _load();
                            },
                    );
                  },
                ),
    );
  }
}
