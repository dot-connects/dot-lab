// 12-02 flow: the month cap switches 새 책 off, payment moves to the pick step, the finished book asks to confirm or refund,
// the refund asks twice and takes the feedback, a confirmed book opens 다듬기 once in full and then in the limited mode.
import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:tripbook/book/phone_source.dart';
import 'package:tripbook/book/store.dart';
import 'package:tripbook/core/book.dart';
import 'package:tripbook/core/edit.dart';
import 'package:tripbook/core/library.dart';
import 'package:tripbook/core/models.dart';
import 'package:tripbook/core/prefs.dart';
import 'package:tripbook/flow/app.dart';
import 'package:tripbook/flow/gift_flow.dart';
import 'package:tripbook/flow/edit_flow.dart';
import 'package:tripbook/flow/refund_flow.dart';
import 'package:tripbook/pipeline.dart';
import 'package:tripbook/ui/book_view.dart';
import 'package:tripbook/ui/new_book/draft.dart';
import 'package:tripbook/ui/new_book/extras.dart';
import 'package:tripbook/ui/shelf.dart';
import 'package:tripbook/ui/tokens.dart';

import 'harness.dart';
import 'billing_test.dart' show FakeApi, FakeBilling;
import 'pipeline_test.dart' show FakeAi, FakeSource;

Book _preview({bool paid = true, bool unlocked = false, String id = 'bk1'}) => Book(
    id: id, from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), opts: BookOptions(), theme: 'a', pool: const [], picks: const [], title: '제주',
    stage: 'written', unlocked: unlocked, paid: paid, pages: [PageSpec('a/c-bleed', const []), PageSpec('a/text', const [])]);

