// What the screens' hosts share: settings, the book store, the pipeline and the phone source.
import 'dart:async';

import 'package:material_ui/material_ui.dart';

import '../ai/billing.dart';
import '../ai/gift_client.dart';
import '../ai/purchase_client.dart';
import '../book/phone_source.dart';
import '../book/store.dart';
import '../core/book.dart';
import '../core/prefs.dart';
import '../device/making_channel.dart' show deviceId;
import '../pipeline.dart';

class App {
  final Prefs prefs;
  final BookStore store;
  final Pipeline pipe;
  final PhoneSource src;
  final Billing billing;
  final PurchaseApi purchases;
  final Future<String?> Function() billingDeviceId;
  final Map<String, String> _charged = {};
  final Set<String> _restoring = {};
  bool _buying = false;
  StreamSubscription<BillingPurchase>? _purchaseSub;
  String? paymentMessage;
  bool limited = false; // photo access "일부만 허용"
  final making = <String>{}; // books whose AI layout job this process is waiting for (never twice)
  final writes = <String, Future<AiState>>{}; // a book being made from the making screen; outlives that screen
  final started = <String, DateTime>{}; // when each write began: the making screen's clock survives leaving it
  final stages = <String, ValueNotifier<(WriteStage, int, int)?>>{}; // where each of those is (the making screen shows it)
  final shelfChanged = ValueNotifier(0); // bumped when a book finishes away from its screen: the shelf reloads
  PickRun? picking; // a picking still running after its screen was left: the shelf shows it, a tap goes back to it
  App({required this.prefs, required this.store, required this.pipe, required this.src, Billing? billing, PurchaseApi? purchases, Future<String?> Function()? billingDeviceId})
      : billing = billing ?? PlayBilling(),
        purchases = purchases ?? WorkerPurchaseApi(url: pipe.ai.url, appToken: pipe.ai.token),
        billingDeviceId = billingDeviceId ?? deviceId;
  late GiftClient gifts = GiftClient(url: pipe.ai.url, token: pipe.ai.token); // 선물 코드 (same Worker and token)
  String get booksDir => store.root.path;

  /// The month's AI money ceiling is reached: the shelf's 새 책 is off ("서비스 점검 중입니다") until it clears.
  final capHit = ValueNotifier(false);
  DateTime? _capChecked;

  /// Asks the Worker (GET /usage) at most every 5 minutes; an unreachable Worker changes nothing. False = asked, no answer.
  Future<bool> checkCap({bool force = false}) async {
    final at = _capChecked;
    if (!force && at != null && DateTime.now().difference(at) < const Duration(minutes: 5)) return true;
    _capChecked = DateTime.now();
    final c = await pipe.ai.capHit();
    if (c != null) capHit.value = c;
    return c != null;
  }

  Future<void>? _billingStarted;

  /// Once per process (main starts it after runApp); chargeForBook waits for it, so the start-up sweep and the restore
  /// are done before a new purchase.
  Future<void> startBilling() => _billingStarted ??= _startBilling();

  Future<void> _startBilling() async {
    if (kDevFree) return;
    _purchaseSub ??= billing.purchases.listen((p) {
      if (!_buying && p.status == BillingStatus.purchased && p.token != null) unawaited(_restorePurchase(p.token!));
    });
    // charged for a book that never got saved (the app died during the picking): give that money back
    for (final entry in {...prefs.pendingCharges}.entries) {
      if (await store.load(entry.key) == null) await refundCharge(entry.key, entry.value);
      prefs.pendingCharges.remove(entry.key);
      prefs.save();
    }
    await retryRefunds();
    await retryConfirms();
    await _recoverPurchases();
    await billing.restore();
  }

  /// The app was deleted and installed again (or its data cleared): the money is on the Worker but this phone forgot it.
  /// A purchase waiting for a book is a credit again; one whose book is gone goes back
  /// (reason "lost": a small monthly count of its own, as the Worker cannot tell a lost preview from a book confirmed offline).
  Future<void> _recoverPurchases() async {
    final device = (await billingDeviceId())?.toLowerCase();
    if (device == null) return;
    var refunds = false, confirms = false;
    for (final o in await purchases.open(device)) {
      final known = prefs.creditTokens.contains(o.token) || prefs.pendingCharges.containsValue(o.token) || _charged.containsValue(o.token) ||
          prefs.pendingRefunds.any((r) => r['token'] == o.token) || prefs.pendingConfirms.any((r) => r['token'] == o.token);
      if (known) continue;
      if (o.book == 'credit') {
        prefs.creditTokens.add(o.token);
        prefs.save();
      } else if (!store.has(o.book)) {
        prefs.pendingRefunds.add({'book': o.book, 'token': o.token, 'reason': 'lost'});
        prefs.save();
        refunds = true;
      } else if ((await store.load(o.book))?.unlocked ?? false) {
        // confirmed, but the app died before that was queued: told now, or deleting the book later would refund it
        prefs.pendingConfirms.add({'book': o.book, 'token': o.token});
        prefs.save();
        confirms = true;
      }
    }
    if (refunds) await retryRefunds();
    if (confirms) await retryConfirms();
  }

