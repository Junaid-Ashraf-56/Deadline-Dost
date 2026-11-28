class ReviewItem {
  final int id;
  final String dedupeKey;
  final String groupKey;
  final String sender;
  final String text;
  final int sentAt;
  final String status;
  final String? extractionJson;

  ReviewItem({
    required this.id,
    required this.dedupeKey,
    required this.groupKey,
    required this.sender,
    required this.text,
    required this.sentAt,
    required this.status,
    this.extractionJson,
  });

  factory ReviewItem.fromMap(Map<String, dynamic> map) {
    return ReviewItem(
      id: map['id'] as int,
      dedupeKey: map['dedupeKey'] as String,
      groupKey: map['groupKey'] as String,
      sender: map['sender'] as String,
      text: map['text'] as String,
      sentAt: map['sentAt'] as int,
      status: map['status'] as String,
      extractionJson: map['extractionJson'] as String?,
    );
  }
}
