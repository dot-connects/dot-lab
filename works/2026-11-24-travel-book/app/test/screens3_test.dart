// r12 flow screens: 어떤 책으로 만들까요? (A1) and 책을 만들고 있어요 (C1), at three phone sizes.
import 'dart:convert';
import 'dart:io';
import 'dart:math' as math;

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:tripbook/book/theme_preview.dart' show ThemeRender, samplePagesOf;
import 'package:tripbook/core/plan_check.dart' show pickableThemes;
import 'package:tripbook/ui/making/choose_theme.dart';
import 'package:tripbook/pipeline.dart' show WriteStage;
import 'package:tripbook/ui/making/writing.dart';
import 'package:tripbook/ui/new_book/draft.dart';
import 'package:tripbook/ui/sample.dart';
import 'package:tripbook/ui/tokens.dart' show appTheme;

import 'harness.dart';

final _photos = [for (final (_, ps) in samplePicks) for (final p in ps) p.path];
const _sizes = [(Size(360, 740), '360x740'), (Size(412, 915), '412x915'), (Size(360, 640), '360x640')];

void still(WidgetTester t) {
  t.platformDispatcher.accessibilityFeaturesTestValue = const FakeAccessibilityFeatures(disableAnimations: true);
  addTearDown(t.platformDispatcher.clearAccessibilityFeaturesTestValue);
}