  Future<void> _restorePurchase(String token) async {
    if (!_restoring.add(token)) return;
    try {
      final device = (await billingDeviceId())?.toLowerCase();
      if (device == null) return;
      final books = await store.all();
      final owned = books.where((b) => b.purchaseToken == token).firstOrNull;
      final book = owned?.id ?? prefs.pendingCharges.entries.where((e) => e.value == token).firstOrNull?.key ?? 'credit';
      final v = await purchases.verify(device, book, token), status = v.status;
      if (status != 200 && status != usedKnown) return; // usedKnown: spent or refunded already, only consume it
      // bound to a book that was never made (its 200 was lost on the way back): that money goes back
      final bound = v.book;
      if (status == usedKnown && bound != null && bound != 'credit' && await store.load(bound) == null) await refundCharge(bound, token);
      if (status == 200 && book == 'credit' && !prefs.creditTokens.contains(token)) {
        prefs.creditTokens.add(token);
        prefs.save();
      }
      try { await billing.consume(token); } catch (e) { debugPrint('purchase consume failed: $e'); }
    } finally { _restoring.remove(token); }
  }

  String? chargedToken(String book) => _charged[book];
  void clearCharge(String book) {
    _charged.remove(book);
    prefs.pendingCharges.remove(book);
    prefs.save();
  }

  /// Kept before the Worker is asked: if the app dies from here on and the book is never saved, the next start refunds it.
  void _holdCharge(String book, String token) {
    prefs.pendingCharges[book] = token;
    prefs.save();
  }

  static const _notConfirmed = '결제는 됐어요. 연결되면 다시 시작해 주세요';

  Future<bool> chargeForBook({required bool free, String? book}) async {
    paymentMessage = null;
    if (free || kDevFree) return true;
    if (book == null) return false;
    try { await startBilling(); } catch (e) { debugPrint('billing start failed: $e'); }
    final device = (await billingDeviceId())?.toLowerCase();
    if (device == null) return false;
    // the day's or month's room, asked right before the money moves; a Worker that does not answer could not make the book either
    if (!await checkCap(force: true) && pipe.ai.configured) {
      paymentMessage = '지금은 연결이 안 돼요. 결제하지 않았어요. 잠시 뒤에 다시 해 주세요';
      return false;
    }
    if (capHit.value) {
      paymentMessage = '지금은 새 책을 만들 수 없어요. 결제하지 않았어요. 나중에 다시 해 주세요';
      return false;
    }
    // N1: an automatic refund still waiting (offline or the month's cap) blocks a new paid start, so failures can't pile up charges
    if (prefs.pendingRefunds.any((r) => (r['reason'] ?? 'auto') == 'auto')) {
      await retryRefunds();
      if (prefs.pendingRefunds.any((r) => (r['reason'] ?? 'auto') == 'auto')) {
        paymentMessage = '지난 결제를 환불하는 중이에요. 잠시 뒤에 다시 해 주세요';
        return false;
      }
    }
    while (prefs.creditTokens.isNotEmpty) {
      final token = prefs.creditTokens.first;
      _holdCharge(book, token);
      final status = (await purchases.verify(device, book, token)).status;
      if (status == 200) {
        prefs.creditTokens.remove(token);
        prefs.save();
        _charged[book] = token;
        return true;
      }
      if (status != 402 && status != 409 && status != usedKnown) {
        // not known whether the Worker moved it to this book: the credit stays, and pendingCharges lets the next start
        // refund it if it was moved
        paymentMessage = _notConfirmed;
        return false;
      }
      // the Worker refuses this credit for good: drop it and go on (next credit, or a new purchase)
      prefs.creditTokens.remove(token);
      prefs.pendingCharges.remove(book);
      prefs.save();
    }
    _buying = true;
    var restore = false;
    try {
      final p = await billing.buy();
      if (p.status == BillingStatus.pending) {
        paymentMessage = '결제가 끝나면 다시 시작해 주세요';
        return false;
      }
      if (p.status != BillingStatus.purchased || p.token == null) return false;
      final token = p.token!;
      _holdCharge(book, token);
      final status = (await purchases.verify(device, book, token)).status;
      if (status == 200) {
        _charged[book] = token;
        try { await billing.consume(token); } catch (e) { debugPrint('purchase consume failed: $e'); }
        return true;
      }
      prefs.pendingCharges.remove(book);
      prefs.save();
      if (status == usedKnown) {
        try { await billing.consume(token); } catch (e) { debugPrint('purchase consume failed: $e'); }
      } else if (status != 402 && status != 409) {
        // charged but not confirmed (503, 429, any other answer): left unconsumed, the restore below makes it a credit
        // (or, if a 200 was lost on the way back, refunds this unmade book: see _restorePurchase)
        paymentMessage = _notConfirmed;
        restore = true;
      }
      return false;
    } catch (e) {
      debugPrint('purchase failed: $e');
      return false;
    } finally {
      _buying = false;
      if (restore) unawaited(billing.restore().catchError((Object e) { debugPrint('billing restore failed: $e'); }));
    }
  }

