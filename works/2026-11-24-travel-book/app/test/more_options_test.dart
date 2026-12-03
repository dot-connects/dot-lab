// r39 D: the options that must not lie. 넣을 쪽 chips follow layouts.json, 숫자 쪽 is gone, 지도 off drops the route page.
import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/core/book.dart';
import 'package:tripbook/core/models.dart';
import 'package:tripbook/pipeline.dart';
import 'package:tripbook/ui/new_book/book_shape.dart';

void main() {
  test('the 넣을 쪽 theme lists are what each theme\'s layouts.json has', () {
    for (final (page, kind) in const [('map', 'map'), ('toc', 'toc')]) {
      final has = <String>[];
      for (final d in Directory('assets/book/themes').listSync().whereType<Directory>()) {
        final j = jsonDecode(File('${d.path}/layouts.json').readAsStringSync());
        final kinds = ((j is List ? j : j['layouts']) as List).map((x) => (x as Map)['kind']).toSet();
        if (kinds.contains(kind)) has.add(d.uri.pathSegments.where((s) => s.isNotEmpty).last);
      }
      expect(pageThemes[page]!.toSet(), has.toSet(), reason: page);
    }
  });

  test('numbers is not an option any more: not by default, and dropped from an older saved book', () {
    expect(BookOptions().extras.contains('numbers'), isFalse);
    final old = BookOptions.fromJson({...BookOptions().toJson(), 'extras': ['numbers', 'map', 'video']});
    expect(old.extras, {'map', 'video'});
    expect(jsonEncode(old.toJson()).contains('numbers'), isFalse); // what the pipeline sends
  });

  test('동선 지도 off: the route layouts are not offered even when the route was fetched earlier', () {
    final defs = [const LayoutDef('a/photo', 'photo', ['A']), const LayoutDef('a/route', 'map', ['A'])];
    Book book(Set<String> extras) => Book(
        id: 'b', from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), opts: BookOptions()..extras = extras, theme: 'a',
        pool: const [], picks: const [], map: {'base': 'x', 'stops': <dynamic>[], 'legs': <dynamic>[], 'km': 3});
    expect(offered(defs, book({'map'})).map((d) => d.id), contains('a/route'));
    expect(offered(defs, book({'video'})).map((d) => d.id), ['a/photo']);
  });
}
