// 다듬기 core: remove rules, undo, [원본] per step, and that the opened book is never touched until applyTo.
import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/core/book.dart';
import 'package:tripbook/book/font_store.dart' show downloadableFonts;
import 'package:tripbook/core/edit.dart';
import 'package:tripbook/core/models.dart';

final _defs = [
  for (final j in jsonDecode(File('assets/book/themes/a/layouts.json').readAsStringSync()) as List) LayoutDef.fromJson(j as Map<String, dynamic>),
];

Book _book() {
  final cs = [
    for (var i = 0; i < 9; i++)
      Candidate(Shot(id: 'p$i', utc: DateTime.utc(2026, 6, 12, 1, i), w: 4, h: 3), sharp: 500, luma: 120, dhash: i, local: DateTime(2026, 6, 12, 10, i)),
  ];
  return Book(id: 'b', from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 12), opts: BookOptions(), theme: 'a', pool: cs,
      picks: [for (final c in cs.take(6)) Pick(c.id, '', 90)], title: '제주', cover: 'p0', pages: [
    PageSpec('a/c-bleed', ['p0'], text: {'title': '제주', 'period': '6.12'}),
    PageSpec('a/strip3', ['p1', 'p2', 'p3'], text: {'cap': '협재'}),
    PageSpec('a/bleed', ['p4']),
    PageSpec('a/plate-text', ['p5'], text: {'cap': '바다', 'body': '길'}),
  ]);
}

LayoutDef _d(String id) => _defs.firstWhere((d) => d.id == id);

Book _bookWithVideo() {
  final b = _book();
  b.pool.add(Candidate(Shot(id: 'v1', utc: DateTime.utc(2026, 6, 12, 2), isVideo: true, durationMs: 20000, w: 4, h: 3),
      sharp: 500, luma: 120, dhash: 99, local: DateTime(2026, 6, 12, 11)));
  b.clips = [const Clip('v1', 4000, 8000)];
  return b;
}