  /// An automatic refund (pick failure, AI ceiling, a book never saved).
  Future<void> refundPayment(Book b) async {
    if (b.purchaseToken == null || kDevFree) return;
    await refundCharge(b.id, b.purchaseToken!);
  }

  Future<void> refundCharge(String book, String token) async {
    if (!prefs.pendingRefunds.any((r) => r['book'] == book && r['token'] == token)) {
      prefs.pendingRefunds.add({'book': book, 'token': token, 'reason': 'auto'});
      prefs.save();
    }
    await retryRefunds();
  }

  /// A user refund waits for the Worker: the book stays, locked, until it goes through (then it is deleted).
  bool refundPending(String book) => refunding.contains(book) || prefs.pendingRefunds.any((r) => r['book'] == book && r['deleteAfter'] == 'true');

  /// Books whose refund was just asked for (refund_flow): no confirming and no new AI work until it is answered.
  final refunding = <String>{};

  /// 취소하고 환불받기 (refund_flow): 200 refunded, 429 this month's refunds are used up, 409 refused (nothing changes);
  /// any other answer = queued (the book stays until retryRefunds gets a 200, then it is deleted).
  Future<int> refundByUser(Book b) async {
    final token = b.purchaseToken;
    if (token == null || kDevFree) return 200;
    final device = (await billingDeviceId())?.toLowerCase();
    final status = device == null ? 503 : await purchases.refund(device, b.id, token, 'user');
    if (status == 200 || status == 429 || status == 409) return status;
    if (!prefs.pendingRefunds.any((r) => r['book'] == b.id && r['token'] == token)) {
      prefs.pendingRefunds.add({'book': b.id, 'token': token, 'reason': 'user', 'deleteAfter': 'true'});
      prefs.save();
    }
    return status;
  }

  Future<void> retryRefunds() async {
    if (kDevFree || prefs.pendingRefunds.isEmpty) return;
    final device = (await billingDeviceId())?.toLowerCase();
    if (device == null) return;
    for (final item in [...prefs.pendingRefunds]) {
      final status = await purchases.refund(device, item['book']!, item['token']!, item['reason'] ?? 'auto');
      final user = item['deleteAfter'] == 'true';
      // 409: nothing of this phone's to refund under that book (never recorded, or confirmed): it never will be.
      // 429 on a user refund: the month's refunds are used up; the book is kept and its next open says so
      if (status == 200 || status == 409 || user && status == 429) {
        prefs.pendingRefunds.remove(item);
        if (user && status == 429) prefs.refundLimited.add(item['book']!);
        prefs.save();
        if (user && status == 200) await store.delete(item['book']!);
        if (user) shelfChanged.value++;
      } else { debugPrint('purchase refund pending: ${item['book']} ($status)'); }
    }
  }

  /// [결제 확정] told to the Worker (the purchase can no longer be refunded); best effort, retried at start.
  Future<void> retryConfirms() async {
    if (kDevFree || prefs.pendingConfirms.isEmpty) return;
    final device = (await billingDeviceId())?.toLowerCase();
    if (device == null) return;
    for (final item in [...prefs.pendingConfirms]) {
      if (await purchases.confirm(device, item['book']!, item['token']!)) {
        prefs.pendingConfirms.remove(item);
        prefs.save();
      }
    }
  }

