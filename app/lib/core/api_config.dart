import 'package:flutter/foundation.dart';

class ApiConfig {
  static const _buildTimeBaseUrl = String.fromEnvironment('API_BASE_URL');

  static String get baseUrl {
    if (_buildTimeBaseUrl.isNotEmpty) {
      final value = _buildTimeBaseUrl.trim().replaceFirst(RegExp(r'/+$'), '');
      final uri = Uri.tryParse(value);
      if (uri == null ||
          !uri.hasAuthority ||
          uri.host.isEmpty ||
          (uri.scheme != 'https' && !(kDebugMode && uri.scheme == 'http')) ||
          uri.hasQuery ||
          uri.hasFragment) {
        return '';
      }
      return value;
    }
    return kDebugMode ? 'http://10.0.2.2:3000' : '';
  }
}