void main() {
  setUpAll(loadFonts);
  void no() {}
  late Directory tmp;
  late BookStore store;
  late FakeAi ai;
  late App app;
  setUp(() {
    tmp = Directory.systemTemp.createTempSync('r38');
    store = BookStore(Directory('${tmp.path}/books'));
    ai = FakeAi();
    app = App(prefs: Prefs(File('${tmp.path}/prefs.json')), store: store,
        pipe: Pipeline(src: FakeSource(), ai: ai, store: store, layoutsJson: (_) async => '[]'), src: _NoSrc());
  });
  tearDown(() => tmp.deleteSync(recursive: true));

  test('the book carries paid, editOnce and editLocked through JSON; only gifted books are limited, the first save closes the rewrite', () {
    final b = _preview()..editOnce = true;
    final back = Book.fromJson(jsonDecode(jsonEncode(b.toJson())) as Map<String, dynamic>);
    expect((back.paid, back.editOnce, back.editLocked, back.editLimited), (true, true, false, false));
    expect(back.rewriteClosed, isFalse);
    expect(closeRewrite(back), isTrue);
    expect((back.editOnce, back.rewriteClosed, back.editLimited), (false, true, false)); // photos stay open
    expect(closeRewrite(back), isFalse);
    expect(Book.fromJson(jsonDecode(jsonEncode(back.toJson())) as Map<String, dynamic>).rewriteClosed, isTrue);
    final old = Book.fromJson(jsonDecode(jsonEncode(_preview(unlocked: true).toJson())) as Map<String, dynamic>);
    expect(closeRewrite(old), isFalse); // a book confirmed before this flow stays full
    expect(old.editLimited, isFalse);
    expect((_preview()..gifted = true).editLimited, isTrue);
  });

  test('confirming counts the book once and queues the one full 다듬기; a refunded (deleted) book counts for nothing', () async {
    final b = _preview();
    await store.save(b);
    expect(freeLeft([]), 2);
    expect(await app.unlockBook(b), isTrue);
    expect((b.unlocked, b.editOnce), (true, true));
    expect(await app.unlockBook(b), isTrue); // a second tap changes nothing
    expect(app.prefs.made, 1);
    final other = _preview(id: 'bk2');
    await store.save(other);
    await store.delete(other.id); // refunded
    expect(await store.load('bk2'), isNull);
    expect((await store.all()).length, 1);
  });

  test('the month cap during making: an unconfirmed book is taken back, a confirmed one is left; the cap flag goes on', () async {
    final fresh = _preview(), done = _preview(unlocked: true, id: 'bk2');
    await store.save(fresh);
    await store.save(done);
    expect(app.capHit.value, isFalse);
    await app.capStop(fresh);
    await app.capStop(done);
    expect(app.capHit.value, isTrue);
    expect(await store.load('bk1'), isNull);
    expect(await store.load('bk2'), isNotNull);
  });

  testWidgets('the shelf: with the cap reached 새 책 is off and says 서비스 점검 중입니다', (t) async {
    var made = 0;
    Widget shelf(bool blocked) => Shelf(
        books: const [], view: ShelfView.display, onViewChanged: (_) {}, onOpen: (_) {}, onExport: (_) {}, onRename: (_) {}, onDelete: (_) {},
        onNew: () => made++, onSettings: no, newBlocked: blocked, now: DateTime(2026, 11, 25));
    await pump(t, shelf(false));
    expect(find.byKey(const ValueKey('cap-notice')), findsNothing);
    await t.tap(find.text('첫 책 만들기'));
    expect(made, 1);
    await pump(t, shelf(true), 'r38-a-cap');
    expect(find.text('서비스 점검 중입니다'), findsOneWidget);
    await t.tap(find.text('첫 책 만들기'));
    expect(made, 1);
  });

  testWidgets('extras: a step on the way, no price and no payment here; used-up refunds switch it off with the reason', (t) async {
    var started = 0;
    Widget extras({String? block}) => ExtrasScreen(draft: NewBookDraft(), photos: 96,
        blockReason: block, onBack: no, onMust: no, onNotes: no, onTimeline: no, onMake: () => started++);
    await pump(t, extras(block: '이번 달 환불은 3번까지예요'));
    expect(find.text('이번 달 환불은 3번까지예요'), findsOneWidget);
    await t.tap(find.text('다음 · 책 모양 고르기'));
    expect(started, 0);
    await pump(t, extras());
    expect(find.textContaining('원 결제'), findsNothing);
    await t.tap(find.text('다음 · 책 모양 고르기'));
    expect(started, 1);
  });

  testWidgets('다듬기: opening and leaving changes nothing', (t) async {
    final b = _preview(unlocked: true, paid: true)..editOnce = true;
    await t.runAsync(() => store.save(b));
    final nav = GlobalKey<NavigatorState>();
    await pump(t, Navigator(key: nav, onGenerateRoute: (_) => MaterialPageRoute<void>(builder: (_) => const Scaffold(body: Text('책')))));
    unawaited(nav.currentState!.push(MaterialPageRoute<bool>(builder: (_) => EditFlow(app: app, book: b))));
    await t.pump();
    nav.currentState!.pop(false);
    await t.pump(const Duration(seconds: 1));
    expect((b.editOnce, b.rewriteClosed), (true, false)); // looked in, changed nothing
  });

  testWidgets('the finished book before confirming: the line and the two buttons', (t) async {
    var confirm = 0, refund = 0;
    await pump(t, BookView(title: '제주', page: const SizedBox(), onBack: no, onEdit: no, onExport: no,
        previewTitle: '마음에 들면 확정해 주세요', previewNote: '확정하면 끝까지 볼 수 있어요. 확정하기 전에는 전액 환불돼요.',
        confirmLabel: '확정하고 끝까지 보기', refundLabel: '취소하고 환불받기', onConfirm: () => confirm++, onRefund: () => refund++), 'r38-b-preview');
    expect(find.text('마음에 들면 확정해 주세요'), findsOneWidget);
    await t.tap(find.text('확정하고 끝까지 보기'));
    await t.tap(find.text('취소하고 환불받기'));
    expect((confirm, refund), (1, 1));
  });

  testWidgets('refund: [취소] only closes a popup; feedback can be skipped; the end deletes the book; limited mode shows no swap', (t) async {
    t.binding.defaultBinaryMessenger.setMockMethodCallHandler(const MethodChannel('kr.dot.tripbook/device'), (_) async => null); // no ANDROID_ID here
    final b = _preview();
    await t.runAsync(() => store.save(b));
    late BuildContext ctx;
    final nav = GlobalKey<NavigatorState>();
    await pump(t, Navigator(key: nav, onGenerateRoute: (_) => MaterialPageRoute<void>(builder: (c) { ctx = c; return const Scaffold(body: Text('책')); })));
    unawaited(refundBook(ctx, app, b).catchError((Object e, StackTrace st) { debugPrint('REFUND ERR $e $st'); }));
    await t.pumpAndSettle();
    expect(find.text('환불받을까요?'), findsOneWidget);
    await shot(t, 'r38-c-popup1', settle: false);
    await t.tap(find.byKey(const ValueKey('refund-cancel-1')));
    await t.pumpAndSettle();
    expect(find.text('환불받을까요?'), findsNothing);
    expect(await t.runAsync(() => store.load('bk1')), isNotNull); // cancel = only the popup closed
    unawaited(refundBook(ctx, app, b).catchError((Object e, StackTrace st) { debugPrint('REFUND ERR $e $st'); }));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('refund-go-1')));
    await t.pumpAndSettle();
    expect(find.text('어떤 점이 마음에 안 들었나요?'), findsOneWidget);
    TextButton submit() => t.widget<TextButton>(find.byKey(const ValueKey('refund-submit')));
    expect(submit().onPressed, isNotNull); // the money does not wait for a reason
    expect(find.text('건너뛰고 환불받기'), findsOneWidget);
    await t.tap(find.byKey(const ValueKey('refund-cancel-2')));
    await t.pumpAndSettle();
    expect(await t.runAsync(() => store.load('bk1')), isNotNull);
    unawaited(refundBook(ctx, app, b).catchError((Object e, StackTrace st) { debugPrint('REFUND ERR $e $st'); }));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('refund-go-1')));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('chip-photos')));
    await t.pump();
    expect(find.text('보내고 환불받기'), findsOneWidget);
    await t.enterText(find.byKey(const ValueKey('feedback-text')), '같은 사진이 많았어요');
    await shot(t, 'r38-c-popup2', settle: false);
    await t.tap(find.byKey(const ValueKey('refund-submit')));
    await t.pumpAndSettle(); // the popup closes, the refund runs up to the folder delete
    await t.runAsync(() => Future<void>.delayed(const Duration(milliseconds: 400))); // the book's folder is deleted on the real clock
    await t.pumpAndSettle();
    expect(await t.runAsync(() => store.load('bk1')), isNull, reason: 'deleted');
    await t.runAsync(() => Future<void>.delayed(const Duration(milliseconds: 300)));
    await t.pumpAndSettle();
    expect(find.byType(RefundDoneScreen), findsOneWidget);
    await shot(t, 'r38-c-done', settle: false);
    expect(find.text('환불했어요'), findsOneWidget);
    expect(find.textContaining('1,500원'), findsOneWidget);
    expect(await t.runAsync(() => store.load('bk1')), isNull); // deleted
  });

  testWidgets('지우기 on the shelf: a paid, unconfirmed book is refunded before it goes; no refund, no delete', (t) async {
    t.binding.defaultBinaryMessenger.setMockMethodCallHandler(const MethodChannel('kr.dot.tripbook/device'), (_) async => null);
    final api = FakeApi();
    final paidApp = App(prefs: Prefs(File('${tmp.path}/prefs.json')), store: store, pipe: app.pipe, src: _NoSrc(),
        billing: FakeBilling(), purchases: api, billingDeviceId: () async => 'a1b2c3d4e5f60718');
    late BuildContext ctx;
    await pump(t, Navigator(onGenerateRoute: (_) => MaterialPageRoute<void>(builder: (c) { ctx = c; return const Scaffold(body: Text('책장')); })));
    Future<void> settle() async {
      for (var k = 0; k < 8; k++) { // each file step ends on the real clock, the next one starts on a pump
        await t.pumpAndSettle();
        await t.runAsync(() => Future<void>.delayed(const Duration(milliseconds: 80)));
      }
      await t.pumpAndSettle();
    }
    Future<bool?> delete(Book b, {required bool go}) async {
      bool? out;
      unawaited(deleteFromShelf(ctx, paidApp, b).then((v) => out = v));
      await settle();
      if (find.byKey(const ValueKey('refund-go-1')).evaluate().isEmpty) return out;
      await t.tap(find.byKey(ValueKey(go ? 'refund-go-1' : 'refund-cancel-1')));
      await settle();
      if (go) {
        await t.tap(find.byKey(const ValueKey('refund-submit')));
        await settle();
        if (find.byType(RefundDoneScreen).evaluate().isNotEmpty) {
          await t.tap(find.byKey(const ValueKey('to-shelf')));
          await settle();
        }
      }
      return out;
    }
    Future<bool> there(String id) async => await t.runAsync(() => store.load(id)) != null;

    final b = _preview()..purchaseToken = 'tok';
    await t.runAsync(() => store.save(b));
    expect(await delete(b, go: false), isFalse);
    expect((await there('bk1'), api.refunded.length), (true, 0));
    api.refundStatus = 429; // this month's refunds are used up
    expect(await delete(b, go: true), isFalse);
    expect(await there('bk1'), isTrue);
    api.refundStatus = 200;
    expect(await delete(b, go: true), isTrue);
    expect(api.refunded.last, ('a1b2c3d4e5f60718', 'bk1', 'tok', 'user'));
    expect(await there('bk1'), isFalse);
    expect(find.text('책장'), findsOneWidget); // back on the shelf, not a replaced home

    final own = _preview(id: 'bk2', unlocked: true)..purchaseToken = 'tok2'; // confirmed: only a delete
    await t.runAsync(() => store.save(own));
    api.refunded.clear();
    expect(await delete(own, go: true), isTrue);
    expect((await there('bk2'), api.refunded.length), (false, 0));
  });

  testWidgets('gift dialog: an optional name, the size, and a cancel that sends nothing', (t) async {
    final b = _preview(unlocked: true, paid: true);
    late BuildContext ctx;
    await pump(t, Navigator(onGenerateRoute: (_) => MaterialPageRoute<void>(builder: (c) { ctx = c; return const Scaffold(body: Text('책')); })));
    unawaited(giftBook(ctx, app, b));
    for (var k = 0; k < 4; k++) {
      // the folder is read on the real clock, one await at a time: let each finish, then run what follows it
      await t.runAsync(() => Future<void>.delayed(const Duration(milliseconds: 80)));
      await t.pump();
    }
    await t.pumpAndSettle();
    expect(find.text('책 선물하기'), findsOneWidget);
    expect(find.byKey(const ValueKey('gift-name')), findsOneWidget);
    await t.enterText(find.byKey(const ValueKey('gift-name')), '민지');
    await shot(t, 'r38-gift-dialog', settle: false);
    await t.tap(find.text('취소'));
    await t.pumpAndSettle();
    expect(find.text('책 선물하기'), findsNothing);
  });

  testWidgets('PageSheet: a gifted book greys swap with the reason; a saved book keeps swap and closes only the rewrite', (t) async {
    await pump(t, PageSheet(heading: '2쪽', when: '', samePlace: 3, rewrites: 0, limitedWhy: '선물받은 책은 사진을 바꿀 수 없어요.', rewriteClosed: true, onSwapPhoto: no, onRewrite: no));
    expect(find.textContaining(kw('선물받은 책은 사진을 바꿀 수 없어요. 크기·위치는 [다듬기]에서')), findsOneWidget);
    var swapped = 0, rewrote = 0;
    await pump(t, PageSheet(heading: '2쪽', when: '', samePlace: 3, rewrites: 0, rewriteClosed: true, onSwapPhoto: () => swapped++, onRewrite: () => rewrote++));
    await t.tap(find.text('사진 바꾸기'));
    await t.tap(find.text('글 다시 쓰기'), warnIfMissed: false);
    expect((swapped, rewrote), (1, 0));
  });
}

class _NoSrc implements PhoneSource {
  @override
  dynamic noSuchMethod(Invocation i) => throw UnimplementedError('${i.memberName}');
}
