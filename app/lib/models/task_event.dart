class TaskEvent {
  final int id;
  final int taskId;
  final int messageId;
  final String action;
  final int? oldDueAt;
  final int? newDueAt;
  final int createdAt;
  final String? sourceText;
  final String? sourceSender;
  final int? sourceSentAt;

  TaskEvent({
    required this.id,
    required this.taskId,
    required this.messageId,
    required this.action,
    this.oldDueAt,
    this.newDueAt,
    required this.createdAt,
    this.sourceText,
    this.sourceSender,
    this.sourceSentAt,
  });

  factory TaskEvent.fromMap(Map<String, dynamic> map) {
    return TaskEvent(
      id: map['id'] as int,
      taskId: map['taskId'] as int,
      messageId: map['messageId'] as int,
      action: map['action'] as String,
      oldDueAt: map['oldDueAt'] as int?,
      newDueAt: map['newDueAt'] as int?,
      createdAt: map['createdAt'] as int,
      sourceText: map['sourceText'] as String?,
      sourceSender: map['sourceSender'] as String?,
      sourceSentAt: map['sourceSentAt'] as int?,
    );
  }
}
