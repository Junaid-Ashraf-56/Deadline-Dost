import 'package:flutter/material.dart';

import '../core/native_bridge.dart';
import '../widgets/app_components.dart';

class PasteScreen extends StatefulWidget {
  final NativeBridge bridge;

  const PasteScreen({super.key, required this.bridge});

  @override
  State<PasteScreen> createState() => _PasteScreenState();
}

class _PasteScreenState extends State<PasteScreen> {
  final _controller = TextEditingController();
  bool _submitting = false;
  String? _error;

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final text = _controller.text.trim();
    if (text.isEmpty) {
      setState(() => _error = 'Paste a message first.');
      return;
    }
    if (text.length > 2000) {
      setState(() => _error = 'Messages must be 2000 characters or fewer.');
      return;
    }

    setState(() {
      _submitting = true;
      _error = null;
    });
    try {
      await widget.bridge.submitPastedMessage(text);
      if (!mounted) return;
      Navigator.pop(context, true);
    } catch (error) {
      if (mounted) {
        setState(() {
          _error = 'Could not submit message: $error';
          _submitting = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Paste a message')),
      body: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          const AppSectionHeader(
            title: 'Add a class message',
            subtitle: 'We’ll look for a task and its date.',
          ),
          const SizedBox(height: 20),
          const AppInfoBanner(
            message: 'Messages are processed privately. You can review unclear deadlines before saving.',
          ),
          const SizedBox(height: 16),
          TextField(
            controller: _controller,
            minLines: 6,
            maxLines: 12,
            maxLength: 2000,
            textCapitalization: TextCapitalization.sentences,
            decoration: const InputDecoration(
              labelText: 'Message text',
              hintText: 'For example: DB assignment due tomorrow at 5 pm',
              alignLabelWithHint: true,
            ),
          ),
          if (_error != null) ...[
            const SizedBox(height: 8),
            AppInfoBanner(
              message: _error!,
              icon: Icons.error_outline,
              isError: true,
            ),
          ],
          const SizedBox(height: 20),
          SizedBox(
            width: double.infinity,
            child: FilledButton.icon(
              onPressed: _submitting ? null : _submit,
              icon: _submitting
                  ? const SizedBox(
                      width: 18,
                      height: 18,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Icon(Icons.send_rounded),
              label: Text(_submitting ? 'Submitting…' : 'Process message'),
            ),
          ),
        ],
      ),
    );
  }
}
