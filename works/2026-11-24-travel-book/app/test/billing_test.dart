import 'dart:async';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:in_app_purchase/in_app_purchase.dart';
import 'package:tripbook/ai/billing.dart';
import 'package:tripbook/ai/client.dart';
import 'package:tripbook/ai/purchase_client.dart';
import 'package:tripbook/book/phone_source.dart';
import 'package:tripbook/book/store.dart';
import 'package:tripbook/core/book.dart';
import 'package:tripbook/core/models.dart';
import 'package:tripbook/core/prefs.dart';
import 'package:tripbook/core/tbook.dart' show giftJson;
import 'package:tripbook/flow/app.dart';
import 'package:tripbook/pipeline.dart';

class FakeBilling implements Billing {
  final events = StreamController<BillingPurchase>.broadcast();
  BillingPurchase next = const BillingPurchase(BillingStatus.purchased, 'play.token');
  final consumed = <String>[];
  int buys = 0, restores = 0;
  @override
  Stream<BillingPurchase> get purchases => events.stream;
  @override
  Future<BillingPurchase> buy() async { buys++; return next; }
  @override
  Future<void> consume(String token) async { consumed.add(token); }
  @override
  Future<void> restore() async { restores++; }
}

class FakeApi implements PurchaseApi {
  int status = 200, refundStatus = 200;
  bool confirmOk = true;
  final statuses = <String, int>{}; // per token, over [status]
  final bound = <String, String>{}; // token -> the book a known-409 names (refundable)
  final verified = <(String, String, String)>[];
  final refunded = <(String, String, String, String)>[];
  final confirmed = <(String, String)>[];
  void Function()? onVerify;
  @override
  Future<Verified> verify(String device, String book, String token) async {
    onVerify?.call();
    verified.add((device, book, token));
    final s = statuses[token] ?? status;
    return (status: s, book: s == usedKnown ? bound[token] : null);
  }
  @override
  Future<int> refund(String device, String book, String token, String reason) async { refunded.add((device, book, token, reason)); return refundStatus; }
  @override
  Future<bool> confirm(String device, String book, String token) async { confirmed.add((book, token)); return confirmOk; }
  List<({String book, String token})> openRows = [];
  @override
  Future<List<({String book, String token})>> open(String device) async => openRows;
}

class FakeSource implements PhoneSource {
  @override
  dynamic noSuchMethod(Invocation invocation) => throw UnimplementedError();
}

class _PerBook implements PurchaseApi {
  final FakeApi inner;
  final Map<String, int> answers;
  _PerBook(this.inner, this.answers);
  @override
  Future<Verified> verify(String device, String book, String token) => inner.verify(device, book, token);
  @override
  Future<int> refund(String device, String book, String token, String reason) async {
    await inner.refund(device, book, token, reason);
    return answers[book] ?? 200;
  }
  @override
  Future<bool> confirm(String device, String book, String token) => inner.confirm(device, book, token);
  @override
  Future<List<({String book, String token})>> open(String device) => inner.open(device);
}

PurchaseDetails _details(String product, PurchaseStatus status, [String token = '']) => PurchaseDetails(
      purchaseID: '',
      productID: product,
      status: status,
      transactionDate: null,
      verificationData: PurchaseVerificationData(localVerificationData: '', serverVerificationData: token, source: 'google_play'),
    );

Book _book(String id, {String? token}) =>
    Book(id: id, from: DateTime(2026), to: DateTime(2026), opts: BookOptions(), theme: 'a', pool: [], picks: [], purchaseToken: token, paid: token != null);

