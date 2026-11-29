import 'dart:async';
import 'package:flutter/services.dart';
import '../models/group.dart';

class NativeBridge {
  static const _method = MethodChannel('deadline_dost/core');
  static const _events = EventChannel('deadline_dost/events');

  Stream<void> get onChange => _events.receiveBroadcastStream().map((_) {});

  Future<Map<String, dynamic>> getStatus() async {
    final result = await _method.invokeMethod('getStatus');
    return Map<String, dynamic>.from(result as Map);
  }

  Future<void> openNotificationAccess() async {
    await _method.invokeMethod('openNotificationAccess');
  }

  Future<void> openExactAlarmSettings() async {
    await _method.invokeMethod('openExactAlarmSettings');
  }

  Future<bool> requestNotificationPermission() async {
    final result = await _method.invokeMethod('requestNotificationPermission');
    return result as bool;
  }

  Future<void> saveSettings({
    required String apiUrl,
    required String accessCode,
  }) async {
    await _method.invokeMethod('saveSettings', {
      'apiUrl': apiUrl,
      'accessCode': accessCode,
    });
  }

  Future<List<WhatsAppGroup>> listGroups() async {
    final result = await _method.invokeMethod('listGroups');
    final list = List<Map<dynamic, dynamic>>.from(result as List);
    return list
        .map((m) => WhatsAppGroup.fromMap(Map<String, dynamic>.from(m)))
        .toList();
  }

  Future<void> setGroupEnabled(String key, bool enabled) async {
    await _method.invokeMethod('setGroupEnabled', {
      'key': key,
      'enabled': enabled,
    });
  }

  Future<List<Map<String, dynamic>>> listMessages() async {
    final result = await _method.invokeMethod('listMessages');
    final list = List<Map<dynamic, dynamic>>.from(result as List);
    return list.map((m) => Map<String, dynamic>.from(m)).toList();
  }

  Future<List<Map<String, dynamic>>> listTasks() async {
    final result = await _method.invokeMethod('listTasks');
    final list = List<Map<dynamic, dynamic>>.from(result as List);
    return list.map((m) => Map<String, dynamic>.from(m)).toList();
  }

  Future<List<Map<String, dynamic>>> listReviews() async {
    final result = await _method.invokeMethod('listReviews');
    final list = List<Map<dynamic, dynamic>>.from(result as List);
    return list.map((m) => Map<String, dynamic>.from(m)).toList();
  }

  Future<void> submitPastedMessage(String text) async {
    await _method.invokeMethod('submitPastedMessage', {'text': text});
  }

  Future<void> scheduleTestAlarm(int seconds) async {
    await _method.invokeMethod('scheduleTestAlarm', {'seconds': seconds});
  }
}
