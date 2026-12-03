// 다듬기 screen (mockup edit-ui): the five cards at three phone sizes, and the moves between them.
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:tripbook/core/book.dart';
import 'package:tripbook/core/candidates.dart';
import 'package:tripbook/core/edit.dart';
import 'package:tripbook/core/models.dart';
import 'package:tripbook/core/plan_check.dart';
import 'package:tripbook/ui/edit_screen.dart';
import 'package:tripbook/ui/tokens.dart';

import 'harness.dart';

final _defs = [
  for (final j in jsonDecode(File('assets/book/themes/b/layouts.json').readAsStringSync()) as List) LayoutDef.fromJson(j as Map<String, dynamic>),
];

Book _book() {
  final cs = [
    for (var i = 0; i < 8; i++)
      Candidate(Shot(id: 'p$i', utc: DateTime.utc(2026, 6, 12, 1, i), w: 4, h: 3),
          sharp: 500, luma: 120, dhash: (i + 1) * 0x5E3779B97F4A7C15, place: '협재', local: DateTime(2026, 6, 12, 10, i)),
    // the same day, another scene (the 바꾸기 tray's second group)
    Candidate(Shot(id: 'p8', utc: DateTime.utc(2026, 6, 12, 6), w: 4, h: 3), sharp: 500, luma: 120, dhash: 0x0F0F0F0F, place: '우도', local: DateTime(2026, 6, 12, 15)),
  ];
  return Book(id: 'b', from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 13), opts: BookOptions(), theme: 'b', pool: cs, title: '제주',
      picks: [for (final c in cs.take(4)) Pick(c.id, '', 90)],
      texts: {'essay': const WriteResult(['제주', '제주 사흘', '바람의 섬'], {}, {}, '')},
      pages: [
        PageSpec('b/c-window', ['p0'], text: {'title': '제주', 'period': '6.12 – 6.13'}),
        PageSpec('b/e-wide', ['p1'], text: {'cap': '협재'}),
        PageSpec('b/e-two', ['p2', 'p3'], text: {'cap': '바다'}),
      ]);
}

