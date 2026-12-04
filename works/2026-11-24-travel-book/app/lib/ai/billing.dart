import 'dart:async';

import 'package:in_app_purchase/in_app_purchase.dart';
import 'package:in_app_purchase_android/in_app_purchase_android.dart';
import 'package:in_app_purchase_android/billing_client_wrappers.dart' show BillingResponse;

enum BillingStatus { purchased, canceled, error, pending }

class BillingPurchase {
  final BillingStatus status;
  final String? token;
  const BillingPurchase(this.status, [this.token]);
}

/// What a purchase-stream event means to a running buy(): null = not its answer (another product, or `restored`, which
/// is an old purchase replayed by restore and goes the restore/credit way). The plugin reports a cancel or a late error
/// as one PurchaseDetails with productID '' (in_app_purchase_android), so that one ends the buy too.
BillingPurchase? buyAnswer(PurchaseDetails p) {
  if (p.productID == '') return BillingPurchase(p.status == PurchaseStatus.canceled ? BillingStatus.canceled : BillingStatus.error);
  if (p.productID != 'book_1') return null;
  final token = p.verificationData.serverVerificationData;
  return switch (p.status) {
    PurchaseStatus.restored => null,
    PurchaseStatus.purchased => BillingPurchase(BillingStatus.purchased, token.isEmpty ? null : token),
    PurchaseStatus.pending => const BillingPurchase(BillingStatus.pending),
    PurchaseStatus.canceled => const BillingPurchase(BillingStatus.canceled),
    PurchaseStatus.error => const BillingPurchase(BillingStatus.error),
  };
}

abstract class Billing {
  Stream<BillingPurchase> get purchases;
  Future<BillingPurchase> buy();
  Future<void> consume(String token);
  Future<void> restore();
}

class PlayBilling implements Billing {
  InAppPurchase get _store => InAppPurchase.instance; // on first use: building an App (tests) never connects to Play
  final _details = <String, PurchaseDetails>{};

  BillingPurchase _event(PurchaseDetails p) {
    final token = p.verificationData.serverVerificationData;
    if (token.isNotEmpty) _details[token] = p;
    return BillingPurchase(switch (p.status) {
      PurchaseStatus.purchased || PurchaseStatus.restored => BillingStatus.purchased,
      PurchaseStatus.canceled => BillingStatus.canceled,
      PurchaseStatus.pending => BillingStatus.pending,
      PurchaseStatus.error => BillingStatus.error,
    }, token.isEmpty ? null : token);
  }

  @override
  Stream<BillingPurchase> get purchases => _store.purchaseStream.expand((ps) => ps.where((p) => p.productID == 'book_1').map(_event));

  @override
  Future<BillingPurchase> buy() async {
    if (!await _store.isAvailable()) return const BillingPurchase(BillingStatus.error);
    final found = await _store.queryProductDetails({'book_1'});
    if (found.error != null || found.productDetails.isEmpty) return const BillingPurchase(BillingStatus.error);
    final answer = Completer<BillingPurchase>();
    final sub = _store.purchaseStream.listen((ps) {
      for (final p in ps) {
        final a = buyAnswer(p);
        if (a == null || answer.isCompleted) continue;
        if (a.token != null) _details[a.token!] = p;
        answer.complete(a);
      }
    });
    try {
      final started = await _store.buyConsumable(purchaseParam: PurchaseParam(productDetails: found.productDetails.first), autoConsume: false);
      if (!started && !answer.isCompleted) answer.complete(const BillingPurchase(BillingStatus.error));
      // no answer in 3 minutes: an error here; a purchase that still lands later is credited by the restore path
      return await answer.future.timeout(const Duration(minutes: 3), onTimeout: () => const BillingPurchase(BillingStatus.error));
    } finally {
      await sub.cancel();
    }
  }

  @override
  Future<void> consume(String token) async {
    final p = _details[token];
    if (p == null) throw StateError('missing purchase');
    // consuming acknowledges on Android: no completePurchase before it
    final result = await _store.getPlatformAddition<InAppPurchaseAndroidPlatformAddition>().consumePurchase(p);
    if (result.responseCode != BillingResponse.ok) throw StateError('consume failed');
    _details.remove(token);
  }

  @override
  Future<void> restore() => _store.restorePurchases();
}
