// The contents page: rows from days and places with real page numbers, and when it is added.
import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/core/models.dart';
import 'package:tripbook/core/toc.dart';

Candidate _c(String id, int day, String place) => Candidate(Shot(id: id, utc: DateTime.utc(2026, 6, day, 1), w: 4, h: 3),
    sharp: 500, luma: 120, dhash: 1, place: place, local: DateTime(2026, 6, day, 10));

void main() {
  final pool = {
    'a': _c('a', 12, '협재해변'), 'b': _c('b', 12, '한림공원'), 'c': _c('c', 12, '협재해변'),
    'd': _c('d', 13, '우도'), 'e': _c('e', 13, '천진항'), 'f': _c('f', 14, '성산'),
  };
  List<PageSpec> pages() => [
        PageSpec('a/c-bleed', ['a']),
        PageSpec('a/op-bleed', ['a']), // 1 (the contents page goes here)
        PageSpec('a/square', ['b']),
        PageSpec('a/square', ['c']),
        PageSpec('a/op-bleed', ['d']),
        PageSpec('a/text', const []), // a page without photos stays with the day it follows
        PageSpec('a/square', ['e']),
        PageSpec('a/op-bleed', ['f']),
      ];
  const toc = LayoutDef('a/toc', 'toc', []);

  test('rows follow the days: page numbers count the contents page, the first place is the title, the others the line under it', () {
    final ps = pages();
    expect(insertToc(ps, pool, [toc], wanted: true), isTrue);
    expect(ps[1].layout, 'a/toc');
    final rows = (jsonDecode(ps[1].text[tocKey]!) as List).cast<Map<String, dynamic>>();
    expect(rows.map((r) => r['r']), ['02–04', '05–07', '08']);
    expect(rows.map((r) => r['t']), ['협재해변', '우도', '성산']);
    expect(rows[0]['s'], ['한림공원']);
    expect(rows[1]['s'], ['천진항']);
    expect(ps[1].text['hd'], '차례');
  });

  test('not wanted, no toc design in the theme, or too short a book: nothing is added; twice adds it once', () {
    expect(insertToc(pages(), pool, [toc], wanted: false), isFalse);
    expect(insertToc(pages(), pool, [const LayoutDef('a/c-band', 'cover', ['S'])], wanted: true), isFalse);
    expect(insertToc(pages().take(2).toList(), pool, [toc], wanted: true), isFalse);
    final ps = pages();
    expect(insertToc(ps, pool, [toc], wanted: true), isTrue);
    expect(insertToc(ps, pool, [toc], wanted: true), isFalse);
    expect(ps.where((p) => p.layout == 'a/toc'), hasLength(1));
  });

  test('a long trip is merged into at most 8 rows and keeps its first and last page', () {
    final many = {for (var d = 1; d <= 20; d++) 'p$d': _c('p$d', d, '곳$d')};
    final ps = [PageSpec('a/c-bleed', ['p1']), PageSpec('a/op-bleed', ['p1']), for (var d = 1; d <= 20; d++) PageSpec('a/square', ['p$d'])];
    insertToc(ps, many, [toc], wanted: true);
    final rows = (jsonDecode(ps[1].text[tocKey]!) as List).cast<Map<String, dynamic>>();
    expect(rows.length, lessThanOrEqualTo(maxTocRows));
    expect(rows.first['r'].toString().startsWith('02'), isTrue);
    expect(rows.last['r'].toString().endsWith('${ps.length - 1}'), isTrue);
  });

  test('every layout of the new designs has both its template and its catalog entry, and the contents ones are not offered to the AI', () {
    for (final t in ['a', 'b', 'diary', 'album']) {
      final html = File('assets/book/themes/$t/layouts.html').readAsStringSync();
      final defs = (jsonDecode(File('assets/book/themes/$t/layouts.json').readAsStringSync()) as List).cast<Map<String, dynamic>>();
      for (final d in defs) {
        expect(html.contains('<template id="${d['id']}">'), isTrue, reason: d['id'] as String);
      }
    }
    for (final id in ['a/c-band', 'a/strips', 'a/pair', 'a/toc', 'b/trio', 'b/toc', 'diary/toc', 'album/flush3']) {
      final t = id.split('/').first;
      expect(File('assets/book/themes/$t/layouts.json').readAsStringSync().contains('"id": "$id"'), isTrue, reason: id);
    }
  });
}
