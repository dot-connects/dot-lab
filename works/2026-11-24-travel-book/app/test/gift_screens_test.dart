// r48 선물 코드 screens: the arrival screen while downloading, the shelf's 선물 받기 pill, settings' row, the gift dialog,
// the upload card, the code screen, the code field and its errors.
import 'dart:async';

import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:tripbook/core/library.dart';
import 'package:tripbook/flow/gift_flow.dart';
import 'package:tripbook/ui/gift_arrival.dart';
import 'package:tripbook/ui/gift_screens.dart';
import 'package:tripbook/ui/settings.dart';
import 'package:tripbook/ui/shelf.dart';

import 'harness.dart';

class _Err implements Exception {
  final String kind;
  const _Err(this.kind);
}

void main() {
  setUpAll(loadFonts);
  void no() {}

  testWidgets('arrival: downloading (r5), then shelving, then the note and 펼쳐 보기', (t) async {
    await pump(t, const GiftArrivalScreen(giver: '민지', title: '캐나다', meta: '캐나다 · 45MB', progress: .4, done: false, got: 18 * 1048576 + 5, total: 45 * 1048576 - 7), 'r48-r5');
    expect(find.text('책이 도착했어요'), findsOneWidget);
    expect(find.textContaining('책을 받는 중이에요 · 18 / 45MB', findRichText: true), findsOneWidget);
    await pump(t, const GiftArrivalScreen(giver: '민지', title: '발리', meta: '발리 · 24쪽 · 48MB', progress: .6, done: false));
    expect(find.text('책장에 꽂는 중이에요'), findsOneWidget);
    var opened = 0;
    await pump(t, GiftArrivalScreen(giver: null, title: '발리', meta: '발리 · 24쪽 · 5.1–5.8', progress: 1, done: true, onOpen: () => opened++));
    expect(find.text('선물받은 책'), findsOneWidget); // no name given
    await t.tap(find.text('펼쳐 보기'));
    expect(opened, 1);
  });

  testWidgets('shelf: 선물 받기 sits at the bottom left, empty or not; a gift carries its ribbon and sender', (t) async {
    var tapped = 0;
    Widget shelf(List<ShelfBook> bs) => Shelf(
        books: bs, view: ShelfView.display, onViewChanged: (_) {}, onOpen: (_) {}, onExport: (_) {}, onRename: (_) {}, onDelete: (_) {},
        onNew: no, onSettings: no, onGiftIn: () => tapped++);
    await pump(t, shelf(const []), 'r48-r2a');
    await t.tap(find.text('선물 받기'));
    expect(tapped, 1);
    final b = ShelfBook(id: 'g', title: '발리', start: DateTime(2026, 5, 1), end: DateTime(2026, 5, 8), pages: 24, gifted: true, giftFrom: '민지');
    await pump(t, shelf([b]), 'r48-r2b');
    expect(find.text('선물'), findsOneWidget);
    expect(find.textContaining('민지 님의 선물'), findsOneWidget);
    await t.tap(find.text('선물 받기'));
    expect(tapped, 2);
  });

  testWidgets('settings: 선물 받기 · 받은 코드를 넣어요 at the top', (t) async {
    var tapped = 0;
    await pump(t, SettingsScreen(view: ShelfView.display, quality: 'reduced', books: 2, freeLeft: 1, access: '모두 허용', version: '0.1.0',
        onView: (_) {}, onQuality: (_) {}, onBack: no, onAccess: no, onGiftIn: () => tapped++));
    await t.tap(find.text('선물 받기'));
    expect(tapped, 1);
  });

  testWidgets('gift dialog (s1): 이렇게 가요 in three steps, the 7-day note, 코드 만들기; a big book still offers 작게', (t) async {
    await pump(t, const GiftDialog(name: '민지', mb: 45, big: false, title: '캐나다'), 'r48-s1');
    expect(find.text('이렇게 가요'), findsOneWidget);
    expect(find.text('책 올리기  약 45MB', findRichText: true), findsOneWidget);
    expect(find.text('코드가 담긴 글 보내기'), findsOneWidget);
    expect(find.text('올린 책은 7일 뒤에 서버에서 지워져요.'), findsOneWidget);
    expect(find.text('코드 만들기'), findsOneWidget);
    await pump(t, const GiftDialog(name: '', mb: 250, big: true, title: '캐나다'));
    expect(find.text('작게 만들어 보내기'), findsOneWidget);
    expect(find.text('그대로 보내기'), findsOneWidget);
  });

  testWidgets('upload card (r49 B): percent and MB under the filling cover; 취소 closes at once with the cancel value and the run is told', (t) async {
    final done = Completer<String>();
    late void Function(int, int) progress;
    late bool Function() cancelled;
    Object? closed = 'open';
    await pump(t, Builder(builder: (c) => Scaffold(body: Center(child: TextButton(
        onPressed: () async => closed = await showDialog<Object?>(context: c, builder: (_) => GiftUploadDialog<String>(
            title: '캐나다', pages: 32, cover: 'assets/samples/s07.jpg', cancelled: 'cancel', run: (p, k) { progress = p; cancelled = k; return done.future; })),
        child: const Text('go'))))));
    await t.tap(find.text('go'));
    await t.pump();
    progress(18 * 1048576, 45 * 1048576);
    await t.pump(const Duration(milliseconds: 400)); // the dialog's entrance
    await t.pump(const Duration(milliseconds: 450)); // the cover glides up to 40%
    await shot(t, 'r49-ub', settle: false);
    expect(find.text('책을 올리는 중이에요'), findsOneWidget);
    expect(find.textContaining('18 / 45MB', findRichText: true), findsOneWidget);
    expect(find.text('40%', findRichText: true), findsOneWidget);
    await t.tap(find.text('취소'));
    await t.pumpAndSettle();
    expect(closed, 'cancel');
    expect(cancelled(), isTrue);
    done.complete('late'); // a run that ends after 취소 changes nothing
    await t.pump();
    expect(closed, 'cancel');
  });

  testWidgets('code screen (s3a): the code with its dash, the deadline day, share and copy', (t) async {
    var shared = 0, copied = 0;
    await pump(t, GiftCodeScreen(giver: '민지', title: '캐나다', pages: 32, code: 'K7Q4MX', expires: DateTime.utc(2026, 12, 11, 5),
        onShare: () => shared++, onCopy: () => copied++, onClose: no), 'r48-s3a', const Size(360, 780));
    expect(find.text('민지 님이 보내는 책'), findsOneWidget);
    expect(find.text('K7Q-4MX'), findsOneWidget);
    expect(find.text('12월 11일까지 받을 수 있어요'), findsOneWidget);
    await t.tap(find.text('카톡 등으로 보내기'));
    await t.tap(find.text('코드 복사'));
    expect((shared, copied), (1, 1));
  });

  testWidgets('code field (r3b): typed upper case with the dash; 책 받기 only at 6; [붙여넣기] takes the code out of the message', (t) async {
    final asked = <String>[];
    await pump(t, GiftReceiveScreen<String>(find: (c) async { asked.add(c); throw const _Err('code'); }, errorKind: (e) => (e as _Err).kind));
    expect(find.text('선물 코드를 넣어 주세요'), findsOneWidget);
    expect(find.textContaining('같은 코드예요'), findsNothing); // operator 12-04: the two hint lines are gone
    await t.enterText(find.byKey(const ValueKey('gift-code-field')), 'k7q4');
    await t.pump();
    expect(find.text('K7Q-4'), findsOneWidget);
    await shot(t, 'r48-r3b', settle: false);
    await t.tap(find.text('책 받기'));
    expect(asked, isEmpty); // not 6 yet
    t.binding.defaultBinaryMessenger.setMockMethodCallHandler(SystemChannels.platform, (c) async =>
        c.method == 'Clipboard.getData' ? {'text': '여행 책 「캐나다」를 선물해요.\n선물 코드: K7Q-4MZ\n...'} : null);
    addTearDown(() => t.binding.defaultBinaryMessenger.setMockMethodCallHandler(SystemChannels.platform, null));
    await t.tap(find.text('붙여넣기'));
    await t.pump();
    expect(find.text('K7Q-4MZ'), findsOneWidget);
    await t.tap(find.text('책 받기'));
    await t.pump();
    expect(asked, ['K7Q4MZ']);
    expect(find.text('이 코드로 온 선물을 찾지 못했어요'), findsOneWidget);
    await shot(t, 'r48-r4a', settle: false);
  });

  testWidgets('code field: 0 O 1 I never reach the server; expired and no network say what to do; a found code closes the screen', (t) async {
    final asked = <String>[];
    var answer = 'expired';
    Object? closed;
    await pump(t, Builder(builder: (c) => Scaffold(body: Center(child: TextButton(
        onPressed: () async => closed = await Navigator.of(c).push(MaterialPageRoute<String>(builder: (_) => GiftReceiveScreen<String>(
            initial: 'K7Q4MX',
            find: (code) async { asked.add(code); if (answer == 'ok') return 'found $code'; throw _Err(answer); },
            errorKind: (e) => (e as _Err).kind))),
        child: const Text('go'))))));
    await t.tap(find.text('go'));
    await t.pumpAndSettle();
    expect(asked, ['K7Q4MX']); // a clipboard code is looked up at once
    expect(find.text('받을 수 있는 기간이 지났어요'), findsOneWidget);
    await shot(t, 'r48-r4b');
    answer = 'net';
    await t.tap(find.text('책 받기'));
    await t.pumpAndSettle();
    expect(find.text('인터넷에 연결되지 않았어요'), findsOneWidget);
    await shot(t, 'r48-r4c');
    await t.enterText(find.byKey(const ValueKey('gift-code-field')), 'K7Q4M0');
    await t.pump();
    expect(find.text('인터넷에 연결되지 않았어요'), findsNothing); // typing clears the error
    await t.tap(find.text('책 받기'));
    await t.pump();
    expect(find.text('이 코드로 온 선물을 찾지 못했어요'), findsOneWidget);
    expect(asked, ['K7Q4MX', 'K7Q4MX']);
    answer = 'ok';
    await t.enterText(find.byKey(const ValueKey('gift-code-field')), 'K7Q4MX');
    await t.pump();
    await t.tap(find.text('책 받기'));
    await t.pumpAndSettle();
    expect(closed, 'found K7Q4MX');
  });

  testWidgets('clipboard sheet (r1a): the code, 선물 받기 or 나중에', (t) async {
    bool? said;
    await pump(t, Builder(builder: (c) => Scaffold(body: Center(child: TextButton(onPressed: () async => said = await askClipboardGift(c, 'K7Q4MX'), child: const Text('go'))))));
    await t.tap(find.text('go'));
    await t.pumpAndSettle();
    await shot(t, 'r48-r1a');
    expect(find.text('복사한 선물 코드가 있어요'), findsOneWidget);
    expect(find.text('K7Q-4MX'), findsOneWidget);
    await t.tap(find.text('나중에'));
    await t.pumpAndSettle();
    expect(said, isFalse);
  });

  test('a failure says what to do next', () {
    expect(giftNextStep('책 파일이 너무 커요 (600MB까지)'), contains('작게'));
    expect(giftNextStep('여행 한 권 책 파일이 아니에요'), contains('한 번 더 선물'));
    expect(giftNextStep('더 새로운 앱으로 만든 책이에요. 앱을 업데이트한 뒤 다시 열어 주세요'), isEmpty);
  });
}
