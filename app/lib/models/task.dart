class Task {
  final int id;
  final String groupKey;
  final String type;
  final String? course;
  final String title;
  final int dueAt;
  final String status;
  final bool confirmed;
  final int updatedAt;

  Task({
    required this.id,
    required this.groupKey,
    required this.type,
    this.course,
    required this.title,
    required this.dueAt,
    required this.status,
    required this.confirmed,
    required this.updatedAt,
  });

  factory Task.fromMap(Map<String, dynamic> map) {
    return Task(
      id: map['id'] as int,
      groupKey: map['groupKey'] as String,
      type: map['type'] as String,
      course: map['course'] as String?,
      title: map['title'] as String,
      dueAt: map['dueAt'] as int,
      status: map['status'] as String,
      confirmed: map['confirmed'] as bool,
      updatedAt: map['updatedAt'] as int,
    );
  }

  Task copyWith({int? dueAt, String? status, bool? confirmed, int? updatedAt}) {
    return Task(
      id: id,
      groupKey: groupKey,
      type: type,
      course: course,
      title: title,
      dueAt: dueAt ?? this.dueAt,
      status: status ?? this.status,
      confirmed: confirmed ?? this.confirmed,
      updatedAt: updatedAt ?? this.updatedAt,
    );
  }

  bool get isActive => status == 'ACTIVE';
  bool get isCancelled => status == 'CANCELLED';
  bool get isDone => status == 'DONE';

  DateTime get dueDateTime =>
      DateTime.fromMillisecondsSinceEpoch(dueAt, isUtc: false);
}
