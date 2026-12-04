// Dart side of kr.dot.tripbook/making (android/.../Making.kt): the "책 만드는 중" foreground notification while the
// AI editor works, and "책이 다 됐어요" when the person is not looking at the app.
import 'package:flutter/services.dart';

const _ch = MethodChannel('kr.dot.tripbook/making');

// One service for every job (a picking and a write can overlap now that both can be left). Each job has a tag; the
// ongoing notification shows the newest job still running (review 11-29: an ended pick's text stayed up while a write
// went on), and the service stops when the last one ends.
final _jobs = <String, (String, String, int)>{}; // tag -> head, text, start (ms since epoch), oldest first

Future<void> _show() {
  final (head, text, at) = _jobs.values.last;
  return _ch.invokeMethod('start', {'head': head, 'text': text, 'when': at}).catchError((_) {});
}

/// The ongoing notification: [head] is its title, [text] the line under it (operator 11-29: say what and how long).
Future<void> makingStart(String tag, String head, String text) {
  _jobs[tag] = (head, text, DateTime.now().millisecondsSinceEpoch);
  return _show();
}

/// The ongoing notification of a write.
Future<void> makingWriteStart(String book, String title) => makingStart(
    'write:$book', '${title.isEmpty ? '책' : "'$title'"} 만드는 중 · 보통 2~3분', 'AI 편집자가 글을 쓰고 있어요 · 다 되면 알려 드릴게요');

/// Job [tag] ended and they should hear it: [head] ("책이 다 됐어요" unless given) over [title]; a tap opens [book].
Future<void> makingDone(String tag, String title, String? book, {String? head}) async {
  _jobs.remove(tag);
  await _ch.invokeMethod('done', {'title': title, 'book': book, 'head': ?head, 'stop': _jobs.isEmpty}).catchError((_) {});
  if (_jobs.isNotEmpty) await _show();
}

/// Job [tag] ended quietly.
Future<void> makingStop(String tag) {
  _jobs.remove(tag);
  return _jobs.isEmpty ? _ch.invokeMethod('stop').catchError((_) {}) : _show();
}

/// The book the app was opened for from a "다 됐어요" notification (once), or null.
Future<String?> takeLaunchBook() async {
  try {
    return await _ch.invokeMethod<String>('takeLaunch');
  } on PlatformException {
    return null;
  } on MissingPluginException {
    return null;
  }
}

/// A "다 됐어요" tap while the app is open.
void onOpenBook(void Function(String book) f) => _ch.setMethodCallHandler((c) async {
      if (c.method == 'open' && c.arguments is String) f(c.arguments as String);
    });

/// The phone's ANDROID_ID (kr.dot.tripbook/device): free books are counted by it on the server. Null off Android.
Future<String?> deviceId() async {
  try {
    return await const MethodChannel('kr.dot.tripbook/device').invokeMethod<String>('id');
  } on PlatformException {
    return null;
  } on MissingPluginException {
    return null;
  }
}

/// Opens [url] in the phone's browser (kr.dot.tripbook/device); false when nothing could open it.
Future<bool> openUrl(String url) async {
  try {
    return await const MethodChannel('kr.dot.tripbook/device').invokeMethod<bool>('open', url) ?? false;
  } on PlatformException {
    return false;
  } on MissingPluginException {
    return false;
  }
}

/// When the clipboard last changed (ms; Android 8+), read from its description only: no "pasted" notice. Null = unknown.
Future<int?> clipStamp() async {
  try {
    return await const MethodChannel('kr.dot.tripbook/device').invokeMethod<int>('clipStamp');
  } on PlatformException {
    return null;
  } on MissingPluginException {
    return null;
  }
}
