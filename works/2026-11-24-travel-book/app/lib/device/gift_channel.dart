// 선물받은 책: the Android side copies an opened .tbook to the cache and hands Dart its path (kr.dot.tripbook/gift).
import 'package:flutter/services.dart';

const _ch = MethodChannel('kr.dot.tripbook/gift');

/// The .tbook the app was opened with (once), as a cache file path, or null.
Future<String?> takeIncomingGift() async {
  try {
    return await _ch.invokeMethod<String>('take');
  } on PlatformException {
    return null;
  } on MissingPluginException {
    return null;
  }
}

/// A .tbook opened while the app is running: [f] runs, and then asks [takeIncomingGift].
void onIncomingGift(void Function() f) => _ch.setMethodCallHandler((c) async {
      if (c.method == 'incoming') f();
    });

/// Text sent to the share screen [to] (a component the share sheet reported, `package/activity`), or through the share
/// sheet when [to] is null or cannot be opened.
Future<void> sendTextTo(String? to, String text) async {
  try {
    await _ch.invokeMethod('sendText', {'to': to, 'text': text});
  } on PlatformException {
    // nothing sent: the file already went
  } on MissingPluginException {
    // not Android
  }
}
