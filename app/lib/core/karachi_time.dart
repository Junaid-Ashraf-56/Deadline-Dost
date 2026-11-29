import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

class KarachiTime {
  static const _offset = Duration(hours: 5);

  static DateTime wallTime(int epochMillis) {
    return DateTime.fromMillisecondsSinceEpoch(
      epochMillis,
      isUtc: true,
    ).add(_offset);
  }

  static DateTime pickerDate(int epochMillis) {
    final value = wallTime(epochMillis);
    return DateTime(value.year, value.month, value.day);
  }

  static TimeOfDay pickerTime(int epochMillis) {
    final value = wallTime(epochMillis);
    return TimeOfDay(hour: value.hour, minute: value.minute);
  }

  static int toEpochMillis(DateTime date, TimeOfDay time) {
    return DateTime.utc(
      date.year,
      date.month,
      date.day,
      time.hour,
      time.minute,
    ).subtract(_offset).millisecondsSinceEpoch;
  }

  static String format(int epochMillis) {
    return DateFormat('EEE, d MMM yyyy · h:mm a').format(wallTime(epochMillis));
  }
}
