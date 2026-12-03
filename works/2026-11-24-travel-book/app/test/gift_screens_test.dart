// r39 E: the arrival screen, the empty shelf's gift button, settings' gift row, and the sender wording.
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart' show ValueKey, Widget;
import 'package:tripbook/core/library.dart';
import 'package:tripbook/flow/gift_flow.dart';
import 'package:tripbook/ui/gift_arrival.dart';
import 'package:tripbook/ui/settings.dart';
import 'package:tripbook/ui/shelf.dart';

import 'harness.dart';

void main() {
  setUpAll(loadFonts);
  void no() {}

  testWidgets('arrival: sender line, progress, then the note and 펼쳐 보기', (t) async {
    await pump(t, const GiftArrivalScreen(giver: '민지', title: '발리', meta: '발리 · 24쪽 · 48MB', progress: .6, done: false), 'e2-arrival');
    expect(find.text('민지 님이 보낸 책'), findsOneWidget);
    expect(find.text('책이 도착했어요'), findsOneWidget);
    expect(find.text('책장에 꽂는 중이에요'), findsOneWidget);
    var opened = 0;
    await pump(t, GiftArrivalScreen(giver: null, title: '발리', meta: '발리 · 24쪽 · 5.1–5.8', progress: 1, done: true, onOpen: () => opened++), 'e3-done');
    expect(find.text('선물받은 책'), findsOneWidget); // no name given
    await t.tap(find.text('펼쳐 보기'));
    expect(opened, 1);
  });

  testWidgets('shelf: the empty shelf offers 선물 받은 책 넣기; a gift carries its ribbon and sender', (t) async {
    var tapped = 0;
    Widget shelf(List<ShelfBook> bs) => Shelf(
        books: bs, view: ShelfView.display, onViewChanged: (_) {}, onOpen: (_) {}, onExport: (_) {}, onRename: (_) {}, onDelete: (_) {},
        onNew: no, onSettings: no, onGiftIn: () => tapped++);
    await pump(t, shelf(const []), 'e5-empty');
    await t.tap(find.text('선물 받은 책 넣기'));
    expect(tapped, 1);
    final b = ShelfBook(id: 'g', title: '발리', start: DateTime(2026, 5, 1), end: DateTime(2026, 5, 8), pages: 24, gifted: true, giftFrom: '민지');
    await pump(t, shelf([b]), 'e4-shelf');
    expect(find.text('선물'), findsOneWidget);
    expect(find.textContaining('민지 님의 선물'), findsOneWidget);
    expect(find.text('선물 받은 책 넣기'), findsNothing); // with books it moves to settings
  });

  testWidgets('settings: the gift row is at the top once there are books', (t) async {
    await pump(t, SettingsScreen(view: ShelfView.display, quality: 'reduced', books: 2, freeLeft: 1, access: '모두 허용', version: '0.1.0',
        onView: (_) {}, onQuality: (_) {}, onBack: no, onAccess: no, onGiftIn: no), 'e6-settings');
    expect(find.text('선물 받은 책 넣기'), findsOneWidget);
  });

  testWidgets('gift card: top line follows the name; the dialog shows 이렇게 가요 and the card updates as typed', (t) async {
    await pump(t, const GiftCard(giver: '민지', title: '캐나다', pages: 32), 'r40-card');
    expect(find.text('민지 님이 보낸 책'), findsOneWidget);
    expect(find.text('캐나다 · 32쪽'), findsOneWidget);
    await pump(t, const GiftCard(giver: null, title: '캐나다', pages: 32));
    expect(find.text('선물받은 책'), findsOneWidget);
    await pump(t, const GiftDialog(name: '', mb: 45, big: false, title: '캐나다', pages: 32), 'r40-dialog');
    expect(find.text('이렇게 가요'), findsOneWidget);
    expect(find.text('2  책 파일 약 45MB'), findsOneWidget);
    expect(find.text('선물받은 책'), findsOneWidget);
    await t.enterText(find.byKey(const ValueKey('gift-name')), '민지');
    await t.pump();
    expect(find.text('민지 님이 보낸 책'), findsOneWidget);
  });

  test('a failure says what to do next, and the share text carries the install link', () {
    expect(giftNextStep('책 파일이 너무 커요 (600MB까지)'), contains('작게'));
    expect(giftNextStep('여행 한 권 책 파일이 아니에요'), contains('다시'));
    expect(giftNextStep('더 새로운 앱으로 만든 책이에요. 앱을 업데이트한 뒤 다시 열어 주세요'), isEmpty);
    expect(giftShareText(withLink: true), contains('https://play.google.com/store/apps/details?id=kr.dot.tripbook'));
    expect(giftShareText(withLink: false), isNot(contains('https')));
  });
}