  /// The AI stopped because the month ceiling is reached while a book was being made: an unconfirmed book is taken back
  /// (its payment refunded) instead of being kept as a phone-made book; a confirmed book is left as it is.
  Future<void> capStop(Book b) async {
    capHit.value = true;
    if (b.unlocked || b.gifted) return;
    await refundPayment(b);
    await store.delete(b.id);
    shelfChanged.value++;
  }

  /// Refunded books of this phone this month, null when unknown (no device id, no Worker).
  Future<({int refunds, int limit})?> refundsUsed() async {
    final id = kDevFree ? null : (await deviceId())?.toLowerCase();
    return id == null ? null : pipe.ai.refunds(id);
  }

  Future<bool> unlockBook(Book book) async {
    if (book.unlocked) return true;
    if (refundPending(book.id)) return false; // its refund is on the way
    final unlocked = await unlockBookInStore(book, store);
    if (unlocked) {
      final local = (await store.all()).where((b) => b.written && b.unlocked && !b.gifted && !b.aiLayoutPending).length;
      if (local > prefs.made) { prefs.made = local; prefs.save(); }
      final token = book.purchaseToken;
      if (token != null && !kDevFree) {
        prefs.pendingConfirms.add({'book': book.id, 'token': token});
        prefs.save();
        unawaited(retryConfirms().catchError((Object e) { debugPrint('purchase confirm failed: $e'); })); // never blocks the unlock
      }
      shelfChanged.value++;
    }
    return unlocked;
  }
}

Future<bool> unlockBookInStore(Book book, BookStore store) async {
    if (book.unlocked) return true;
    if (!book.written || book.aiLayoutPending) return false;
    // TODO: Replace this immediate unlock with Play Billing before charging users.
    book.unlocked = true;
    book.editOnce = true; // the full 다듬기 that follows the confirmation, once
    // receiving the book keeps its current picks and pages: a pick or page swap still waiting is dropped
    book
      ..aiPickPending = false
      ..pickJob = null
      ..pickSentIds = const []
      ..aiPicksReady = null
      ..pendingAttempts = 0
      ..nextPendingAt = null;
    await store.save(book);
    return true;
}

/// One /pick in flight. It outlives the picking screen ([나가 있기]); [screen] is that screen's widget, pushed again
/// when the shelf's "사진 고르는 중" is tapped, and it attaches to this same run (no second pick, no second charge).
class PickRun {
  final Widget screen;
  final DateTime from, to; // the trip's dates, for the shelf
  final started = DateTime.now();
  final progress = ValueNotifier<PickProgress?>(null);
  late final Future<PickResult> result;
  bool left = false; // [나가 있기]: tell them when it is done
  PickRun(this.screen, {required this.from, required this.to});
}

/// Runs [work] behind a spinner (the trip scan, a rewrite); the page under it stays as it was. [label] says what it is
/// doing on a small card under the spinner.
Future<T> busy<T>(BuildContext context, Future<T> Function() work, {String? label}) async {
  final nav = Navigator.of(context);
  final route = PageRouteBuilder<void>(
    opaque: false,
    barrierDismissible: false,
    transitionDuration: const Duration(milliseconds: 150),
    // no back out of the spinner: its pop in finally would then close the page under it instead
    pageBuilder: (_, _, _) => PopScope(canPop: false, child: ColoredBox(
      color: const Color(0x331E160E),
      child: Center(
        child: label == null
            ? const CircularProgressIndicator()
            : Container(
                padding: const EdgeInsets.fromLTRB(22, 20, 22, 18),
                decoration: BoxDecoration(color: const Color(0xFFF4EFE7), borderRadius: BorderRadius.circular(18)),
                child: Column(mainAxisSize: MainAxisSize.min, children: [
                  const SizedBox(width: 26, height: 26, child: CircularProgressIndicator(strokeWidth: 2.4, color: Color(0xFF2B2621))),
                  const SizedBox(height: 12),
                  Text(label, textAlign: TextAlign.center, style: const TextStyle(fontSize: 13.5, color: Color(0xFF2B2621), height: 1.45, decoration: TextDecoration.none)),
                ]),
              ),
      ),
    )),
  );
  nav.push(route);
  try {
    return await work();
  } finally {
    // its own route only: a screen pushed over the spinner meanwhile (a notification tap) must stay
    if (route.isActive) nav.removeRoute(route);
  }
}

void toast(BuildContext context, String s) => ScaffoldMessenger.of(context)
  ..hideCurrentSnackBar()
  ..showSnackBar(SnackBar(content: Text(s)));
