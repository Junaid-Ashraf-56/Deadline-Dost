import 'dart:async';

import 'package:flutter/services.dart';

import '../models/group.dart';
import '../models/review_item.dart';
import '../models/task.dart';
import '../models/task_event.dart';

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

  Future<void> requestNotificationPermission() async {
    await _method.invokeMethod<void>('requestNotificationPermission');
  }

  Future<void> configureApiBaseUrl(String baseUrl) async {
    await _method.invokeMethod<bool>('configureApiBaseUrl', {
      'baseUrl': baseUrl,
    });
  }

  Future<void> retryPendingMessages() async {
    await _method.invokeMethod<void>('retryPendingMessages');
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

  Future<List<Task>> listTasks() async {
    final result = await _method.invokeMethod('listTasks');
    final list = List<Map<dynamic, dynamic>>.from(result as List);
    return list.map((m) => Task.fromMap(Map<String, dynamic>.from(m))).toList();
  }

  Future<List<TaskEvent>> getTaskHistory(int taskId) async {
    final result = await _method.invokeMethod('getTaskHistory', {'id': taskId});
    final list = List<Map<dynamic, dynamic>>.from(result as List);
    return list
        .map((m) => TaskEvent.fromMap(Map<String, dynamic>.from(m)))
        .toList();
  }

  Future<void> confirmTask(int id, int dueAtMillis) async {
    await _method.invokeMethod('confirmTask', {'id': id, 'dueAt': dueAtMillis});
  }

  Future<void> completeTask(int id) async {
    await _method.invokeMethod('completeTask', {'id': id});
  }

  Future<List<ReviewItem>> listReviews() async {
    final result = await _method.invokeMethod('listReviews');
    final list = List<Map<dynamic, dynamic>>.from(result as List);
    return list
        .map((m) => ReviewItem.fromMap(Map<String, dynamic>.from(m)))
        .toList();
  }

  Future<void> resolveReview({
    required int messageId,
    required String decision,
    int? taskId,
    int? dueAtMillis,
    List<int?>? dueAtMillisList,
    bool? confirmed,
  }) async {
    final arguments = <String, Object>{
      'messageId': messageId,
      'decision': decision,
    };
    if (taskId != null) arguments['taskId'] = taskId;
    if (dueAtMillis != null) arguments['dueAtMillis'] = dueAtMillis;
    if (dueAtMillisList != null) {
      arguments['dueAtMillisList'] = dueAtMillisList;
    }
    if (confirmed != null) arguments['confirmed'] = confirmed;
    await _method.invokeMethod('resolveReview', arguments);
  }

  Future<void> submitPastedMessage(String text) async {
    await _method.invokeMethod('submitPastedMessage', {'text': text});
  }

  Future<void> scheduleTestAlarm(int seconds) async {
    await _method.invokeMethod('scheduleTestAlarm', {'seconds': seconds});
  }
}
