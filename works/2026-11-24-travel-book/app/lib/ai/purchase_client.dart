import 'dart:convert';

import 'package:http/http.dart' as http;

/// verify() status for the Worker's 409 {known: true}: this phone's token was already spent (another book, or refunded).
/// The app consumes such a token so it never blocks the next buy.
const usedKnown = 410;

/// [book]: with [usedKnown], the book the token is bound to while it is still paid and unconfirmed (else null).
typedef Verified = ({int status, String? book});

abstract class PurchaseApi {
  /// The HTTP status of POST /purchase ([usedKnown] for a known 409); 503 when the Worker is unreachable.
  Future<Verified> verify(String device, String book, String token);
  /// The HTTP status of POST /purchase/refund; [reason] is "user" (refund_flow) or "auto"; 503 when unreachable.
  Future<int> refund(String device, String book, String token, String reason);
  Future<bool> confirm(String device, String book, String token);
}

class WorkerPurchaseApi implements PurchaseApi {
  final String url, appToken;
  final http.Client client;
  WorkerPurchaseApi({required this.url, required this.appToken, http.Client? client}) : client = client ?? http.Client();

  Future<http.Response> _post(String path, Map<String, String> body) => client.post(Uri.parse('$url$path'),
    headers: {'x-app-token': appToken, 'content-type': 'application/json'}, body: jsonEncode(body));

  @override
  Future<Verified> verify(String device, String book, String token) async {
    try {
      final r = await _post('/purchase', {'device': device, 'book': book, 'token': token, 'product': 'book_1'});
      if (r.statusCode == 409) {
        try {
          final j = jsonDecode(r.body) as Map;
          if (j['known'] == true) return (status: usedKnown, book: j['refundable'] == true && j['book'] is String ? j['book'] as String : null);
        } catch (_) {}
      }
      return (status: r.statusCode, book: null);
    } catch (_) { return (status: 503, book: null); }
  }

  @override
  Future<int> refund(String device, String book, String token, String reason) async {
    try { return (await _post('/purchase/refund', {'device': device, 'book': book, 'token': token, 'reason': reason})).statusCode; }
    catch (_) { return 503; }
  }

  @override
  Future<bool> confirm(String device, String book, String token) async {
    try { return (await _post('/purchase/confirm', {'device': device, 'book': book, 'token': token})).statusCode == 200; }
    catch (_) { return false; }
  }
}
