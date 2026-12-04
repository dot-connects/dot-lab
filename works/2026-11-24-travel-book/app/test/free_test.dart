// 자유 다듬기 (r42): frames placed by hand live in PageSpec.free, survive the book JSON and .tbook, and are edited with undo.
import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/core/book.dart';
import 'package:tripbook/core/edit.dart';
import 'package:tripbook/core/models.dart';
import 'package:tripbook/core/tbook.dart';

final _defs = [
  for (final j in jsonDecode(File('assets/book/themes/a/layouts.json').readAsStringSync()) as List) LayoutDef.fromJson(j as Map<String, dynamic>),
];

Candidate _c(String id) => Candidate(Shot(id: id, utc: DateTime.utc(2026, 6, 12, 1), w: 4, h: 3, lat: 33.4, lng: 126.5),
    sharp: 500, luma: 120, dhash: 1, local: DateTime(2026, 6, 12, 10));

Book _book() => Book(
    id: 'b1', from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 13), opts: BookOptions(), theme: 'a', title: '제주', cover: 'p0',
    stage: 'written', unlocked: true,
    pool: [for (var i = 0; i < 9; i++) _c('p$i')],
    picks: [for (var i = 0; i < 5; i++) Pick('p$i', '', 90)],
    pages: [
      PageSpec('a/c-bleed', ['p0'], text: {'title': '제주', 'period': '6.12'}),
      PageSpec('a/strip3', ['p1', 'p2', 'p3'], text: {'cap': '협재'}),
      PageSpec('a/plate', ['p4'], text: {'cap': '바다'}),
    ]);

const _f = FreeFrame(x: 10, y: 12.5, w: 40, h: 30, r: -8, z: 2);
const _t = FreeFrame(x: 8, y: 90, w: 60, r: 0, z: 3, k: 1.4);

Book _roundTrip(Book b) => Book.fromJson(jsonDecode(jsonEncode(b.toJson())) as Map<String, dynamic>);