void main() {
  setUpAll(loadFonts);
  void no() {}

  Widget choose(NewBookDraft d, {VoidCallback? onMake, bool notes = false, ThemeRender? render, int photos = 113, int videos = 0, String? note}) => ChooseThemeScreen(
        draft: d,
        recommended: 'a',
        title: '6월의 여행',
        stats: (photos: photos, days: 3, notes: notes),
        videos: videos,
        note: note,
        onBack: no,
        onMake: onMake ?? no,
        render: render,
      );
  Future<void> theme(WidgetTester t, String id) async {
    await t.tap(find.byKey(ValueKey('theme-$id')));
    await t.pumpAndSettle();
  }

  String front(WidgetTester t) => t.widget<Text>(find.byKey(const ValueKey('theme-name'))).data!;

  testWidgets('choose theme: every theme is on the screen, the trip sets the length, 사진만 forces no text', (t) async {
    final d = NewBookDraft();
    var made = 0;
    await pump(t, choose(d, onMake: () => made++));
    for (final id in pickableThemes) {
      expect(find.byKey(ValueKey('theme-$id')).hitTestable(), findsOneWidget, reason: id); // none waits off the edge
      expect(themeLook[id], isNotNull);
    }
    expect((d.opts.theme, d.opts.length, d.opts.textAmount), ('a', 'normal', 'caption'));
    expect(find.text('사진 113장 · 3일 여행에 맞춘 길이예요'), findsOneWidget);
    expect(find.text('보통 약 24쪽'), findsOneWidget);
    await theme(t, 'mag');
    expect((d.opts.theme, front(t)), ('mag', '잡지'));
    await theme(t, 'photo');
    expect((d.opts.theme, d.opts.textAmount), ('photo', 'photos'));
    expect(find.text('짧은 캡션'), findsNothing); // no words line with a words-free theme
    await theme(t, 'a');
    expect(d.opts.textAmount, 'caption'); // back to the recommendation, not stuck on 사진만
    await t.tap(find.byKey(const ValueKey('options-line')));
    await t.pumpAndSettle();
    await shot(t, 'r56-theme-options', settle: false);
    await t.tap(find.text('길게 36'));
    await t.pump();
    await t.tap(find.text('확인'));
    await t.pumpAndSettle();
    expect(d.opts.length, 'long');
    expect(find.text('길게 약 36쪽'), findsOneWidget);
    await t.tap(find.text('이 모양으로 책 만들기'));
    expect(made, 1);
  });

  test('the length follows the trip\'s own photo count', () {
    expect(recLength(20, 1), 'short');
    expect(recLength(113, 3), 'normal');
    expect(recLength(2300, 7), 'long');
  });

  testWidgets('choose theme: the 영상 choice is there only when the trip has videos', (t) async {
    final d = NewBookDraft();
    await pump(t, choose(d, videos: 3));
    await t.tap(find.text('영상 넣기'));
    await t.pumpAndSettle();
    await t.tap(find.text('빼기'));
    await t.pump();
    expect(d.opts.extras.contains('video'), isFalse);
    await t.tap(find.text('확인'));
    await t.pumpAndSettle();
    expect(find.text('영상 빼기'), findsOneWidget);
    await pump(t, const SizedBox());
    await pump(t, choose(NewBookDraft()));
    expect(find.textContaining('영상'), findsNothing);
  });

  testWidgets('choose theme: a swipe turns the page and stops the turning, a new theme starts at its cover', (t) async {
    final d = NewBookDraft();
    await pump(t, choose(d));
    int page() => t.widget<PageView>(find.byType(PageView).first).controller!.page!.round();
    await t.fling(find.byKey(const ValueKey('theme-page')), const Offset(-220, 0), 900);
    await t.pumpAndSettle();
    expect(page(), 1);
    await t.pump(const Duration(seconds: 6));
    await t.pumpAndSettle();
    expect((page(), d.opts.theme), (1, 'a')); // touched: it stays, and turning never changes the theme
    await t.tapAt(t.getCenter(find.byKey(const ValueKey('theme-page'))));
    await t.pumpAndSettle();
    expect(find.text('여백의 책 · 샘플이에요'), findsNothing); // nothing drawn yet, nothing to enlarge
    await theme(t, 'album');
    expect((page(), front(t)), (0, '앨범')); // a new theme starts at its cover
  });

  testWidgets('choose theme: the page turns by itself until touched, wrapping to the cover; still mode never does', (t) async {
    await pump(t, choose(NewBookDraft()));
    int page() => t.widget<PageView>(find.byType(PageView).first).controller!.page!.round();
    await t.pump(const Duration(milliseconds: 2850));
    await t.pumpAndSettle();
    expect(page(), 1);
    for (var k = 0; k < 4; k++) {
      await t.pump(const Duration(milliseconds: 2800));
      await t.pumpAndSettle();
    }
    expect(page(), 0);
    await pump(t, const SizedBox());
    still(t);
    await pump(t, choose(NewBookDraft()));
    await t.pump(const Duration(seconds: 6));
    expect(page(), 0);
  });

  testWidgets('choose theme: renders the chosen theme first, then the rest one at a time; a failure leaves blank paper', (t) async {
    final calls = <String>[];
    var busy = 0, most = 0;
    Future<List<String>> render(String th, String title) async {
      calls.add(th);
      most = math.max(most, ++busy);
      await Future<void>.delayed(const Duration(milliseconds: 10));
      busy--;
      if (th == 'b') throw StateError('no webview');
      return const [];
    }

    final d = NewBookDraft()..opts.theme = 'mag';
    await pump(t, choose(d, render: render));
    for (var k = 0; k < 10; k++) {
      await t.pump(const Duration(milliseconds: 20));
    }
    expect(calls, ['mag', 'photo', 'b', 'a', 'album', 'diary']); // the chosen first, then pickableThemes' order
    expect(most, 1);
  });

  testWidgets('choose theme: a tap on the drawn page opens the sample large, a tap closes it', (t) async {
    still(t);
    final page = File('assets/samples/s01.jpg').absolute.path;
    await pump(t, choose(NewBookDraft(), render: (_, _) async => [for (var k = 0; k < 5; k++) page]));
    await t.pumpAndSettle();
    await t.tapAt(t.getCenter(find.byKey(const ValueKey('theme-page'))));
    await t.pumpAndSettle();
    expect(find.text('여백의 책 · 샘플이에요'), findsOneWidget);
    await t.tap(find.text('여백의 책 · 샘플이에요'));
    await t.pumpAndSettle(const Duration(milliseconds: 500));
    expect(find.text('여백의 책 · 샘플이에요'), findsNothing);
  });

  testWidgets('choose theme: a second visit keeps what was chosen', (t) async {
    final d = NewBookDraft()
      ..opts.theme = 'mag'
      ..opts.length = 'short';
    await pump(t, choose(d, notes: true));
    expect((d.opts.theme, d.opts.length, front(t)), ('mag', 'short', '잡지'));
  });

  test('every sample page names a real layout with the right number of photos, and its words fit', () {
    for (final theme in [...pickableThemes, 'c']) {
      final defs = {for (final j in jsonDecode(File('assets/book/themes/$theme/layouts.json').readAsStringSync()) as List) j['id']: j as Map};
      for (final (layout, ids, text, _) in samplePagesOf(theme, from: DateTime(2026, 12, 30), to: DateTime(2027, 1, 2))) {
        final def = defs[layout];
        expect(def, isNotNull, reason: layout);
        expect(ids.length, (def!['slots'] as List).length, reason: layout);
        for (final e in text.entries) {
          final max = def['texts'] is Map ? (def['texts'] as Map)[e.key] as int? : null;
          expect(def['texts'] is Map ? (def['texts'] as Map).containsKey(e.key) : (def['texts'] as List).contains(e.key), isTrue, reason: '$layout.${e.key}');
          if (max != null && e.key != 'period') expect(e.value.length, lessThanOrEqualTo(max), reason: '$layout.${e.key} ${e.value}');
        }
      }
    }
  });

  test('with SHOTS set: the sample books as JSON, for tools/shot_book.py', () {
    File('$shots/samples.json').writeAsStringSync(jsonEncode([
      for (final theme in pickableThemes)
        {
          'name': 's-$theme',
          'theme': theme,
          'pages': [
            for (final (layout, ids, text, _) in samplePagesOf(theme, from: DateTime(2026, 11, 14), to: DateTime(2026, 11, 16)))
              {'layout': layout, 'ids': ids, 'text': {...text, if (text['title'] == '') 'title': '11월의 여행'}},
          ],
        },
    ]));
  }, skip: shots == null);

  for (final (sz, n) in _sizes) {
    testWidgets('choose theme at $n', (t) async {
      still(t);
      await pump(t, choose(NewBookDraft(), note: '책을 보고 마음에 안 들면 전액 환불돼요'), 'r12-a1-$n', sz);
      expect(find.text('이 모양으로 책 만들기'), findsOneWidget);
    });
  }

  final stage = ValueNotifier<(WriteStage, int, int)?>(null);
  Widget writing({VoidCallback? onLeave, bool words = true}) => WritingScreen(
        photos: _photos,
        cover: _photos.first,
        period: '6.12 – 6.14',
        lines: [(DateTime(2026, 6, 12), '바다를 따라 걷는 첫날'), (DateTime(2026, 6, 13), '섬 하나를 한 바퀴')],
        stage: stage,
        theme: 'a',
        title: '협재 해변',
        line: '여백의 책 · 보통 약 24쪽 · 2~3분',
        picked: 38,
        words: words,
        onLeave: onLeave ?? no,
      );

  testWidgets('writing: the status is the pipeline\'s real step, the day lines are /pick\'s; leaving calls back', (t) async {
    still(t);
    stage.value = null;
    var left = 0;
    await pump(t, writing(onLeave: () => left++));
    expect(find.text('책을 만들고 있어요'), findsOneWidget);
    expect(find.text('협재 해변'), findsOneWidget); // the cover as it will be
    expect(find.text('바다를 따라 걷는 첫날'), findsOneWidget);
    expect(find.text('후보 38장으로 책을 짤 준비 중'), findsOneWidget);
    stage.value = (WriteStage.previews, 12, 38);
    await t.pump();
    expect(find.text('AI 편집자에게 보낼 사진 정리 중 · 12 / 38'), findsOneWidget);
    stage.value = (WriteStage.editor, 0, 0);
    await t.pump();
    expect(find.textContaining('AI 편집자가 쪽을 짜고 글을 쓰는 중'), findsOneWidget);
    stage.value = (WriteStage.files, 0, 31);
    await t.pump();
    expect(find.text('사진 31장을 책에 붙이는 중'), findsOneWidget);
    await t.tap(find.text('나가 있기 · 다 되면 알려 드릴게요'));
    expect(left, 1);
  });

  test('writing: a line gets its typing time plus a breath, never under 2 s (later lines queue behind it)', () {
    expect(revealGap(5), const Duration(seconds: 2));
    expect(revealGap(40), const Duration(milliseconds: 2900));
  });

  testWidgets('writing: more than 5 day lines scroll up one row each, every line types once, nothing is lost', (t) async {
    stage.value = null;
    final lines = [for (var d = 1; d <= 8; d++) (DateTime(2026, 6, d), '줄 번호 $d 여행 이야기')];
    t.view.physicalSize = const Size(360, 740) * 2;
    t.view.devicePixelRatio = 2;
    addTearDown(t.view.reset);
    // not the harness pump: the screen's breathing animation never settles
    await t.pumpWidget(MaterialApp(
        theme: appTheme(),
        home: WritingScreen(photos: _photos, cover: _photos.first, period: '', lines: lines, stage: stage, theme: 'a', title: '협재 해변',
            line: '', picked: 8, words: true, onLeave: no)));
    await t.pump(const Duration(milliseconds: 600));
    expect(find.text('줄 번호 8 여행 이야기'), findsNothing); // typed one at a time: not all there at once
    // the sixth line arrives (5 gaps of 2 s): the five above stay typed in full, only the new one types (operator 12-03)
    for (var k = 0; k < 20; k++) {
      await t.pump(const Duration(milliseconds: 500));
    }
    await t.pump(const Duration(milliseconds: 100));
    expect(find.text('줄 번호 6 여행 이야기'), findsNothing);
    for (var d = 1; d <= 5; d++) {
      expect(find.text('줄 번호 $d 여행 이야기'), findsOneWidget);
    }
    for (var k = 0; k < 40; k++) {
      await t.pump(const Duration(milliseconds: 500));
    }
    expect(find.textContaining('줄 번호'), findsNWidgets(8)); // every line is kept and typed in full; the list scrolls
    expect(find.text('줄 번호 8 여행 이야기'), findsOneWidget);
    final scroll = t.state<ScrollableState>(find.descendant(of: find.byKey(const ValueKey('day-lines')), matching: find.byType(Scrollable)));
    expect(scroll.position.maxScrollExtent, greaterThan(0));
    expect(scroll.position.pixels, scroll.position.maxScrollExtent);
    await t.pumpWidget(const SizedBox()); // leaving: timers and the controller are gone, nothing keeps running
    await t.pump(const Duration(seconds: 5));
  });

  testWidgets('writing: 사진만 says it only lays out pages', (t) async {
    still(t);
    stage.value = (WriteStage.editor, 0, 0);
    await pump(t, writing(words: false));
    expect(find.textContaining('AI 편집자가 쪽을 짜는 중'), findsOneWidget);
    expect(find.textContaining('글을 쓰는'), findsNothing);
  });

  for (final (sz, n) in _sizes) {
    testWidgets('writing at $n', (t) async {
      still(t);
      await pump(t, writing(), null, sz);
      await shot(t, 'r12-c1-$n');
      expect(find.text('나가 있기 · 다 되면 알려 드릴게요'), findsOneWidget);
    });
  }
}
