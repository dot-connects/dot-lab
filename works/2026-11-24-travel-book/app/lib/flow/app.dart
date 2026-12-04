// What the screens' hosts share: settings, the book store, the pipeline and the phone source.
import 'package:material_ui/material_ui.dart';

import '../ai/gift_client.dart';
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
  bool limited = false; // photo access "일부만 허용"
  final making = <String>{}; // books whose AI layout job this process is waiting for (never twice)
  final writes = <String, Future<AiState>>{}; // a book being made from the making screen; outlives that screen
  final started = <String, DateTime>{}; // when each write began: the making screen's clock survives leaving it
  final stages = <String, ValueNotifier<(WriteStage, int, int)?>>{}; // where each of those is (the making screen shows it)
  final shelfChanged = ValueNotifier(0); // bumped when a book finishes away from its screen: the shelf reloads
  PickRun? picking; // a picking still running after its screen was left: the shelf shows it, a tap goes back to it
  App({required this.prefs, required this.store, required this.pipe, required this.src});
  late GiftClient gifts = GiftClient(url: pipe.ai.url, token: pipe.ai.token); // 선물 코드 (same Worker and token)
  String get booksDir => store.root.path;

  /// The month's AI money ceiling is reached: the shelf's 새 책 is off ("서비스 점검 중입니다") until it clears.
  final capHit = ValueNotifier(false);
  DateTime? _capChecked;

  /// Asks the Worker (GET /usage) at most every 5 minutes; an unreachable Worker changes nothing.
  Future<void> checkCap({bool force = false}) async {
    final at = _capChecked;
    if (!force && at != null && DateTime.now().difference(at) < const Duration(minutes: 5)) return;
    _capChecked = DateTime.now();
    final c = await pipe.ai.capHit();
    if (c != null) capHit.value = c;
  }

  /// The payment hook: charged when the picking starts (a free book passes with nothing). Play Billing goes here.
  Future<bool> chargeForBook({required bool free}) async {
    // TODO: Replace with Play Billing before charging users; a failed or cancelled purchase returns false.
    return true;
  }

  /// The refund hook for a book that was charged ([cancel] / the AI could not make it). Play Billing refund goes here.
  Future<void> refundPayment(Book b) async {
    // TODO: Replace with the Play Billing refund before charging users.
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
    final unlocked = await unlockBookInStore(book, store);
    if (unlocked) {
      final local = (await store.all()).where((b) => b.written && b.unlocked && !b.gifted && !b.aiLayoutPending).length;
      if (local > prefs.made) { prefs.made = local; prefs.save(); }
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
