// Fonts the person can pick that are not a theme's own are not in the APK (size): the app downloads them into its own
// storage (<documents>/fonts) from the Worker (/fonts/<file>.woff2, KS X 1001 + Latin, OFL) and the book runtime adds them
// from /fonts/. All of them are prefetched in the background while a book is made (or a gift opened), one file at a time, so
// that picking a font in 다듬기 is instant; a pick whose file is missing falls back to the theme's font and swaps when the
// file arrives. Nothing here blocks: downloads are async IO, a file appears only after it is fully written (rename).
import 'dart:async';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

import '../core/edit.dart' show retiredFonts;

/// CSS family -> the woff2 files it needs (the same names as worker/public/fonts and book.js FONT_FILES).
const downloadableFonts = <String, List<String>>{
  // the pickable ones (operator 12-04); Yeon Sung is also the album's pen (fetched at start-up)
  'Gaegu': ['Gaegu-Light.woff2', 'Gaegu-Regular.woff2', 'Gaegu-Bold.woff2'],
  'Diphylleia': ['Diphylleia-Regular.woff2'],
  'NanumSquare Neo': ['NanumSquareNeo-aLt.woff2', 'NanumSquareNeo-bRg.woff2', 'NanumSquareNeo-cBd.woff2', 'NanumSquareNeo-dEb.woff2'],
  'LINE Seed KR': ['LINESeedKR-Th.woff2', 'LINESeedKR-Rg.woff2', 'LINESeedKR-Bd.woff2'],
  'Sunflower': ['Sunflower-Light.woff2', 'Sunflower-Medium.woff2', 'Sunflower-Bold.woff2'],
  'Orbit': ['Orbit-Regular.woff2'],
  'Yeon Sung': ['YeonSung-Regular.woff2'],
  // retired picks (core/edit.dart retiredFonts): only fetched when a book that uses one is shown, never prefetched
  'Gowun Batang': ['GowunBatang-Regular.woff2', 'GowunBatang-Bold.woff2'],
  'Gowun Dodum': ['GowunDodum-Regular.woff2'],
  'Do Hyeon': ['DoHyeon-Regular.woff2'],
  'IBM Plex Sans KR': ['IBMPlexSansKR-Regular.woff2', 'IBMPlexSansKR-SemiBold.woff2'],
  'Nanum Myeongjo': ['NanumMyeongjo-Regular.woff2', 'NanumMyeongjo-Bold.woff2'],
  'Hahmlet': ['Hahmlet.woff2'],
  'Jua': ['Jua-Regular.woff2'],
  'Hi Melody': ['HiMelody-Regular.woff2'],
  'Poor Story': ['PoorStory-Regular.woff2'],
  'Nanum Pen Script': ['NanumPenScript-Regular.woff2'],
};

/// Fetches [url]: the bytes, or null when it cannot be had (offline, a status other than 200, a timeout).
typedef FontFetch = Future<List<int>?> Function(String url);

Future<List<int>?> httpFontFetch(String url) async {
  try {
    final r = await http.get(Uri.parse(url)).timeout(const Duration(seconds: 15));
    return r.statusCode == 200 ? r.bodyBytes : null;
  } catch (_) {
    return null;
  }
}

class FontStore {
  final Directory dir;
  final String baseUrl; // the Worker's origin
  final FontFetch fetch;
  final Duration gap; // a breath between prefetched files: low priority
  FontStore(this.dir, {required this.baseUrl, FontFetch? fetch, this.gap = const Duration(milliseconds: 400)}) : fetch = fetch ?? httpFontFetch {
    dir.createSync(recursive: true);
  }

  /// Bumps when a font finished arriving: the book views draw again with it.
  final changed = ValueNotifier<int>(0);
  final _failed = <String>{}; // families whose last download failed (offline): the picker may say so
  final _first = <String>[]; // asked for by a tap: ahead of the prefetch
  final _bulk = <String>[];
  final _waiting = <String, List<Completer<bool>>>{};
  bool _running = false;

  bool _hasFile(String file) => File('${dir.path}/$file').existsSync();

  /// A bundled family always counts as there; a downloaded one when every file is.
  bool has(String? family) => family == null || !downloadableFonts.containsKey(family) || downloadableFonts[family]!.every(_hasFile);

  /// The last attempt for [family] found no network (or no file on the server).
  bool failed(String family) => _failed.contains(family);

  /// Makes sure [family] is stored (asked for by a tap): ahead of the prefetch, one download at a time; false when it could
  /// not be had (the caller keeps the theme's font meanwhile).
  Future<bool> ensure(String family) {
    if (has(family)) return Future.value(true);
    final c = Completer<bool>();
    (_waiting[family] ??= []).add(c);
    if (!_first.contains(family)) _first.add(family);
    _bulk.remove(family);
    _run();
    return c.future;
  }

  /// A book about to be drawn (bookJs): a downloaded font it uses that is not stored yet (a retired pick of an older or
  /// gifted book) is fetched now; [changed] then draws it again.
  void forBook(Map<String, Object?> js) {
    final f = (js['style'] as Map?)?['font'];
    if (f is String && !has(f)) unawaited(ensure(f));
  }

  /// Every pickable font that is missing, in the background, sequentially. Safe to call again and again.
  Future<void> prefetchAll() async {
    for (final f in downloadableFonts.keys.where((f) => !retiredFonts.contains(f))) {
      if (!has(f) && !_bulk.contains(f) && !_first.contains(f)) _bulk.add(f);
    }
    await _run();
  }

  Future<void> _run() async {
    if (_running) return;
    _running = true;
    try {
      while (_first.isNotEmpty || _bulk.isNotEmpty) {
        final tapped = _first.isNotEmpty, family = tapped ? _first.removeAt(0) : _bulk.removeAt(0);
        final ok = await _download(family);
        for (final c in _waiting.remove(family) ?? const <Completer<bool>>[]) {
          c.complete(ok);
        }
        if (!ok && !tapped) _bulk.clear(); // offline: the rest would fail the same way; the next making tries again
        if (_bulk.isNotEmpty && _first.isEmpty) await Future<void>.delayed(gap);
      }
    } finally {
      _running = false;
    }
  }

  Future<bool> _download(String family) async {
    final files = downloadableFonts[family];
    if (files == null) return true;
    for (final file in files) {
      if (_hasFile(file)) continue; // resumable: what is there stays
      final bytes = await fetch('$baseUrl/fonts/$file');
      if (bytes == null || bytes.length < 1024) {
        _failed.add(family);
        return false;
      }
      final part = File('${dir.path}/$file.part');
      try {
        await part.writeAsBytes(bytes, flush: true);
        await part.rename('${dir.path}/$file'); // the file exists only when it is whole
      } catch (_) {
        _failed.add(family);
        try {
          if (await part.exists()) await part.delete();
        } catch (_) {}
        return false;
      }
    }
    _failed.remove(family);
    changed.value++;
    return true;
  }
}

/// The app's one store (set at start-up; null in tests that do not need it).
FontStore? fontStore;