void main() {
  test('clampTrim: 1-6 s inside the video, the handle the person moves wins', () {
    expect(clampTrim(4000, 8000, 20000, movedStart: true), (4000, 8000));
    expect(clampTrim(7500, 8000, 20000, movedStart: true), (7500, 8500)); // start pushed past end-1s: the end gives way
    expect(clampTrim(-500, 8000, 20000, movedStart: true), (0, 6000)); // the start is limited by the 6 s max: the end follows
    expect(clampTrim(1000, 12000, 20000, movedStart: false), (6000, 12000)); // end moved far: the start gives way
    expect(clampTrim(4000, 4200, 20000, movedStart: false), (3200, 4200)); // at least 1 s: the start gives way
    expect(clampTrim(15000, 30000, 20000, movedStart: true), (15000, 20000)); // never past the video
    expect(clampTrim(0, 0, 20000, movedStart: false), (0, 1000));
    expect(clampTrim(0, 800, 800, movedStart: true), (0, 800)); // a video shorter than 1 s plays whole
    expect(clampTrim(2000, 6000, 0, movedStart: true), (2000, 6000)); // unknown length: the clip's own end is the limit
  });

  test('a trim is kept in the working copy, survives the book JSON, and reaches the book only on applyTo', () {
    final real = _bookWithVideo(), e = BookEdit(real, _defs);
    final kept = e.setTrim('v1', 2000, 3300, movedStart: true);
    expect((kept!.startMs, kept.endMs), (2000, 3300));
    expect(e.trimmed, {'v1'});
    expect(e.changed(EditStep.photos), isTrue);
    expect(real.clips.single.startMs, 4000); // the opened book is untouched
    e.applyTo(real);
    final back = Book.fromJson(jsonDecode(jsonEncode(real.toJson())) as Map<String, dynamic>);
    expect((back.clips.single.startMs, back.clips.single.endMs), (2000, 3300));
    expect(e.setTrim('p1', 0, 2000, movedStart: true), isNull); // a photo has no clip
    e.reset(EditStep.photos);
    expect((e.b.clips.single.startMs, e.trimmed.isEmpty), (4000, true));
  });

  test('the opened book is untouched until applyTo', () {
    final real = _book(), e = BookEdit(real, _defs);
    e.setText(0, 'title', '바람의 섬');
    e.setCrop(1, 0, '20% 50%');
    e.remove(2, 0, []);
    expect(real.title, '제주');
    expect(real.pages[1].crop[0], '50% 50%');
    expect(real.pages.length, 4);
    e.applyTo(real);
    expect(real.title, '바람의 섬');
    expect(real.pages[0].text['title'], '바람의 섬');
    expect(real.pages.length, 3);
  });

  test('remove: a page never closes up into a retired design (r46: a/pair is kept only for old books)', () {
    final pair = _d('a/pair'), row = _d('a/row');
    expect((pair.retired, row.retired), (true, false));
    final b = _book();
    b.pages[1] = PageSpec('a/side3', ['p1', 'p2', 'p3'], text: {'cap': '협재'});
    final e = BookEdit(b, [pair, ..._defs.where((d) => d != pair)]); // the retired one would be found first
    expect(e.remove(1, 0, []), RemoveResult.closedUp);
    expect(e.b.pages[1].layout, 'a/row');
  });

  test('swapping in a candidate the editor left out: the old photo becomes the unplaced one, no pick twice', () {
    final e = BookEdit(_book()..spare = ['p5'], _defs);
    e.swap(2, 0, 'p5'); // p5 is already a pick: p4 steps out and stays a candidate
    expect(e.b.picks.where((p) => p.id == 'p5'), hasLength(1));
    expect(e.b.picks.map((p) => p.id), contains('p4'));
    expect(e.b.spare, ['p4']);
    e.swap(1, 0, 'p8'); // a pool photo that was never a pick takes p1's pick
    expect(e.b.picks.map((p) => p.id), allOf(contains('p8'), isNot(contains('p1'))));
  });

  test('remove: closes up when a design has the other slots, else fills from the same day, else drops a lone page', () {
    final e = BookEdit(_book(), _defs);
    final strip = _d('a/strip3');
    final fits = _defs.any((x) => x.kind == strip.kind && x.id != strip.id && x.slots.join() == ([...strip.slots]..removeAt(0)).join());
    final r = e.remove(1, 0, ['p7']);
    if (fits) {
      expect(r, RemoveResult.closedUp);
      expect(e.b.pages[1].ids, ['p2', 'p3']);
      expect(e.b.picks.map((p) => p.id), isNot(contains('p1')));
    } else {
      expect(r, RemoveResult.filled);
      expect(e.b.pages[1].ids, ['p7', 'p2', 'p3']);
    }
    // a photo already on another page never fills a slot
    expect(e.remove(2, 0, ['p5']), RemoveResult.pageDropped);
    expect(e.b.pages.map((p) => p.layout), ['a/c-bleed', e.b.pages[1].layout, 'a/plate-text']);
    expect(e.origin, [0, 1, 3]);
    // the cover is never dropped
    expect(e.remove(0, 0, []), RemoveResult.kept);
    expect(e.removed, 2);
  });

  test('undo takes photo changes back one at a time', () {
    final e = BookEdit(_book(), _defs);
    e.swap(3, 0, 'p8');
    e.setCrop(3, 0, '10% 10%');
    e.undo(EditStep.photos);
    expect(e.b.pages[3].ids, ['p8']);
    expect(e.b.pages[3].crop[0], '50% 50%');
    expect(e.moved, 0);
    expect(e.swapped, 1);
    expect(e.canUndo(EditStep.photos), isTrue);
    e.undo(EditStep.photos);
    expect(e.b.pages[3].ids, ['p5']);
    expect(e.swapped, 0);
    expect(e.canUndo(EditStep.photos), isFalse);
  });

  test('swapping the cover photo moves the book cover and the pick', () {
    final e = BookEdit(_book(), _defs);
    e.swap(0, 0, 'p8');
    expect(e.b.cover, 'p8');
    expect(e.b.picks.first.id, 'p8');
  });

  test('원본 puts back one step and leaves the others', () {
    final e = BookEdit(_book(), _defs);
    e.b.coverColor = '#1F3A6E';
    e.setCoverLayout('a/c-paper');
    e.b.font = 'Gowun Batang';
    e.setText(0, 'title', '섬');
    e.setText(3, 'cap', '파도');
    e.remove(2, 0, []);
    e.swap(1, 1, 'p8');
    expect([for (final s in EditStep.values) e.changed(s)], [true, true, true, true, true, false]);

    e.reset(EditStep.photos);
    expect(e.b.pages.map((p) => p.ids), [['p0'], ['p1', 'p2', 'p3'], ['p4'], ['p5']]);
    expect(e.b.pages[0].layout, 'a/c-paper'); // the cover's design is the cover step's
    expect(e.b.pages[3].text['cap'], '파도'); // typed words stay
    expect(e.changed(EditStep.photos), isFalse);

    e.reset(EditStep.words);
    expect(e.b.title, '제주');
    expect(e.b.pages[0].text['title'], '제주');
    expect(e.b.pages[3].text['cap'], '바다');

    e.reset(EditStep.cover);
    expect(e.b.pages[0].layout, 'a/c-bleed');
    expect(e.b.coverColor, '#1F3A6E'); // the colours are the 색 step's
    expect(e.b.font, 'Gowun Batang');
    expect(e.anyChange, isTrue);
    e.reset(EditStep.color);
    expect(e.b.coverColor, isNull);
    expect(e.b.font, 'Gowun Batang');
    e.reset(EditStep.type);
    expect(e.anyChange, isFalse);
  });

  test('reset can be undone: every field it touched comes back', () {
    final e = BookEdit(_book(), _defs);
    e.b.font = 'Gowun Batang';
    e.setText(0, 'title', '섬');
    e.setText(3, 'cap', '파도');
    e.remove(2, 0, []);
    final pages = e.b.pages.map((p) => [...p.ids]).toList();
    for (final s in [EditStep.photos, EditStep.words, EditStep.type]) {
      e.reset(s);
      expect(e.canUndo(s), isTrue);
      e.undo(s);
    }
    expect(e.b.font, 'Gowun Batang');
    expect(e.b.title, '섬');
    expect(e.b.pages.any((p) => p.text['cap'] == '파도'), isTrue); // page 3 is page 2 once page 2 is gone
    expect(e.b.pages.map((p) => p.ids), pages);
    expect(e.removed, 1);
    e.reset(EditStep.words);
    e.setText(0, 'title', 'x');
    e.undo(EditStep.words); // the typing, then the reset
    expect(e.b.title, '제주');
    e.undo(EditStep.words);
    expect(e.b.title, '섬');
  });

  test('words 원본 after a dropped page maps each page to where it came from', () {
    final e = BookEdit(_book(), _defs);
    e.remove(2, 0, []);
    e.setText(2, 'cap', '파도');
    e.reset(EditStep.words);
    expect(e.b.pages[2].text['cap'], '바다');
  });

  test('each step keeps its own history: undoing one step leaves the others; one run of typing is one undo', () {
    final e = BookEdit(_book(), _defs);
    e.setCrop(1, 0, '10% 50%');
    e.setText(3, 'cap', '파도');
    e.setText(3, 'cap', '파도야');
    e.swap(3, 0, 'p8');
    expect(e.b.pages[3].text['cap'], ''); // the old photo's caption left with it
    e.setCoverLayout('a/c-paper');
    e.undo(EditStep.cover);
    expect(e.b.pages[0].layout, 'a/c-bleed');
    expect(e.b.pages[3].ids, ['p8']);
    e.undo(EditStep.photos); // the swap: the photo and its caption come back
    expect(e.b.pages[3].ids, ['p5']);
    expect(e.b.pages[3].text['cap'], '파도야');
    expect(e.b.pages[1].crop[0], '10% 50%');
    e.undo(EditStep.words);
    expect(e.b.pages[3].text['cap'], '바다');
    expect(e.canUndo(EditStep.words), isFalse);
    e.undo(EditStep.photos);
    expect(e.b.pages[1].crop[0], '50% 50%');
    expect(e.canUndo(EditStep.photos), isFalse);
  });

  test("closing up moves the later photos' numbered words with them", () {
    final e = BookEdit(_book(), _defs);
    e.b.pages[1].text.addAll({'cap': 'a', 'cap2': 'b', 'cap3': 'c', 'day': '6.12'});
    e.remove(1, 0, []);
    expect(e.b.pages[1].text, {'cap': 'b', 'cap2': 'c', 'cap3': '', 'day': '6.12'});
  });

  test('applyTo hands over a copy: edits after a failed save never reach the book', () {
    final real = _book(), e = BookEdit(real, _defs);
    e.applyTo(real);
    e.setText(3, 'cap', '파도');
    e.setCrop(1, 0, '0% 0%');
    expect(real.pages[3].text['cap'], '바다');
    expect(real.pages[1].crop[0], '50% 50%');
  });

  test('a page whose words were all cleared stays in the words step', () {
    final e = BookEdit(_book(), _defs);
    e.setText(3, 'cap', '');
    e.setText(3, 'body', '');
    expect(e.hasWords(3), isTrue);
    expect(e.hasWords(2), isFalse);
  });

  test('the font list (r46): theme default first, nine faces; downloadable ones on the Worker and in book.js, the rest bundled; every cell has its preview file', () {
    expect(bookFonts.first.css, isNull);
    expect(bookFonts.length, 10);
    final html = File('assets/book/index.html').readAsStringSync(), js = File('assets/book/book.js').readAsStringSync();
    for (final f in bookFonts.skip(1)) {
      final family = f.css!;
      if (downloadableFonts.containsKey(family)) {
        expect(js.contains('"$family": [['), isTrue, reason: '$family in book.js FONT_FILES');
        expect(html.contains('font-family:"$family"'), isFalse, reason: '$family must not be bundled');
        for (final file in downloadableFonts[family]!) {
          expect(File('../worker/public/fonts/$file').existsSync(), isTrue, reason: file);
          expect(js.contains(file), isTrue, reason: file);
        }
      } else {
        expect(html.contains('font-family:"$family"'), isTrue, reason: '$family is bundled');
      }
    }
    for (final f in [...bookFonts, for (final t in ['a', 'album', 'photo']) themeFont(t)]) {
      for (final w in f.weights) {
        expect(File('assets/fonts/preview/Pv${f.preview}-$w.ttf').existsSync(), isTrue, reason: 'Pv${f.preview}-$w');
      }
    }
    // retired picks still draw (their files stay on the Worker), are not offered, and no longer ship in the APK
    for (final f in retiredFonts) {
      expect(knownFont(f), f);
      expect(bookFonts.any((b) => b.css == f), isFalse);
      for (final file in downloadableFonts[f]!) {
        expect(File('../worker/public/fonts/$file').existsSync(), isTrue, reason: file);
      }
    }
    expect(html.contains('Hahmlet'), isTrue); // only in the comment
    expect(html.contains('font-family:"Hahmlet"'), isFalse);
    expect(File('assets/book/fonts/Hahmlet.woff2').existsSync(), isFalse);
    expect(knownFont('Some Future Font'), isNull); // a book from a newer app still renders in the theme's own font
    expect(textScale['s']! < 1 && textScale['l']! > 1, isTrue);
  });

  test('weight steps: one preview weight lighter or heavier inside the face; one-weight faces are single', () {
    final maru = bookFonts.firstWhere((f) => f.css == 'MaruBuri'), sun = bookFonts.firstWhere((f) => f.css == 'Sunflower');
    expect([for (final d in [-1, 0, 1]) previewWeight(maru, d)], [300, 400, 600]);
    expect([for (final d in [-1, 0, 1]) previewWeight(sun, d)], [300, 500, 700]);
    expect([for (final f in bookFonts.where((f) => f.single)) f.css], ['Diphylleia', 'Orbit', 'Yeon Sung']);
  });

  test('weight: kept in the working copy and the book JSON, counted as a 글자 change, put back by 원본', () {
    final real = _book(), e = BookEdit(real, _defs);
    expect(e.changed(EditStep.type), isFalse);
    e.b.weight = 1;
    expect(e.changed(EditStep.type), isTrue);
    expect(Book.fromJson(jsonDecode(jsonEncode(e.b.toJson())) as Map<String, dynamic>).weight, 1);
    e.applyTo(real);
    expect(real.weight, 1);
    e.reset(EditStep.type);
    expect(e.b.weight, 0);
    expect(Book.fromJson(jsonDecode(jsonEncode(e.b.toJson())) as Map<String, dynamic>).weight, 0); // an old book has no key
  });

  test('the page colour is kept in the working copy, in the book JSON, and reaches the book on applyTo; 원본 puts it back', () {
    final real = _book(), e = BookEdit(real, _defs);
    e.b.pageColor = '#2B2B2D';
    expect(e.changed(EditStep.color), isTrue);
    expect(e.changed(EditStep.type), isFalse);
    expect(real.pageColor, isNull);
    e.applyTo(real);
    expect(Book.fromJson(jsonDecode(jsonEncode(real.toJson())) as Map<String, dynamic>).pageColor, '#2B2B2D');
    e.reset(EditStep.color);
    expect(e.b.pageColor, isNull);
  });
}
