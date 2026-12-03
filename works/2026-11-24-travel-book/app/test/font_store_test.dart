// Fonts that are downloaded, not bundled: arrive whole or not at all, one file at a time, prefetch never blocks a tap.
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/book/font_store.dart';
import 'package:tripbook/core/edit.dart' show retiredFonts;

void main() {
  late Directory tmp;
  late List<String> asked;
  late bool online;
  FontStore store({Duration gap = Duration.zero}) => FontStore(Directory('${tmp.path}/fonts'), baseUrl: 'https://w', gap: gap, fetch: (url) async {
        asked.add(url.split('/').last);
        await Future<void>.delayed(const Duration(milliseconds: 5));
        return online ? List.filled(2048, 7) : null;
      });
  setUp(() {
    tmp = Directory.systemTemp.createTempSync('fonts');
    asked = [];
    online = true;
  });
  tearDown(() => tmp.deleteSync(recursive: true));

  test('a bundled or unknown family is always there; a downloaded one only when every file is', () async {
    final s = store();
    expect(s.has(null), isTrue);
    expect(s.has('Pretendard'), isTrue);
    expect(s.has('Gowun Batang'), isFalse);
    expect(await s.ensure('Gowun Batang'), isTrue);
    expect(s.has('Gowun Batang'), isTrue);
    expect(asked, ['GowunBatang-Regular.woff2', 'GowunBatang-Bold.woff2']);
    expect(Directory('${tmp.path}/fonts').listSync().whereType<File>().any((f) => f.path.endsWith('.part')), isFalse);
  });

  test('cached forever: a second ask downloads nothing, and the views are told once per arrival', () async {
    final s = store();
    var told = 0;
    s.changed.addListener(() => told++);
    await s.ensure('Jua');
    await s.ensure('Jua');
    expect(asked, ['Jua-Regular.woff2']);
    expect(told, 1);
  });

  test('offline: false, nothing half-written, the picker can say so, and a later try works', () async {
    final s = store();
    online = false;
    expect(await s.ensure('Jua'), isFalse);
    expect(s.has('Jua'), isFalse);
    expect(s.failed('Jua'), isTrue);
    expect(Directory('${tmp.path}/fonts').listSync(), isEmpty);
    online = true;
    expect(await s.ensure('Jua'), isTrue);
    expect(s.failed('Jua'), isFalse);
  });

  test('a body too small to be a font is refused (a stray error page)', () async {
    final s = FontStore(Directory('${tmp.path}/fonts'), baseUrl: 'https://w', fetch: (_) async => [1, 2, 3]);
    expect(await s.ensure('Jua'), isFalse);
    expect(s.has('Jua'), isFalse);
  });

  test('prefetch: every missing pickable font, sequentially, skipping what is cached; retired ones only on demand; offline it stops after the first miss', () async {
    final s = store();
    await s.ensure('Orbit');
    asked.clear();
    await s.prefetchAll();
    final pickable = downloadableFonts.keys.where((f) => !retiredFonts.contains(f));
    expect(asked.contains('Orbit-Regular.woff2'), isFalse);
    expect(pickable.every(s.has), isTrue);
    expect(asked.length, pickable.expand((f) => downloadableFonts[f]!).length - 1);
    expect(retiredFonts.any(s.has), isFalse); // an older book's pick is fetched when that book is shown (forBook)
    s.forBook({'style': {'font': 'Jua'}});
    expect(asked.last, 'Jua-Regular.woff2'); // asked at once
    await s.ensure('Jua'); // joins the download in flight
    expect(s.has('Jua'), isTrue);
    final t = store();
    Directory('${tmp.path}/fonts').listSync().forEach((e) => e.deleteSync());
    online = false;
    asked.clear();
    await t.prefetchAll();
    expect(asked.length, 1); // the first file failed: the rest would fail the same way
  });

  test('a tap does not wait behind the prefetch: the tapped font is next after the file in flight', () async {
    final s = store();
    final all = s.prefetchAll();
    await Future<void>.delayed(const Duration(milliseconds: 1));
    await s.ensure('Poor Story');
    expect(s.has('Poor Story'), isTrue);
    final tapped = asked.indexOf('PoorStory-Regular.woff2');
    expect(tapped, lessThanOrEqualTo(downloadableFonts.values.first.length), reason: 'asked: $asked'); // after the family in flight, before the rest
    await all;
    expect(asked.length, greaterThan(tapped + 1)); // the prefetch went on afterwards
  });
}
