class WhatsAppGroup {
  final String groupKey;
  final String name;
  final bool enabled;

  WhatsAppGroup({
    required this.groupKey,
    required this.name,
    required this.enabled,
  });

  factory WhatsAppGroup.fromMap(Map<String, dynamic> map) {
    return WhatsAppGroup(
      groupKey: map['groupKey'] as String,
      name: map['name'] as String,
      enabled: map['enabled'] as bool,
    );
  }
}
