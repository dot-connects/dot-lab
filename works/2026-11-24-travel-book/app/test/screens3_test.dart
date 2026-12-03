// r12 flow screens: 어떤 책으로 만들까요? (A1) and 책을 만들고 있어요 (C1), at three phone sizes.
import 'dart:math' as math;

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:tripbook/book/theme_preview.dart' show ThemeRender;
import 'package:tripbook/core/plan_check.dart' show pickableThemes;
import 'package:tripbook/ui/making/choose_theme.dart';
import 'package:tripbook/pipeline.dart' show WriteStage;
import 'package:tripbook/ui/making/writing.dart';
import 'package:tripbook/ui/new_book/draft.dart';
import 'package:tripbook/ui/sample.dart';
import 'package:tripbook/ui/tokens.dart' show appTheme, kw;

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

  Widget choose(NewBookDraft d, {VoidCallback? onMake, bool notes = false, ThemeRender? render}) => ChooseThemeScreen(
        draft: d,
        recommended: 'a',
        photos: _photos,
        title: '협재 해변',
        stats: (photos: 38, portrait: 6, days: 3, notes: notes),
        onBack: no,
        onMake: onMake ?? no,
        render: render,
      );

  testWidgets('choose theme: recommendation preselected, chips change it, 사진만 forces no text', (t) async {
    final d = NewBookDraft();
    var made = 0;
    await pump(t, choose(d, onMake: () => made++));
    expect(find.text('어떤 책으로 만들까요?'), findsOneWidget);
    expect(find.text(kw('샘플 사진으로 모양을 미리 봐요. 책은 고른 38장으로 만들어요')), findsOneWidget);
    expect((d.opts.theme, d.opts.length, d.opts.textAmount), ('a', 'normal', 'caption')); // 38 photos, no notes
    expect(find.text('추천'), findsOneWidget); // the badge by the name
    expect(find.text('큰 사진 · 넓은 여백 · 한 줄 캡션'), findsOneWidget);
    expect(find.text('1 / 5 · 표지'), findsOneWidget);

    await t.ensureVisible(find.text('잡지'));
    await t.pumpAndSettle();
    await t.tap(find.text('잡지'));
    await t.pumpAndSettle();
    expect(d.opts.theme, 'mag');
    expect(find.text('영문 제호 · 2단 기사 · 뽑아 쓴 한 문장'), findsOneWidget);

    final photoChip = find.descendant(of: find.byType(Row), matching: find.text('사진만')).first;
    await t.ensureVisible(photoChip);
    await t.pumpAndSettle();
    await t.tap(photoChip);
    await t.pumpAndSettle();
    expect((d.opts.theme, d.opts.textAmount), ('photo', 'photos'));
    expect(find.text('캡션 + 글'), findsNothing); // the 글 row is not offered with a words-free theme
    await t.ensureVisible(find.text('여백의 책 추천'));
    await t.pumpAndSettle();
    await t.tap(find.text('여백의 책 추천'));
    await t.pumpAndSettle();
    expect((d.opts.theme, d.opts.textAmount), ('a', 'caption')); // back to the recommendation, not stuck on 사진만

    await t.tap(find.text('길게 36'));
    await t.pump();
    expect(d.opts.length, 'long');
    await t.tap(find.text('이 모양으로 책 만들기'));
    expect(made, 1);
  });

  testWidgets('choose theme: every theme shows its cover, name and a short plain caption; no photo of the person is used', (t) async {
    await pump(t, choose(NewBookDraft()), 'theme-picker');
    for (final theme in pickableThemes) { // 'c' 여행 수첩 is no longer offered (operator 12-03)
      expect(themeCaption[theme]!.length, lessThanOrEqualTo(14));
      expect(find.text(themeCaption[theme]!), findsOneWidget);
    }
    // the stand-in covers read only the bundled samples, never the gallery paths given to the screen
    for (final e in find.byType(Image).evaluate()) {
      final image = (e.widget as Image).image;
      expect(image is ResizeImage ? image.imageProvider : image, isA<AssetImage>());
    }
  });

  testWidgets('choose theme: the 영상 option shows only when the trip has videos, is on by default, and 사진만 takes videos out', (t) async {
    final d = NewBookDraft();
    await pump(t, ChooseThemeScreen(
        draft: d, recommended: 'a', photos: _photos, title: '협재 해변', stats: (photos: 38, portrait: 6, days: 3, notes: false),
        videos: 3, onBack: no, onMake: no), 'r38-video-option');
    await t.ensureVisible(find.text('넣기'));
    await t.pumpAndSettle();
    expect(find.text('3개'), findsOneWidget);
    expect(d.opts.extras.contains('video'), isTrue);
    await t.tap(find.text('빼기'));
    await t.pump();
    expect(d.opts.extras.contains('video'), isFalse);
    await t.tap(find.text('넣기'));
    await t.pump();
    expect(d.opts.extras.contains('video'), isTrue);
  });

  testWidgets('choose theme: no videos in the trip, no 영상 option', (t) async {
    await pump(t, choose(NewBookDraft()));
    expect(find.text('넣기'), findsNothing);
  });

  testWidgets('choose theme: a swipe or a tap turns the page, a chip changes the theme back at the cover', (t) async {
    final d = NewBookDraft();
    await pump(t, choose(d));
    final page = find.byKey(const ValueKey('theme-page'));
    await t.drag(page, const Offset(-200, 0)); // to the left: the next page
    await t.pumpAndSettle();
    expect(find.text('2 / 5 · 하루를 여는 쪽'), findsOneWidget);
    await t.tap(page);
    await t.pumpAndSettle();
    expect(find.text('3 / 5 · 사진 한 장과 한 줄'), findsOneWidget);
    await t.drag(page, const Offset(200, 0)); // to the right: back one
    await t.pumpAndSettle();
    expect(find.text('2 / 5 · 하루를 여는 쪽'), findsOneWidget);
    await t.pump(const Duration(seconds: 6)); // touched: it no longer turns by itself
    await t.pumpAndSettle();
    expect(find.text('2 / 5 · 하루를 여는 쪽'), findsOneWidget);
    expect(d.opts.theme, 'a'); // turning pages never changes the theme

    await t.ensureVisible(find.text('앨범'));
    await t.pumpAndSettle();
    await t.tap(find.text('앨범'));
    await t.pumpAndSettle();
    expect(d.opts.theme, 'album');
    expect(find.text('1 / 5 · 표지'), findsOneWidget);
    expect(find.text('여럿이 가서 사진이 많은 여행에 어울려요'), findsOneWidget);
  });

  testWidgets('choose theme: the page turns by itself every 2.8 s, wrapping to the cover', (t) async {
    await pump(t, choose(NewBookDraft()));
    await t.pump(const Duration(milliseconds: 2850));
    await t.pumpAndSettle();
    expect(find.text('2 / 5 · 하루를 여는 쪽'), findsOneWidget);
    for (var k = 0; k < 4; k++) {
      await t.pump(const Duration(milliseconds: 2800));
      await t.pumpAndSettle();
    }
    expect(find.text('1 / 5 · 표지'), findsOneWidget);
  });

  testWidgets('choose theme: still mode never turns by itself', (t) async {
    still(t);
    await pump(t, choose(NewBookDraft()));
    await t.pump(const Duration(seconds: 6));
    expect(find.text('1 / 5 · 표지'), findsOneWidget);
  });

  testWidgets('choose theme: renders the chosen theme first, then the rest one at a time; failures keep the stand-in', (t) async {
    final calls = <String>[];
    var busy = 0, most = 0;
    Future<List<String>> render(String th, List<String> ps, String title) async {
      calls.add(th);
      most = math.max(most, ++busy);
      await Future<void>.delayed(const Duration(milliseconds: 10));
      busy--;
      if (th == 'b') throw StateError('no webview');
      return const []; // nothing rendered: the stand-in stays
    }

    final d = NewBookDraft()..opts.theme = 'mag';
    await pump(t, choose(d, render: render));
    for (var k = 0; k < 10; k++) {
      await t.pump(const Duration(milliseconds: 20));
    }
    expect(calls, ['mag', 'photo', 'b', 'a', 'album', 'diary']); // the chosen first, then pickableThemes' order
    expect(most, 1);
    expect(find.byType(PagePreview), findsWidgets);
  });

  testWidgets('choose theme: a second visit keeps what was chosen', (t) async {
    final d = NewBookDraft()
      ..opts.theme = 'mag'
      ..opts.length = 'short';
    await pump(t, choose(d, notes: true));
    expect((d.opts.theme, d.opts.length), ('mag', 'short'));
    expect(find.text('화보 같은 사진이 있는 여행에 어울려요'), findsOneWidget);
  });

  for (final (sz, n) in _sizes) {
    testWidgets('choose theme at $n', (t) async {
      still(t);
      await pump(t, choose(NewBookDraft()), 'r12-a1-$n', sz);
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
        line: '여백의 책 · 보통 24쪽 · 2~3분',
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
