// D4-D6 screens at a 360x740 phone: mockup copy present, no overflow, the caps and states behave.
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:tripbook/ui/book_view.dart';
import 'package:tripbook/ui/failures.dart';
import 'package:tripbook/ui/making/pairs.dart';
import 'package:tripbook/ui/making/picking.dart';
import 'package:tripbook/ui/making/picks_review.dart';
import 'package:tripbook/ui/making/swap_sheet.dart';
import 'package:tripbook/ui/making/video_sheet.dart';
import 'package:tripbook/ui/new_book/dates.dart';
import 'package:tripbook/ui/new_book/draft.dart';
import 'package:tripbook/ui/new_book/extras.dart';
import 'package:tripbook/ui/new_book/notes.dart';
import 'package:tripbook/ui/sample.dart';
import 'package:tripbook/ui/settings.dart';
import 'package:tripbook/ui/shelf.dart';
import 'package:tripbook/ui/tokens.dart';
import 'package:tripbook/ui/widgets.dart';

import 'harness.dart';

void main() {
  setUpAll(loadFonts);
  void no() {}

  // the sample fixture's photos stand in for the trip: 12 in the mosaic, the "kept" six sent, four of those picked
  final paths = [for (final (p, _) in samplePickStrip) p], sentPaths = [for (final (p, k) in samplePickStrip) if (k) p];
  Widget picking({int measured = 0, bool sent = false, int? picked}) => PickingScreen(
      sample: paths,
      inRange: 412,
      albums: 2,
      albumPhotos: 186,
      measured: measured,
      toMeasure: 180,
      filtered: sent ? (blurDark: 34, similar: 88, capture: 7) : (blurDark: 0, similar: 0, capture: 0),
      sent: sent ? sentPaths : const [],
      picked: picked == null ? null : sentPaths.take(picked).toSet(),
      must: 3,
      onClose: no);

  testWidgets('picking: the number counts down the funnel — all, phone-kept, candidates, picked', (t) async {
    // still mode: the AI step's light sweep repeats forever, and the numbers land at once
    t.platformDispatcher.accessibilityFeaturesTestValue = const FakeAccessibilityFeatures(disableAnimations: true);
    addTearDown(t.platformDispatcher.clearAccessibilityFeaturesTestValue);
    await pump(t, picking());
    expect(find.text('사진을 고르고 있어요'), findsOneWidget);
    expect(find.text('186'), findsOneWidget); // starts at the trip's photos
    expect(find.text('고른 앨범 2개 · 186장을 처음부터 살펴볼게요'), findsOneWidget);
    await pump(t, picking(measured: 96));
    await t.pumpAndSettle();
    expect(find.text('186'), findsOneWidget); // how many the phone will keep is not known yet: no guess
    expect(find.text('흔들리거나 어두운 사진, 비슷한 사진을 폰에서 먼저 빼는 중'), findsOneWidget);
    await pump(t, PickingScreen(
        sample: paths, inRange: 412, albums: 2, albumPhotos: 186, measured: 180, toMeasure: 180, scoutTotal: 120, scouted: 40,
        found: const ['가장 많이 찍은 곳 · 협재 해변 64장'], filtered: (blurDark: 34, similar: 88, capture: 7), onClose: no));
    expect(find.text('108'), findsOneWidget); // 120 toward ~83 candidates, a third tagged
    expect(find.text('남은 사진을 AI가 훑어보며 후보를 추리는 중\n흔들림·어두움 34 · 비슷한 사진 88 뺐어요'), findsOneWidget);
    expect(find.text('120\n폰이 추림'), findsOneWidget);
    expect(find.text('가장 많이 찍은 곳 · 협재 해변 64장'), findsOneWidget);
    await shot(t, 'd4-1-picking-scout');
    await pump(t, picking(measured: 180, sent: true));
    await t.pump(const Duration(seconds: 1));
    expect(find.text('6'), findsOneWidget);
    expect(find.text('6장에서 좋은 후보 32장쯤을 고르는 중'), findsOneWidget);
    expect(find.text('~32\n후보'), findsOneWidget);
    await shot(t, 'd4-1-picking-ai');
    await pump(t, picking(measured: 180, sent: true, picked: 4));
    await t.pumpAndSettle();
    expect(find.text('4'), findsOneWidget);
    expect(find.text('후보 4장을 골랐어요 · 꼭 넣을 사진 3장 포함\n책에는 AI가 고른 만큼 들어가요'), findsOneWidget);
    await shot(t, 'd4-1-picking');
  });

  testWidgets('picking: the big number never goes up, whatever each stage says', (t) async {
    t.platformDispatcher.accessibilityFeaturesTestValue = const FakeAccessibilityFeatures(disableAnimations: true);
    addTearDown(t.platformDispatcher.clearAccessibilityFeaturesTestValue);
    final seen = <int>[];
    Future<void> at({int measured = 0, int scout = 0, int scouted = 0, int sent = 0, int? picked}) async {
      final ids = [for (var k = 0; k < sent; k++) 'assets/sample/d1.jpg#$k'];
      await t.pumpWidget(MaterialApp(theme: appTheme(), home: PickingScreen(
          sample: paths, inRange: 113, albums: 1, albumPhotos: 113, measured: measured, toMeasure: 113, scoutTotal: scout, scouted: scouted,
          filtered: (blurDark: 0, similar: 0, capture: 0), sent: ids, picked: picked == null ? null : ids.take(picked).toSet(), target: 40, onClose: no)));
      await t.pump(const Duration(seconds: 2));
      t.takeException(); // the numbered copies of one asset do not exist: their tiles stay empty
      seen.add(int.parse(t.widget<Text>(find.byWidgetPredicate((w) => w is Text && RegExp(r'^\d+$').hasMatch(w.data ?? ''))).data!));
    }

    await at();
    await at(measured: 60);
    await at(measured: 113);
    await at(measured: 113, scout: 113);
    await at(measured: 113, scout: 113, scouted: 113);
    await at(measured: 113, scout: 113, scouted: 113, sent: 107); // more finalists than the look before guessed
    await at(measured: 113, scout: 113, scouted: 113, sent: 107, picked: 34);
    expect(seen.take(4), [113, 113, 113, 113]);
    expect(seen.last, 34);
    for (var k = 1; k < seen.length; k++) {
      expect(seen[k], lessThanOrEqualTo(seen[k - 1]), reason: '$seen');
    }
  });

  testWidgets('picking: the AI wait counts candidates down by time, never all the way', (t) async {
    t.platformDispatcher.accessibilityFeaturesTestValue = const FakeAccessibilityFeatures(disableAnimations: true);
    addTearDown(t.platformDispatcher.clearAccessibilityFeaturesTestValue);
    final sent = [for (var k = 0; k < 96; k++) paths[k % paths.length]];
    // 96 sent, about 32 wanted; started long ago: the expected end has passed, so the count sits near its floor
    await pump(t, PickingScreen(
        sample: paths, inRange: 412, albums: 2, albumPhotos: 186, measured: 180, toMeasure: 180, scoutTotal: 120, scouted: 120,
        filtered: (blurDark: 34, similar: 88, capture: 7), sent: sent, started: DateTime.now().subtract(const Duration(minutes: 10)), onClose: no));
    expect(find.text('96'), findsOneWidget); // just begun on this screen
    // the wait's clock is the real one: after a second of a 20 s span (the estimate is long past) a few have faded
    await t.runAsync(() => Future<void>.delayed(const Duration(milliseconds: 1100)));
    await t.pump(const Duration(seconds: 1));
    final n = int.parse((t.widget<Text>(find.byWidgetPredicate((w) => w is Text && RegExp(r'^\d+$').hasMatch(w.data ?? ''))).data)!);
    expect(n, lessThan(96));
    expect(n, greaterThanOrEqualTo(37)); // the floor: 96 - 0.92 x (96 - 32), never the target before the answer
  });

  test('picking: the time estimate grows with the photos the AI looks at', () {
    expect(pickMinutes(545), (3, 5)); // 45 + 0.33 x 545 = 225 s
    expect(pickMinutes(96), (1, 2));
    expect(pickTimeLine(545, const Duration(seconds: 42)), '사진 545장 · 3~5분쯤 걸려요 · 0:42');
    expect(pickTimeLine(545, const Duration(minutes: 5)), '사진 545장 · 3~5분쯤 걸려요 · 5:00');
    expect(pickTimeLine(545, const Duration(minutes: 5, seconds: 1)), '예상보다 길어지고 있어요 · 5:01 · 나가 있어도 계속 골라요');
  });

  testWidgets('picking: past the estimate the time line says so and 나가 있기 turns solid', (t) async {
    t.platformDispatcher.accessibilityFeaturesTestValue = const FakeAccessibilityFeatures(disableAnimations: true);
    addTearDown(t.platformDispatcher.clearAccessibilityFeaturesTestValue);
    Widget at(Duration ago) => PickingScreen(
        sample: paths, inRange: 412, albums: 2, albumPhotos: 186, filtered: (blurDark: 0, similar: 0, capture: 0),
        started: DateTime.now().subtract(ago), onClose: no, onLeave: no);
    await pump(t, at(const Duration(seconds: 30))); // 412 photos: 45 + 136 = 181 s, 3~4분
    expect(find.textContaining('사진 412장 · 3~4분쯤 걸려요 · 0:3'), findsOneWidget);
    expect(t.widget<Btn>(find.byType(Btn)).ghost, isTrue);
    await pump(t, at(const Duration(minutes: 6)));
    expect(find.textContaining('예상보다 길어지고 있어요 · 6:0'), findsOneWidget);
    expect(t.widget<Btn>(find.byType(Btn)).ghost, isFalse);
  });

  for (final (sz, n) in [(const Size(412, 915), '412x915'), (const Size(360, 640), '360x640')]) {
    testWidgets('picking at $n', (t) async {
      t.platformDispatcher.accessibilityFeaturesTestValue = const FakeAccessibilityFeatures(disableAnimations: true);
      addTearDown(t.platformDispatcher.clearAccessibilityFeaturesTestValue);
      await pump(t, picking(measured: 180, sent: true, picked: 4), 'd4-1-picking-$n', sz);
      expect(find.text('4'), findsOneWidget);
    });
  }

  testWidgets('pairs: each tap moves on, the last one reports every kept id', (t) async {
    List<String>? kept;
    await pump(t, PairsScreen(pairs: samplePairs, onBack: no, onLeaveToApp: no, onDone: (k) => kept = k), 'd4-2-pairs');
    expect(find.text('협재 해변 · 6월 12일'), findsOneWidget);
    expect(find.text('다 맡기기'), findsOneWidget);
    for (var i = 0; i < samplePairs.length; i++) {
      await t.tap(find.text(samplePairs[i].bTime));
      await t.pump();
    }
    expect(kept, [for (final p in samplePairs) p.b.id]);
  });

  Widget review({int extra = 0, void Function(DateTime)? onAdd}) => PicksReviewScreen(
        days: [
          for (final (i, (d, ps)) in samplePicks.indexed)
            (d, [
              ...ps,
              if (i == 2) for (var k = 0; k < extra; k++) PhotoRef('e$k', ps[k % ps.length].path),
              if (i == 0) for (var k = 0; k < 2; k++) PhotoRef('v$k', ps[k + 2].path, videoMs: 12000 + k * 41000), // the 2 videos
            ]),
        ],
        must: sampleMustPicks,
        coverId: sampleCoverId,
        from: 186,
        videos: 2,
        onTapPhoto: (_) {},
        onAdd: onAdd ?? (_) {},
        onBack: no,
        onMake: no,
      );

  testWidgets('picks review: badges, counts, add', (t) async {
    DateTime? added;
    await pump(t, review(onAdd: (d) => added = d), 'd4-3-review');
    expect(find.text('후보 38장을 골랐어요'), findsOneWidget);
    expect(find.text('사진 38 · 영상 2'), findsOneWidget);
    expect(find.text('꼭'), findsNWidgets(3));
    expect(find.text('표지'), findsOneWidget);
    expect(find.textContaining('30장쯤이 책에'), findsNothing); // word-joined text: checked below by its plain form
    expect(find.text(kw('이 중 30장쯤이 책에 들어가요. 꼭 넣을 사진은 눌러서 표시해요.')), findsOneWidget);
    expect(find.text('이대로 책 만들기'), findsOneWidget);
    expect(find.text('모양 바꾸기 ›'), findsNothing); // the shape screen always comes next
    await t.tap(find.text('직접\n더하기').first);
    expect(added, DateTime(2026, 6, 12));
  });

  testWidgets('picks review: [+] locks at 70 candidates (photos + videos)', (t) async {
    var adds = 0;
    await pump(t, review(extra: 30, onAdd: (_) => adds++)); // 68 photos + 2 videos
    await t.tap(find.text('직접\n더하기').first);
    await t.pump();
    expect(adds, 0);
    expect(find.text('후보는 70장까지'), findsOneWidget);
  });

  testWidgets('swap sheet', (t) async {
    await pump(t, review());
    final ctx = t.element(find.byType(PicksReviewScreen));
    showSheet<void>(
        ctx,
        (_) => SwapSheet(
            photo: samplePicks[0].$2[1],
            place: '협재 해변',
            when: '6.12 금 13:20',
            alts: [for (var i = 0; i < 5; i++) ...sampleAlts], // 15: three shown, the rest behind +11
            samePlace: 14,
            onSwap: (_) {},
            onRemove: no,
            onMust: no,
            onCover: no));
    await t.pumpAndSettle();
    await shot(t, 'd4-4-swap');
    expect(find.text('이 사진 대신'), findsOneWidget);
    expect(find.text('+11'), findsOneWidget);
    expect(find.text('아까 둘 중'), findsOneWidget);
    expect(find.text('표지로'), findsOneWidget);
    // [+11 더 보기] on a short phone: the sheet scrolls instead of overflowing, and the buttons can be reached
    t.view.physicalSize = const Size(360, 560) * 2;
    await t.pumpAndSettle();
    await t.tap(find.text('+11'));
    await t.pumpAndSettle();
    await t.ensureVisible(find.text('표지로'));
    await t.pumpAndSettle();
    expect(find.text('표지로').hitTestable(), findsOneWidget);
    await shot(t, 'd4-4-swap-more-short');
  });

  Widget book({BookTip? tip, BookBanner? banner, VoidCallback? onDone}) => BookView(
        onDone: onDone,
        title: '제주 2박 3일',
        page: const ColoredBox(color: Color(0xFFDDDDDD)),
        onBack: no,
        onEdit: no,
        onExport: no,
        tip: tip,
        banner: banner,
      );

  testWidgets('book opened from the shelf: 다듬기 and 내보내기 under ⋯', (t) async {
    var exported = 0;
    await pump(t, BookView(title: '제주', page: const SizedBox(), onBack: no, onEdit: no, onExport: () => exported++), 'd5-1-book-shelf');
    expect(find.text('다듬기'), findsNothing);
    await t.tap(find.byKey(const ValueKey('book-more')));
    await t.pumpAndSettle();
    expect(find.text('다듬기'), findsOneWidget);
    await t.tap(find.text('내보내기'));
    await t.pumpAndSettle();
    expect(exported, 1);
  });

  testWidgets('book view + page sheet (and the spent rewrite state)', (t) async {
    var ok = false;
    // a wide screen has room for all three; a 360 dp phone folds 내보내기 under ⋯ so the title and [완료] fit
    await pump(t, book(onDone: no), null, const Size(800, 400));
    expect(find.text('다듬기'), findsOneWidget);
    expect(find.text('내보내기'), findsOneWidget);
    expect(find.text('완료'), findsOneWidget);
    await pump(t, book(tip: BookTip('이번 책은 무료예요 (2권 중 첫 번째).', onOk: () => ok = true), onDone: no), 'd5-1-book');
    expect(find.text('다듬기'), findsOneWidget); // just made: 다듬기 stays in sight
    expect(find.text('내보내기'), findsNothing);
    expect(find.byKey(const ValueKey('book-more')), findsOneWidget);
    expect(find.text('완료'), findsOneWidget);
    await t.tap(find.text('확인'));
    expect(ok, isTrue);
    var rewrote = 0;
    Future<void> sheet(int used) async {
      showSheet<void>(
          t.element(find.byType(BookView)),
          (_) => PageSheet(
              heading: '2쪽 · 협재 해변', when: '6.12 금 13:20', samePlace: 14, rewrites: used, onSwapPhoto: no, onRewrite: () => rewrote++));
      await t.pumpAndSettle();
    }

    await sheet(3);
    await shot(t, 'd5-2-page-sheet');
    await t.tap(find.text('글 다시 쓰기'));
    expect(rewrote, 1);
    Navigator.of(t.element(find.byType(PageSheet))).pop();
    await t.pumpAndSettle();
    await sheet(maxRewrites);
    expect(find.text(kw('이 책은 다시 쓰기를 다 썼어요')), findsOneWidget);
    await t.tap(find.text('글 다시 쓰기'));
    expect(rewrote, 1);
  });

  testWidgets('extras shows no price: it is on the next screen', (t) async {
    await pump(
        t,
        ExtrasScreen(
            draft: NewBookDraft(),
            photos: 96,
            onBack: no,
            onMust: no,
            onNotes: no,
            onTimeline: no,
            onMake: no),
        'd5-3-price-extras');
    expect(find.textContaining('원 결제'), findsNothing);
    expect(find.text(kw('빠지면 안 되는 사진이 있으면 골라 두세요')), findsOneWidget);
  });

  testWidgets('fail: fewer than 5 photos', (t) async {
    await pump(
        t,
        FewPhotosScreen(
            thumbs: const ['assets/sample/d2.jpg', 'assets/sample/d7.jpg', 'assets/sample/d1.jpg'],
            wider: '8월 14–16일',
            widerCount: 27,
            onClose: no,
            onWiden: no,
            onRedo: no),
        'd5-5-few');
    expect(find.text('이 기간엔 사진이 3장뿐이에요'), findsOneWidget);
    expect(find.text('8월 14–16일로 넓히기'), findsOneWidget);
  });

  testWidgets('fail: quota and offline banners', (t) async {
    await pump(t, book(banner: quotaBanner(onRetry: no, onClose: no)), 'd5-6-quota');
    expect(find.text('글 없이 만들었어요'), findsOneWidget);
    expect(find.text('닫기'), findsOneWidget);
    await pump(t, book(banner: offlineBanner(38, onRetry: no, onNoText: no)), 'd5-7-offline');
    expect(find.text('글을 못 썼어요'), findsOneWidget);
    expect(find.text('글 없이 두기'), findsOneWidget);
  });

  testWidgets('fail: unreadable note file', (t) async {
    await pump(
        t,
        NotesScreen(
            items: [sampleNotes[0], const NoteItem('여행일기.hwp', '이 파일만 빼고 만들어요. txt · md · html · pdf · 사진은 읽을 수 있어요', bad: true)],
            onBack: no,
            onPaste: no,
            onFile: no,
            onHandwriting: no,
            onTapItem: (_) {},
            onDone: no),
        'd5-8-badnote');
    expect(find.text('1개 넣음'), findsOneWidget);
    expect(find.text('1개 넣기'), findsOneWidget);
    expect(find.text('못 읽은 파일: 여행일기.hwp'), findsOneWidget);
    expect(find.text('한글 파일은 PDF로 저장해서 다시 넣어 보세요.'), findsOneWidget);
  });

  testWidgets('fail: timeline unreadable', (t) async {
    await pump(t, TimelineFailScreen(file: 'Records.json', range: '6월 12–14일', noGps: 6, onBack: no, onContinue: no, onOther: no), 'd5-9-timeline');
    expect(find.text('타임라인을 못 읽었어요'), findsOneWidget);
    expect(find.text('사진 위치로 계속'), findsOneWidget);
  });

  testWidgets('fail: partial photo access', (t) async {
    await pump(
        t,
        DatesScreen(month: sampleMonth, photos: samplePhotosPerDay, partial: 42, onOpenSettings: no, onClose: no, onNext: (_, _) {}),
        'd5-10-partial');
    expect(find.text('설정에서 모두 허용'), findsOneWidget);
    await t.tap(find.text('42장으로 계속'));
    await t.pump();
    expect(find.text('다음'), findsOneWidget);
  });

  testWidgets('settings', (t) async {
    (ShelfView, String)? saved;
    var backs = 0;
    await pump(
        t,
        SettingsScreen(
            view: ShelfView.display,
            quality: 'reduced',
            books: 5,
            freeLeft: 0,
            access: '모두 허용 · 위치 읽기 켜짐',
            version: '0.1.0',
            onSave: (v, q) => saved = (v, q),
            onBack: () => backs++,
            onAccess: no,
            onTerms: no),
        'd6-settings');
    expect(find.text('책장 기본 보기'), findsOneWidget);
    expect(find.text('5권'), findsOneWidget);
    expect(find.text(kw('무료 2권 중 2권 씀 · 다음 책부터 1권 1,500원')), findsOneWidget);
    // T-0214: nothing saves until [저장]; leaving with changes asks, 나가기 drops them
    await t.tap(find.text('취소'));
    expect(backs, 1); // no change: leaves at once
    await t.tap(find.text('연도'));
    await t.pump();
    expect(saved, isNull);
    await shot(t, 'd6-settings-dirty');
    await t.tap(find.text('취소'));
    await t.pumpAndSettle();
    expect(find.text('저장하지 않고 나갈까요?'), findsOneWidget);
    await t.tap(find.text('나가기'));
    await t.pumpAndSettle();
    expect((backs, saved), (2, null));
    await t.tap(find.text('한 권씩'));
    await t.tap(find.text('원본 그대로'));
    await t.pump();
    await t.tap(find.text('저장'));
    expect(saved, (ShelfView.one, 'original'));
  });

  testWidgets('video sheet', (t) async {
    await pump(t, review());
    expect(find.text('0:12'), findsOneWidget); // the ▶ tile shows the length
    final ctx = t.element(find.byType(PicksReviewScreen));
    final v = samplePicks[0].$2[2];
    showSheet<void>(
        ctx,
        (_) => VideoSheet(
            video: PhotoRef('v0', v.path, videoMs: 12000),
            place: '협재 해변',
            when: '6.12 금 13:20',
            durationMs: 12000,
            clip: (4800, 8800),
            file: () async => null,
            scenes: () async => const [],
            alts: [for (final p in samplePicks[0].$2.take(3)) PhotoRef(p.id, p.path, videoMs: 30000)],
            onStart: (ms) async => (ms, ms + 4000),
            onSwap: (_) {},
            onRemove: no));
    await t.pumpAndSettle();
    await shot(t, 'd4-5-video');
    expect(find.text('어디부터 넣을까요?'), findsOneWidget);
    expect(find.text('0:04~0:08 넣어요 · 전체 0:12'), findsOneWidget);
  });
}
