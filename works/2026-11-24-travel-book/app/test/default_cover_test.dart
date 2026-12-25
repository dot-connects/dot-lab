// core/default_cover.dart: a book gets the cover its theme was chosen by, in the photo shape it has.
import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/core/default_cover.dart';
import 'package:tripbook/core/models.dart';
import 'package:tripbook/core/plan_check.dart' show pickableThemes;

List<LayoutDef> _defs(String t) => [for (final j in jsonDecode(File('assets/book/themes/$t/layouts.json').readAsStringSync()) as List) LayoutDef.fromJson(j as Map<String, dynamic>)];
Shot _shot(int w, int h) => Shot(id: 'x', utc: DateTime.utc(2026, 6, 12), relPath: '', w: w, h: h);

void main() {
  test('every theme has a cover for a tall and a wide photo; its own design whenever the photo fits it', () {
    for (final t in pickableThemes) {
      final defs = _defs(t);
      expect(defs.any((d) => d.id == themeCover[t] && d.kind == 'cover' && !d.retired), isTrue, reason: t);
      for (final s in [_shot(3, 4), _shot(4, 3)]) {
        expect(coverFor(t, defs, s), isNotNull, reason: t);
      }
    }
    expect(coverFor('a', _defs('a'), _shot(3, 4))!.id, 'a/c-plate');
    expect(coverFor('b', _defs('b'), _shot(4, 3))!.id, 'b/c-window');
    expect(coverFor('b', _defs('b'), _shot(3, 4))!.slots.single, 'P');
  });

  test('the editor\'s other cover design becomes the theme\'s own, its words stay, the app dates it', () {
    final c = Candidate(_shot(3, 4), sharp: 1, luma: 1, dhash: 1, place: '제주', local: DateTime(2026, 6, 12));
    final pages = [PageSpec('a/c-bleed', ['x'], text: {'title': '제주', 'period': '6월의 사흘'}), PageSpec('a/square', ['x'])];
    useThemeCover('a', pages, _defs('a'), {'x': c}, DateTime(2026, 6, 12), DateTime(2026, 6, 14));
    expect((pages[0].layout, pages[0].text['title'], pages[0].text['period']), ('a/c-plate', '제주', '2026년 6월 12일 – 14일'));
    expect(pages[1].layout, 'a/square');
  });
}