void main() {
  setUpAll(loadFonts);
  setUp(() {
    final jpg = File('assets/sample/d1.jpg').readAsBytesSync();
    galleryThumbs = (_, _) async => jpg;
  });
  tearDown(() => galleryThumbs = null);

  EditEvents? ev;
  Widget screen(BookEdit e,
          {List<EditPageArgs>? seen, VoidCallback? onClose, Future<void> Function()? onSave, Future<List<Uint8List>> Function(List<PageSpec>)? covers}) =>
      EditScreen(
        edit: e,
        coverShots: covers,
        page: (a, events) {
          ev = events;
          seen?.add(a);
          return Center(child: Container(width: 180, height: 240, color: C.paper, child: Center(child: Text('${a.page}쪽 ${a.mode.name}'))));
        },
        candidates: (id) => candidatesFor(e.b, id),
        copyMedia: (_) async {},
        onSave: onSave ?? () async {},
        onClose: onClose ?? () {},
      );

  for (final (size, tag) in [(const Size(360, 740), '360x740'), (const Size(412, 915), '412x915'), (const Size(360, 640), '360x640')]) {
    testWidgets('look $tag', (t) async {
      final e = BookEdit(_book(), _defs);
      await pump(t, screen(e), 'edit-cover-$tag', size);
      expect(find.text('표지'), findsWidgets);
      expect(find.byKey(const ValueKey('tab-0')), findsOneWidget);
      for (final (i, name) in ['color', 'type', 'words', 'photos', 'check'].indexed) {
        await t.tap(find.textContaining('다음 · '));
        await t.pumpAndSettle();
        await shot(t, 'edit-$name-$tag');
        expect(find.descendant(of: find.byKey(ValueKey('tab-${i + 1}')), matching: find.text(stepNames[i + 1])), findsOneWidget);
      }
      expect(find.text('저장하기'), findsOneWidget);
      expect(t.takeException(), isNull);
    });
  }

  testWidgets('글자 (r46): ten font cells in two rows that slide, 「테마 기본」 picked by default; one-weight faces grey the weight row', (t) async {
    final e = BookEdit(_book(), _defs);
    await pump(t, screen(e));
    for (var i = 0; i < 2; i++) {
      await t.tap(find.textContaining('다음 · '));
      await t.pumpAndSettle();
    }
    bool selected(String key) => isSemantics(isSelected: true).matches(t.getSemantics(find.byKey(ValueKey(key))), {});
    expect(find.text('여행 한 권', skipOffstage: false), findsNWidgets(bookFonts.length));
    expect(e.b.font, isNull);
    expect(selected('font-theme'), isTrue);
    expect(find.text('기본'), findsOneWidget);
    // two rows: 「테마 기본」 above 마루부리's row-mate, the first five on top
    final top = t.getTopLeft(find.byKey(const ValueKey('font-theme'))), below = t.getTopLeft(find.byKey(ValueKey('font-${bookFonts[5].css}')));
    expect(below.dx, top.dx);
    expect(below.dy, greaterThan(top.dy + 40));
    // the last column starts off screen and slides in
    final last = find.byKey(ValueKey('font-${bookFonts.last.css}'));
    expect(last, findsNothing); // not built yet: beyond the right edge
    await t.drag(find.byKey(const ValueKey('font-grid')), const Offset(-300, 0));
    await t.pumpAndSettle();
    expect(t.getTopLeft(last).dx, lessThan(360 - 100));
    await shot(t, 'edit-type-scrolled');
    // 연성: one weight, so the row is greyed and says so; a weight tap does nothing
    await t.tap(last);
    await t.pump();
    expect(e.b.font, 'Yeon Sung');
    expect(selected('font-Yeon Sung'), isTrue);
    expect(find.byKey(const ValueKey('weight-note')), findsOneWidget);
    await t.tap(find.byKey(const ValueKey('weight-1')));
    await t.pump();
    expect(e.b.weight, 0);
    await shot(t, 'edit-type-single');
    // the picked cell again: back to the theme's own
    await t.tap(last);
    await t.pump();
    expect(e.b.font, isNull);
    expect(find.byKey(const ValueKey('weight-note')), findsNothing);
    await t.tap(find.byKey(const ValueKey('weight--1')));
    await t.pump();
    expect(e.b.weight, -1);
    expect(t.takeException(), isNull);
  });

  testWidgets('표지: a picture per cover design; tapping one sets it', (t) async {
    final e = BookEdit(_book(), _defs);
    final imgs = [for (final n in ['a', 'b', 'mag']) File('assets/covers/$n.jpg').readAsBytesSync()];
    final asked = <List<String>>[];
    await pump(t, screen(e, covers: (cs) async {
      asked.add([for (final c in cs) c.layout]);
      return imgs.take(cs.length).toList();
    }), 'edit-cover-minis', const Size(412, 915));
    expect(asked.single, ['b/c-window', 'b/c-bleed', 'b/c-index']);
    expect(find.byType(Image), findsNWidgets(3));
    await t.tap(find.byKey(const ValueKey('cover-b/c-bleed')));
    await t.pumpAndSettle();
    expect(e.b.pages.first.layout, 'b/c-bleed');
    expect(asked, hasLength(1)); // the same words and colours: not drawn again
  });

  testWidgets('choices change the book; 원본 puts the step back; the last step is only the question and the buttons', (t) async {
    final e = BookEdit(_book(), _defs);
    final seen = <EditPageArgs>[];
    await pump(t, screen(e, seen: seen));
    // 1/6 표지: the shape only (no colours here)
    expect(find.bySemanticsLabel('표지 색 남색'), findsNothing);
    await t.tap(find.textContaining('다음 · '));
    await t.pumpAndSettle();
    // 2/6 색: the cover colour shows the cover, the page colour shows an inner page
    await t.tap(find.bySemanticsLabel('표지 색 남색'));
    await t.pump();
    expect(e.b.coverColor, '#1F3A6E');
    expect(seen.last.page, 0);
    expect(find.text('표지 글자는 흰색으로 맞췄어요.'), findsOneWidget);
    await t.tap(find.byKey(const ValueKey('reset')));
    await t.pump();
    expect(e.b.coverColor, isNull);
    expect(find.byKey(const ValueKey('reset')), findsNothing); // nothing to put back: the pill goes
    expect(find.text('처음대로 되돌렸어요'), findsOneWidget);
    await t.tap(find.text('취소')); // the reset itself can be taken back
    await t.pump();
    expect(e.b.coverColor, '#1F3A6E');
    await t.tap(find.byKey(const ValueKey('reset')));
    await t.pump();
    expect(e.b.coverColor, isNull);
    await t.ensureVisible(find.bySemanticsLabel('쪽 바탕색 차콜'));
    await t.pumpAndSettle();
    await t.tap(find.bySemanticsLabel('쪽 바탕색 차콜'));
    await t.pump();
    expect(e.b.pageColor, '#2B2B2D');
    expect(seen.last.page, greaterThan(0)); // an inner page is on show
    expect(find.text('글자는 흰색으로 맞췄어요.'), findsOneWidget); // dark page: the ink switches

    await t.tap(find.textContaining('다음 · '));
    await t.pumpAndSettle();
    // 3/6 글자: a font cell applies at once, then the weight row and the 3-stop size slider
    await t.tap(find.byKey(const ValueKey('font-Pretendard')));
    await t.pump();
    expect(e.b.font, bookFonts[1].css);
    await t.tap(find.byKey(const ValueKey('weight-1')));
    await t.pump();
    expect(e.b.weight, 1);
    t.widget<Slider>(find.byKey(const ValueKey('size-slider'))).onChanged!(2);
    await t.pump();
    expect(e.b.textSize, 'l');

    await t.tap(find.textContaining('다음 · '));
    await t.pumpAndSettle();
    await t.tap(find.text('바람의 섬'));
    await t.pump();
    expect(e.b.title, '바람의 섬');
    expect(e.b.pages[0].text['title'], '바람의 섬');

    await t.tap(find.textContaining('다음 · '));
    await t.pumpAndSettle();
    await t.tap(find.textContaining('다음 · '));
    await t.pumpAndSettle();
    expect(find.text('이렇게 저장할까요?'), findsOneWidget);
    expect(find.text('저장하기'), findsOneWidget);
  });

  testWidgets('photo step: pages without photos are skipped, the tray shows the scene then the day, a swap can be undone', (t) async {
    final e = BookEdit(_book(), _defs);
    final seen = <EditPageArgs>[];
    await pump(t, screen(e, seen: seen), null, const Size(412, 915));
    for (var i = 0; i < 4; i++) {
      await t.tap(find.textContaining('다음 · '));
      await t.pumpAndSettle();
    }
    expect(seen.last.mode, EditMode.photo);
    await t.tap(find.byIcon(Icons.chevron_right));
    await t.pumpAndSettle();
    expect(seen.last.page, 1);
    await t.tap(find.text('다른 사진으로 바꾸기'));
    await t.pumpAndSettle();
    await shot(t, 'edit-tray');
    expect(find.text('같은 장면 4장'), findsOneWidget); // p4-p7: on no page, minutes from p1
    expect(find.text('같은 날\n1장'), findsOneWidget); // p8, the afternoon
    expect(find.text('비슷한 컷은 한 장만 보여요'), findsOneWidget);
    expect(find.text('10:04'), findsOneWidget); // p4: the nearest in time
    await t.tap(find.text('10:04'));
    await t.pumpAndSettle();
    expect(e.b.pages[1].ids, ['p4']);
    expect(e.swapped, 1);
    await t.tap(find.text('취소'));
    await t.pumpAndSettle();
    expect(e.b.pages[1].ids, ['p1']);
  });

  testWidgets('사진 / 틀 toggle: 틀 mode moves frames, the move can be taken back, 처음 자리로 and the 확인 chip 「틀 n곳」', (t) async {
    final b = _book()..gifted = true; // a gifted book still moves its frames (only swap / remove are locked)
    final e = BookEdit(b, _defs);
    final seen = <EditPageArgs>[];
    await pump(t, screen(e, seen: seen), null, const Size(412, 915));
    await t.tap(find.byKey(const ValueKey('tab-4')));
    await t.pumpAndSettle();
    expect(seen.last.mode, EditMode.photo);
    await t.tap(find.byKey(const ValueKey('mode-frame')));
    await t.pumpAndSettle();
    expect(seen.last.mode, EditMode.frame);
    expect(find.text('처음 자리로'), findsOneWidget);
    expect(find.byKey(const ValueKey('gift-reason')), findsOneWidget);
    // the runtime reports a touched frame, then the frame where the finger left it
    ev!.onFrameSel!(0, 's0', false);
    ev!.onFrames!(0, {'s0': const FreeFrame(x: 10, y: 20, w: 50, h: 40, r: -8, z: 1)});
    await t.pump();
    expect(e.b.pages[0].free['s0']?.r, -8);
    expect(find.text('틀을 옮겼어요'), findsOneWidget);
    await t.tap(find.text('취소'));
    await t.pumpAndSettle();
    expect(e.b.pages[0].free, isEmpty);
    // again, then 처음 자리로 for the touched frame
    ev!.onFrames!(0, {'s0': const FreeFrame(x: 10, y: 20, w: 50, h: 40)});
    await t.pump();
    final v = seen.last.version;
    await t.tap(find.text('처음 자리로'));
    await t.pumpAndSettle();
    expect(e.b.pages[0].free, isEmpty);
    expect(seen.last.version, greaterThan(v)); // the page is drawn again
    ev!.onFrames!(0, {'s0': const FreeFrame(x: 10, y: 20, w: 50, h: 40)});
    await t.pump();
    // 뒤로 보내기 goes to the page as a one-off command
    await t.tap(find.text('뒤로 보내기'));
    await t.pump();
    expect(seen.last.act?.name, PageActName.back);
    // the page zoomed: 맞춤 shows and fits it
    ev!.onZoom!(1.6);
    await t.pump();
    expect(find.text('1.6×'), findsOneWidget);
    await t.tap(find.byKey(const ValueKey('fit')));
    await t.pump();
    expect(seen.last.act?.name, PageActName.fit);
    expect(find.byKey(const ValueKey('fit')), findsNothing);
    await t.tap(find.byKey(const ValueKey('tab-5')));
    await t.pumpAndSettle();
    expect(find.text('틀 1곳'), findsOneWidget);
    expect(find.textContaining('사진 '), findsNothing); // no photo was moved, only a frame
  });

  testWidgets('a gifted book: swap and remove are greyed out with a one-line reason, nothing changes when tapped', (t) async {
    final b = _book()..gifted = true;
    final e = BookEdit(b, _defs);
    final seen = <EditPageArgs>[];
    await pump(t, screen(e, seen: seen), 'edit-gifted', const Size(412, 915));
    for (var i = 0; i < 4; i++) {
      await t.tap(find.textContaining('다음 · '));
      await t.pumpAndSettle();
    }
    await t.tap(find.byIcon(Icons.chevron_right));
    await t.pumpAndSettle();
    expect(find.byKey(const ValueKey('gift-reason')), findsOneWidget);
    await t.tap(find.text('다른 사진으로 바꾸기'));
    await t.tap(find.text('이 사진 빼기'));
    await t.pumpAndSettle();
    expect(find.text('10:04'), findsNothing); // the swap list never opened
    expect(e.b.pages[1].ids, ['p1']);
    expect(e.removed + e.swapped, 0);
  });

  testWidgets('tabs jump to a step; 확인 lists what changed and a chip goes back to its step', (t) async {
    final e = BookEdit(_book(), _defs);
    await pump(t, screen(e));
    await t.tap(find.byKey(const ValueKey('tab-1')));
    await t.pumpAndSettle();
    await t.tap(find.bySemanticsLabel('표지 색 남색'));
    await t.pump();
    await t.tap(find.byKey(const ValueKey('tab-5')));
    await t.pumpAndSettle();
    expect(find.text('이렇게 저장할까요?'), findsOneWidget);
    expect(find.text('바로 저장'), findsNothing); // the last step has the save button instead
    await t.tap(find.text('표지 남색'));
    await t.pumpAndSettle();
    expect(find.bySemanticsLabel('표지 색 남색'), findsOneWidget); // back on 색
  });

  testWidgets('words are typed in a field above the keyboard and show on the page at once; 이전 글 / 다음 글 move on; 완료 lets go', (t) async {
    final e = BookEdit(_book(), _defs);
    final seen = <EditPageArgs>[];
    await pump(t, screen(e, seen: seen), null, const Size(412, 915));
    for (var i = 0; i < 3; i++) {
      await t.tap(find.textContaining('다음 · '));
      await t.pumpAndSettle();
    }
    expect(find.byKey(const ValueKey('field')), findsNothing);
    ev!.onEdit(0, 'title', '제주', ['title', 'period']); // the page reports a tapped word
    await t.pumpAndSettle();
    expect(find.byKey(const ValueKey('field')), findsOneWidget);
    expect(find.text('2 / 40'), findsOneWidget);
    await shot(t, 'edit-words-field');
    await t.enterText(find.byKey(const ValueKey('field')), '바람의 섬');
    await t.pump();
    expect(e.b.title, '바람의 섬');
    expect((seen.last.cmd!.key, seen.last.cmd!.value), ('title', '바람의 섬')); // the page shows it live
    await t.tap(find.text('다음 글'));
    await t.pump();
    expect((seen.last.cmd!.key, seen.last.cmd!.value), ('period', null)); // the page is told to focus the next word
    await shot(t, 'edit-words-typed');
    await t.tap(find.text('완료'));
    await t.pumpAndSettle();
    expect(find.byKey(const ValueKey('field')), findsNothing);
    expect(seen.last.cmd!.key, isNull);
  });

  testWidgets('closing with changes asks first', (t) async {
    final e = BookEdit(_book(), _defs);
    var closed = 0;
    await pump(t, screen(e, onClose: () => closed++));
    await t.tap(find.byIcon(Icons.close_rounded));
    await t.pumpAndSettle();
    expect(closed, 1); // nothing changed: just closes
    await t.tap(find.textContaining('다음 · '));
    await t.pumpAndSettle();
    await t.tap(find.bySemanticsLabel('표지 색 먹'));
    await t.pump();
    await t.tap(find.byIcon(Icons.close_rounded));
    await t.pumpAndSettle();
    expect(find.text('다듬은 걸 버리고 나갈까요?'), findsOneWidget);
    await t.tap(find.text('계속 다듬기'));
    await t.pumpAndSettle();
    expect(closed, 1);
  });
}