void main() {
  late Directory dir;
  late App app;
  late FakeBilling billing;
  late FakeApi api;
  var usage = ''; // GET /usage

  setUp(() {
    usage = '{"capHit":false}';
    dir = Directory.systemTemp.createTempSync('billing-test-');
    billing = FakeBilling();
    api = FakeApi();
    final store = BookStore(Directory('${dir.path}/books'));
    final src = FakeSource();
    app = App(prefs: Prefs.load(dir), store: store, src: src,
      pipe: Pipeline(src: src, ai: AiClient(url: 'https://worker', token: 'app', client: MockClient((_) async => http.Response(usage, 200))), store: store, layoutsJson: (_) async => '[]'),
      billing: billing, purchases: api, billingDeviceId: () async => 'a1b2c3d4e5f60718');
  });
  tearDown(() async { await billing.events.close(); dir.deleteSync(recursive: true); });

  test('C1: the buy answer is the first book_1 event or the plugin\'s empty-product cancel/error; restored is not one', () {
    // in_app_purchase_android reports a cancelled buy as one PurchaseDetails with productID ''
    expect(buyAnswer(_details('', PurchaseStatus.canceled))?.status, BillingStatus.canceled);
    expect(buyAnswer(_details('', PurchaseStatus.error))?.status, BillingStatus.error);
    expect(buyAnswer(_details('', PurchaseStatus.purchased))?.status, BillingStatus.error); // ok with no purchase
    final bought = buyAnswer(_details('book_1', PurchaseStatus.purchased, 'tok'))!;
    expect((bought.status, bought.token), (BillingStatus.purchased, 'tok'));
    expect(buyAnswer(_details('book_1', PurchaseStatus.pending, 'tok'))?.status, BillingStatus.pending);
    expect(buyAnswer(_details('book_1', PurchaseStatus.canceled))?.status, BillingStatus.canceled);
    expect(buyAnswer(_details('book_1', PurchaseStatus.error))?.status, BillingStatus.error);
    expect(buyAnswer(_details('book_1', PurchaseStatus.restored, 'old')), isNull);
    expect(buyAnswer(_details('other', PurchaseStatus.purchased, 'tok')), isNull);
  });

  test('installed again: the Worker\'s open purchases become a credit, or go back when their book is gone', () async {
    final kept = Book(id: 'kept', from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), opts: BookOptions(), theme: 'a', pool: [], picks: [], purchaseToken: 't.kept');
    await app.store.save(kept);
    await app.store.save(Book(id: 'open', from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), opts: BookOptions(), theme: 'a', pool: [], picks: [], purchaseToken: 't.open', unlocked: true));
    app.prefs.pendingConfirms.add({'book': 'told', 'token': 't.told'}); // confirmed on the phone, the Worker does not know yet
    api.confirmOk = false;
    api.openRows = [(book: 'credit', token: 't.credit'), (book: 'gone', token: 't.gone'), (book: 'kept', token: 't.kept'), (book: 'told', token: 't.told'), (book: 'open', token: 't.open')];
    await app.startBilling();
    expect(app.prefs.creditTokens, ['t.credit']);
    expect(api.refunded, [('a1b2c3d4e5f60718', 'gone', 't.gone', 'lost')]); // not one of the person's own monthly refunds
    expect(api.confirmed.contains(('open', 't.open')), isTrue); // unlocked here, the Worker had not heard
    expect(api.confirmed.contains(('kept', 't.kept')), isFalse);
  });

  test('free skips billing; paid verifies, consumes and persists its book token', () async {
    expect(await app.chargeForBook(free: true), true);
    expect(billing.buys, 0);
    expect(await app.chargeForBook(free: false, book: 'bookA'), true);
    expect(api.verified.single.$2, 'bookA');
    expect(billing.consumed, ['play.token']);
    final b = _book('bookA', token: app.chargedToken('bookA'));
    await app.store.save(b);
    expect((await app.store.load('bookA'))!.purchaseToken, 'play.token');
    expect(giftJson(b).containsKey('purchaseToken'), false);
  });

  test('no payment starts when the Worker does not answer', () async {
    usage = 'bad gateway';
    expect(await app.chargeForBook(free: false, book: 'bookA'), false);
    expect((billing.buys, api.verified.length), (0, 0));
    expect(app.paymentMessage, contains('결제하지 않았어요'));
    usage = '{"capHit":false}';
    expect(await app.chargeForBook(free: false, book: 'bookA'), true);
    expect(billing.buys, 1);
  });

  test('no room for a new book: refused before Play asks for money', () async {
    usage = '{"capHit":true}';
    expect(await app.chargeForBook(free: false, book: 'bookA'), false);
    expect(billing.buys, 0);
    expect(app.paymentMessage, contains('결제하지 않았어요'));
    usage = '{"capHit":false}'; // the next day
    expect(await app.chargeForBook(free: false, book: 'bookA'), true);
  });

  test('cancel, pending and unpaid do not consume', () async {
    billing.next = const BillingPurchase(BillingStatus.canceled);
    expect(await app.chargeForBook(free: false, book: 'a'), false);
    billing.next = const BillingPurchase(BillingStatus.pending);
    expect(await app.chargeForBook(free: false, book: 'b'), false);
    expect(app.paymentMessage, '결제가 끝나면 다시 시작해 주세요');
    billing.next = const BillingPurchase(BillingStatus.purchased, 'unpaid');
    api.status = 402;
    expect(await app.chargeForBook(free: false, book: 'c'), false);
    expect(billing.consumed, isEmpty);
    expect(app.prefs.pendingCharges, isEmpty);
  });

  test('verify outage leaves purchase unconsumed; stream later credits it once', () async {
    await app.startBilling();
    api.status = 503;
    expect(await app.chargeForBook(free: false, book: 'a'), false);
    expect(app.paymentMessage, '결제는 됐어요. 연결되면 다시 시작해 주세요');
    expect(billing.consumed, isEmpty);
    api.status = 200;
    billing.events.add(const BillingPurchase(BillingStatus.purchased, 'play.token'));
    await Future<void>.delayed(const Duration(milliseconds: 50));
    expect(app.prefs.credits, 1);
    expect(Prefs.load(dir).credits, 1);
    expect(billing.consumed, ['play.token']);
    billing.events.add(const BillingPurchase(BillingStatus.purchased, 'play.token'));
    await Future<void>.delayed(const Duration(milliseconds: 50));
    expect(app.prefs.credits, 1);
  });

  test('H3: any answer but 200/402/409 is "charged, not confirmed": message, not consumed, restore asked', () async {
    await app.startBilling();
    for (final s in [429, 500, 401]) {
      api.status = s;
      final restores = billing.restores;
      expect(await app.chargeForBook(free: false, book: 'b$s'), false);
      expect(app.paymentMessage, '결제는 됐어요. 연결되면 다시 시작해 주세요');
      await Future<void>.delayed(Duration.zero);
      expect(billing.restores, restores + 1);
      expect(app.prefs.pendingCharges, isEmpty, reason: 'the restore makes it a credit, no refund of an unmade book');
    }
    api.status = 409;
    final restores = billing.restores;
    expect(await app.chargeForBook(free: false, book: 'c'), false);
    expect(app.paymentMessage, isNull);
    await Future<void>.delayed(Duration.zero);
    expect(billing.restores, restores);
    expect(billing.consumed, isEmpty);
  });

  test('H1: the charge is kept in prefs before the Worker is asked (credit and buy); the next start refunds an unsaved book', () async {
    final seen = <Map<String, String>>[];
    api.onVerify = () => seen.add({...Prefs.load(dir).pendingCharges});
    app.prefs.creditTokens.add('credit.token');
    app.prefs.save();
    expect(await app.chargeForBook(free: false, book: 'bookA'), true);
    expect(await app.chargeForBook(free: false, book: 'bookB'), true);
    expect(seen, [{'bookA': 'credit.token'}, {'bookA': 'credit.token', 'bookB': 'play.token'}]);
    // the app died during bookA's picking (never saved); bookB was saved
    await app.store.save(_book('bookB', token: 'play.token'));
    final next = App(prefs: Prefs.load(dir), store: app.store, src: app.src, pipe: app.pipe,
        billing: FakeBilling(), purchases: api, billingDeviceId: () async => 'a1b2c3d4e5f60718');
    await next.startBilling();
    expect(api.refunded.map((r) => (r.$2, r.$3, r.$4)), [('bookA', 'credit.token', 'auto')]);
    expect(next.prefs.pendingCharges, isEmpty);
    expect(next.prefs.pendingRefunds, isEmpty);
  });

  test('H1: a credit the Worker refuses (402/409/known) is dropped and a new purchase is made', () async {
    app.prefs.creditTokens.addAll(['bad.token', 'spent.token']);
    app.prefs.save();
    api.statuses['bad.token'] = 402;
    api.statuses['spent.token'] = usedKnown;
    expect(await app.chargeForBook(free: false, book: 'bookA'), true);
    expect(billing.buys, 1);
    expect(app.chargedToken('bookA'), 'play.token');
    expect(app.prefs.creditTokens, isEmpty);
    expect(app.prefs.pendingCharges, {'bookA': 'play.token'});
    // a credit whose answer is unknown (503) stays a credit
    app.prefs.creditTokens.add('kept.token');
    api.statuses['kept.token'] = 503;
    expect(await app.chargeForBook(free: false, book: 'bookB'), false);
    expect(app.prefs.creditTokens, ['kept.token']);
    expect(billing.buys, 1);
  });

  test('H4: a token the Worker knows as spent (409 known) is consumed on restore, not credited', () async {
    await app.startBilling();
    api.status = usedKnown;
    billing.events.add(const BillingPurchase(BillingStatus.purchased, 'old.token'));
    await Future<void>.delayed(const Duration(milliseconds: 50));
    expect(billing.consumed, ['old.token']);
    expect(app.prefs.credits, 0);
    api.status = 409; // another phone's: left alone
    billing.events.add(const BillingPurchase(BillingStatus.purchased, 'other.token'));
    await Future<void>.delayed(const Duration(milliseconds: 50));
    expect(billing.consumed, ['old.token']);
  });

  test('M7: billing starts once and a purchase waits for it', () async {
    final first = app.startBilling();
    expect(identical(first, app.startBilling()), isTrue);
    await first;
    expect(billing.restores, 1);
    expect(await app.chargeForBook(free: false, book: 'bookA'), true);
    expect(billing.restores, 1);
    final fresh = App(prefs: app.prefs, store: app.store, src: app.src, pipe: app.pipe,
        billing: billing, purchases: api, billingDeviceId: () async => 'a1b2c3d4e5f60718');
    expect(await fresh.chargeForBook(free: false, book: 'bookB'), true);
    expect(billing.restores, 2, reason: 'chargeForBook ran the start-up (sweep, restore) first');
  });

  test('N1: a waiting automatic refund blocks a new paid start until it goes through', () async {
    api.refundStatus = 429;
    await app.refundCharge('bookA', 'a.token');
    expect(await app.chargeForBook(free: false, book: 'bookB'), isFalse);
    expect(app.paymentMessage, contains('환불하는 중'));
    expect(billing.buys, 0);
    api.refundStatus = 200;
    expect(await app.chargeForBook(free: false, book: 'bookB'), isTrue);
    expect(app.prefs.pendingRefunds, isEmpty);
  });

  test('H2: automatic refunds say auto and retry; a 409 is dropped for good', () async {
    final b = _book('bookA', token: 'credit.token');
    api.refundStatus = 503;
    await app.refundPayment(b);
    expect(app.prefs.pendingRefunds, [{'book': 'bookA', 'token': 'credit.token', 'reason': 'auto'}]);
    api.refundStatus = 429; // the month's automatic cap: kept for later
    await app.retryRefunds();
    expect(app.prefs.pendingRefunds, hasLength(1));
    api.refundStatus = 200;
    await app.retryRefunds();
    expect(app.prefs.pendingRefunds, isEmpty);
    expect(api.refunded.map((r) => r.$4).toSet(), {'auto'});
    await app.refundCharge('bookZ', 'z.token');
    api.refundStatus = 409;
    await app.refundCharge('bookY', 'y.token');
    expect(app.prefs.pendingRefunds, isEmpty);
  });

  test('H2: a user refund says user; 429 and 409 queue nothing; offline is queued as user', () async {
    final b = _book('bookA', token: 'tok');
    expect(await app.refundByUser(b), 200);
    expect(api.refunded.single.$4, 'user');
    api.refundStatus = 429;
    expect(await app.refundByUser(b), 429);
    api.refundStatus = 409;
    expect(await app.refundByUser(b), 409);
    expect(app.prefs.pendingRefunds, isEmpty);
    api.refundStatus = 503;
    expect(await app.refundByUser(b), 503);
    expect(app.prefs.pendingRefunds, [{'book': 'bookA', 'token': 'tok', 'reason': 'user', 'deleteAfter': 'true'}]);
    api.refundStatus = 200;
    await app.retryRefunds();
    expect(api.refunded.last.$4, 'user');
    expect(app.prefs.pendingRefunds, isEmpty);
    expect(await app.refundByUser(_book('free')), 200); // a free book: nothing to refund
    expect(api.refunded, hasLength(5));
  });

  test('lost 200: a known-409 bound to a book never made queues an auto refund, then consumes; a made book is left', () async {
    await app.startBilling();
    api.status = usedKnown;
    api.bound['lost.token'] = 'bookGone';
    api.bound['kept.token'] = 'bookKept';
    await app.store.save(_book('bookKept', token: 'kept.token'));
    billing.events.add(const BillingPurchase(BillingStatus.purchased, 'lost.token'));
    billing.events.add(const BillingPurchase(BillingStatus.purchased, 'kept.token'));
    billing.events.add(const BillingPurchase(BillingStatus.purchased, 'spent.token')); // known, not refundable: no book
    for (var i = 0; i < 200 && billing.consumed.length < 3; i++) { await Future<void>.delayed(const Duration(milliseconds: 10)); } // file IO under load
    expect(api.refunded.map((r) => (r.$2, r.$3, r.$4)), [('bookGone', 'lost.token', 'auto')]);
    expect(billing.consumed.toSet(), {'lost.token', 'kept.token', 'spent.token'});
    expect(app.prefs.credits, 0);
  });

  test('offline user refund keeps the book (locked, pending) until a 200 deletes it; 429 keeps it and tells once; 409 keeps it', () async {
    Future<Book> saved(String id) async {
      final b = _book(id, token: '$id.tok')..stage = 'written'..unlocked = false;
      await app.store.save(b);
      return b;
    }
    final a = await saved('bookA'), l = await saved('bookL'), r = await saved('bookR');
    api.refundStatus = 503;
    for (final b in [a, l, r]) {
      expect(await app.refundByUser(b), 503);
    }
    expect([a, l, r].every((b) => app.refundPending(b.id)), isTrue);
    expect(await app.unlockBook(a), isFalse, reason: 'no confirming while its refund is on the way');
    expect(await app.store.load('bookA'), isNotNull);
    await app.retryRefunds(); // still offline: nothing changes
    expect(app.prefs.pendingRefunds, hasLength(3));
    final next = FakeApi()..refundStatus = 200;
    // per book answers: A goes through, L hits the month's limit, R is refused
    final perBook = {'bookA': 200, 'bookL': 429, 'bookR': 409};
    final routed = App(prefs: app.prefs, store: app.store, src: app.src, pipe: app.pipe, billing: billing,
        purchases: _PerBook(next, perBook), billingDeviceId: () async => 'a1b2c3d4e5f60718');
    await routed.retryRefunds();
    expect(app.prefs.pendingRefunds, isEmpty);
    expect(await app.store.load('bookA'), isNull);
    expect(await app.store.load('bookL'), isNotNull);
    expect(await app.store.load('bookR'), isNotNull);
    expect(app.prefs.refundLimited, ['bookL']);
    expect(Prefs.load(dir).refundLimited, ['bookL']);
    expect(routed.refundPending('bookL'), isFalse);
    expect(await routed.unlockBook(l), isTrue, reason: 'kept, and can be confirmed again');
    expect(routed.shelfChanged.value, greaterThan(0));
  });

  test('M6: confirming a paid book tells the Worker; offline it is kept and retried at start; the unlock never waits', () async {
    api.confirmOk = false;
    final paid = _book('bookA', token: 'tok')..stage = 'written';
    final free = _book('bookB')..stage = 'written';
    await app.store.save(paid);
    await app.store.save(free);
    expect(await app.unlockBook(paid), isTrue);
    expect(await app.unlockBook(free), isTrue);
    await Future<void>.delayed(const Duration(milliseconds: 20));
    expect(api.confirmed, [('bookA', 'tok')]);
    expect(Prefs.load(dir).pendingConfirms, [{'book': 'bookA', 'token': 'tok'}]);
    api.confirmOk = true;
    await app.startBilling();
    expect(app.prefs.pendingConfirms, isEmpty);
    expect(api.confirmed, [('bookA', 'tok'), ('bookA', 'tok')]);
  });
}