void main() {
  test('free frames survive the book JSON; a page without them writes no free key (old books read as before)', () {
    final b = _book();
    b.pages[1].free['s1'] = _f;
    b.pages[1].free['t:cap'] = _t;
    final got = _roundTrip(b);
    expect(got.pages[1].free, {'s1': _f, 't:cap': _t});
    expect(got.pages[1].free['t:cap']!.h, isNull); // a text frame's height follows its words
    expect(b.pages[0].toJson().containsKey('free'), isFalse);
    // an old book (no free key) reads as an empty map
    final old = PageSpec.fromJson({'layout': 'a/bleed', 'ids': ['p1'], 'crop': ['50% 50%'], 'text': <String, String>{}});
    expect(old.free, isEmpty);
  });

  test('a frame from the runtime: numbers of any JSON kind, z as int; a broken frame is refused', () {
    final f = FreeFrame.fromJson({'x': 1, 'y': 2.5, 'w': 30, 'h': 20, 'r': 90, 'z': 4.0});
    expect((f.x, f.y, f.w, f.h, f.r, f.z, f.k), (1.0, 2.5, 30.0, 20.0, 90.0, 4, null));
    expect(() => FreeFrame.fromJson({'x': 'a', 'y': 2, 'w': 3}), throwsA(anything));
    expect(() => FreeFrame.fromJson({'x': 1, 'y': 2, 'w': -3, 'h': 2}), throwsA(anything)); // no size: not a frame
  });

  test('setFrame: one undo, the check chip counts frames, clearFrame puts one back', () {
    final e = BookEdit(_book(), _defs);
    expect(e.framesChanged, 0);
    e.setFrame(1, 's1', _f);
    expect(e.b.pages[1].free['s1'], _f);
    expect(e.changed(EditStep.photos), isTrue);
    expect(e.framesChanged, 1);
    e.setFrame(1, 't:cap', _t);
    expect(e.framesChanged, 2);
    e.undo(EditStep.photos);
    expect(e.b.pages[1].free.keys, ['s1']);
    e.setFrame(1, 's1', _f); // the same frame again: nothing new to undo
    e.undo(EditStep.photos);
    expect(e.b.pages[1].free, isEmpty);
    expect(e.canUndo(EditStep.photos), isFalse);
    e.setFrame(1, 's1', _f);
    e.clearFrame(1, 's1');
    expect(e.b.pages[1].free, isEmpty);
    expect(e.changed(EditStep.photos), isFalse);
    e.undo(EditStep.photos);
    expect(e.b.pages[1].free['s1'], _f);
  });

  test('되돌리기 on the photo step clears the frames (and can be taken back); the opened book is untouched', () {
    final book = _book();
    final e = BookEdit(book, _defs);
    e.setFrame(0, 's0', _f);
    e.setFrame(2, 't:cap', _t);
    e.reset(EditStep.photos);
    expect([for (final p in e.b.pages) p.free.length], [0, 0, 0]);
    expect(e.changed(EditStep.photos), isFalse);
    e.undo(EditStep.photos);
    expect(e.b.pages[0].free['s0'], _f);
    expect(e.b.pages[2].free['t:cap'], _t);
    expect(book.pages.every((p) => p.free.isEmpty), isTrue);
  });

  test('a layout change drops that page\'s frames; a swap keeps them; another cover shape drops the cover\'s', () {
    final e = BookEdit(_book(), _defs);
    e.setFrame(1, 's0', _f);
    e.setFrame(2, 's0', _f);
    e.swap(2, 0, 'p7');
    expect(e.b.pages[2].free['s0'], _f);
    expect(e.remove(1, 2, const []), RemoveResult.closedUp);
    expect(e.b.pages[1].free, isEmpty);
    e.setFrame(0, 's0', _f);
    e.setCoverLayout('a/c-bleed'); // the same shape again keeps it
    expect(e.b.pages[0].free['s0'], _f);
    e.setCoverLayout('a/c-paper');
    expect(e.b.pages[0].free, isEmpty);
  });

  test('applyTo copies the frames into the saved book', () {
    final into = _book(), e = BookEdit(into, _defs);
    e.setFrame(1, 's2', _f);
    e.applyTo(into);
    expect(into.pages[1].free['s2'], _f);
    e.setFrame(1, 's2', const FreeFrame(x: 1, y: 1, w: 20, h: 20));
    expect(into.pages[1].free['s2'], _f, reason: 'later edits never reach the saved book');
  });

  test('a rotated photo (fourth crop number) or a placed frame makes the gift a version 2 file', () {
    final b = _book();
    expect(tbookVersionOf(b), 1);
    b.pages[1].crop[0] = '40% 50% 1.20 12';
    expect(tbookVersionOf(b), 2);
    b.pages[1].crop[0] = '40% 50% 1.20 0';
    expect(tbookVersionOf(b), 1);
    b.pages[2].free['s0'] = _f;
    expect(tbookVersionOf(b), 2);
  });

  group('.tbook', () {
    late Directory tmp;
    setUp(() async => tmp = await Directory.systemTemp.createTemp('free'));
    tearDown(() async {
      if (await tmp.exists()) await tmp.delete(recursive: true);
    });

    Future<Directory> dir(Book b) async {
      final d = Directory('${tmp.path}/${b.id}');
      for (var i = 0; i < 9; i++) {
        await File('${d.path}/img/p$i.jpg').create(recursive: true).then((f) => f.writeAsBytes(List.filled(100, 7)));
      }
      return d;
    }

    test('frames travel in the gift (version 2) and come back the same', () async {
      final b = _book()..pages[1].free['s1'] = _f;
      final out = await packTbook(book: b, bookDir: await dir(b), out: File('${tmp.path}/g.tbook'));
      final got = await importTbook(file: out, booksRoot: Directory('${tmp.path}/me')..createSync(), newId: 'r1');
      expect(got.pages[1].free['s1'], _f);
      final r = readTbook(out);
      await r.close();
      expect(r.book.pages[1].free['s1'], _f);
    });

    test('an untouched book still packs as version 1 (older apps open it)', () async {
      final b = _book();
      final out = await packTbook(book: b, bookDir: await dir(b), out: File('${tmp.path}/v1.tbook'));
      final r = readTbook(out);
      await r.close();
      expect(r.book.pages.every((p) => p.free.isEmpty), isTrue);
      expect(await _manifestVersion(out), 1);
    });
  });

  test('privacy: the gift carries only the photos the book uses, not the time and place of every trip photo', () {
    final b = _book(); // pool p0..p8, pages use p0..p4
    final pool = [for (final p in giftJson(b)['pool'] as List) ((p as Map)['shot'] as Map)['id']];
    expect(pool, unorderedEquals(['p0', 'p1', 'p2', 'p3', 'p4']));
  });
}

Future<int> _manifestVersion(File f) async {
  // the manifest is the first stored entry: read it back the plain way
  final bytes = await f.readAsBytes();
  final s = latin1.decode(bytes.sublist(0, 400));
  return int.parse(RegExp(r'"version":(\d+)').firstMatch(s)!.group(1)!);
}
