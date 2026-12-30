// Worker client: /pick, /write, /rewrite. The response is a stream of keep-alive spaces then one JSON object;
// errors after the stream started arrive in the body ({error: "model" | "upstream" | "off"}), so the body decides.
// The token and URL come from --dart-define-from-file=secrets.json (never in source).
import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:http/http.dart' as http;

const _url = String.fromEnvironment('WORKER_URL');
const _token = String.fromEnvironment('APP_TOKEN');

/// ok = the answer map; off = month/day limit or AI switched off; failed = anything else (offline, model error).
sealed class AiResult {
  const AiResult();
}

class AiOk extends AiResult {
  final Map<String, dynamic> body;
  const AiOk(this.body);
}

class AiOff extends AiResult {
  const AiOff();
}

class AiFailed extends AiResult {
  final String why;
  final bool terminal;
  final bool notSent;
  const AiFailed(this.why, {this.terminal = false, this.notSent = false});
}

class AiImage {
  final String id;
  final List<int> jpeg; // 512 px long side
  final int? atMs; // video scene time
  const AiImage(this.id, this.jpeg, {this.atMs});
  Map<String, dynamic> toJson() => {'id': id, 'b64': base64Encode(jpeg), if (atMs != null) 'atMs': atMs};
}

class AiShot {
  final String id, local; // "2026-06-12T13:20"
  final String? place;
  final bool video;
  final int durMs, w, h;
  final String kind, what; // /pick's tags, sent to /layout
  // what the phone and the first look found (/scout, /pick): kind tag, people, shots in its moment, pose series,
  // the moment's number; /layout: the page group ("연속 1", "음식 1")
  final String tag, group;
  final int people, busy, series, scene, hl; // hl: the first look's "main scene" mark 0..2
  const AiShot(this.id, this.local, this.place,
      {this.video = false,
      this.durMs = 0,
      this.w = 0,
      this.h = 0,
      this.kind = '',
      this.what = '',
      this.tag = '',
      this.group = '',
      this.people = 0,
      this.busy = 0,
      this.series = 0,
      this.scene = -1,
      this.hl = 0});
  Map<String, dynamic> toJson() => {
        'id': id, 'local': local, 'place': place ?? '', 'video': video, 'durMs': durMs, if (w > 0) 'w': w, if (h > 0) 'h': h,
        if (kind.isNotEmpty) 'kind': kind, if (what.isNotEmpty) 'what': what,
        if (tag.isNotEmpty) 'tag': tag, if (group.isNotEmpty) 'group': group, if (people > 0) 'people': people,
        if (busy > 0) 'busy': busy, if (series > 0) 'series': series, if (scene >= 0) 'scene': scene, if (hl > 0) 'hl': hl,
      };
}

class AiClient {
  final http.Client _http;
  final http.Client Function() _newClient;
  final Future<void> Function(Duration) _wait;
  final Duration _requestWindow;
  final String url, token;
  AiClient({http.Client? client, http.Client Function()? newClient, Future<void> Function(Duration)? wait,
      Duration requestWindow = const Duration(minutes: 25), String? url, String? token})
      : _http = client ?? (newClient ?? (() => http.Client()))(),
        _newClient = newClient ?? (() => http.Client()),
        _wait = wait ?? Future<void>.delayed,
        _requestWindow = requestWindow,
        url = url ?? _url,
        token = token ?? _token;

  bool get configured => url.isNotEmpty && token.isNotEmpty;

  Future<AiResult> pick(List<AiImage> images, List<AiShot> shots,
          {required String job, String? paid, List<Map<String, String?>> notes = const [],
          void Function()? onRetry,
          Map<String, Object?> opts = const {},
          List<String> mustInclude = const [],
          int target = 0,
          Map<String, Object>? highlights}) =>
      _post('/pick', {
        'job': job,
        'images': images, 'shots': shots, 'notes': notes, 'opts': opts, 'mustInclude': mustInclude, if (target > 0) 'target': target,
        'highlights': ?highlights,
      }, onRetry: onRetry, paid: paid);

  /// The first, wide look: up to 100 small previews tagged by a small model ({tags: [{n, k, p, s, e}]}, n = index).
  Future<AiResult> scout(List<AiImage> images, List<AiShot> shots, {Map<String, Object?> opts = const {}}) =>
      _post('/scout', {'images': images, 'shots': shots, 'opts': opts});

  Future<AiResult> write(List<AiImage> images, List<AiShot> shots, String shape,
          {List<Map<String, String?>> notes = const [], Map<String, Object?> opts = const {}}) =>
      _post('/write', {'images': images, 'shots': shots, 'notes': notes, 'opts': opts, 'shape': shape});

  /// The whole book: order, a designer layout per page, photos into its slots, the texts (mockups/r11/engine).
  /// Starts a server job named [job] and answers at once ({status: pending}); the plan comes from [result].
  /// The same [job] twice never calls the model twice. [fix]/[prev] = one more try after checkLayout found problems.
  Future<AiResult> layout(List<AiImage> images, List<AiShot> shots,
          {required String job, String? paid,
          required String theme,
          required List<Map<String, Object>> catalog,
          required Map<String, Object> rules,
          List<Map<String, Object>> scenes = const [],
          List<Map<String, String?>> notes = const [],
          Map<String, Object?> opts = const {},
          List<String> mustInclude = const [],
          List<String>? fix,
          Map<String, dynamic>? prev}) =>
      _post('/layout', {
        'job': job,
        'images': images, 'shots': shots, 'notes': notes, 'opts': opts, 'theme': theme, 'catalog': catalog, 'rules': rules,
        if (scenes.isNotEmpty) 'scenes': scenes,
        if (mustInclude.isNotEmpty) 'mustInclude': mustInclude,
        'fix': ?fix, 'prev': ?prev,
      }, paid: paid);

  /// The layout job's state: {status: pending} | the plan {title, plan, pages} | {error} (AiFailed).
  Future<AiResult> result(String job) => _post('/result', {'job': job});

  /// 다닌 길: OpenStreetMap shapes for [box] (south, west, north, east) from the Worker; no model, no money.
  Future<AiResult> map(List<double> box, {bool detail = false}) => _post('/map', {'box': box, 'detail': detail});

  /// 다닌 길: map place names (Latin script) in Korean, same order ({ko: [...]}); public names only.
  Future<AiResult> names(List<String> names) => _post('/names', {'names': names});

  Future<AiResult> rewrite(List<AiImage> images, Map<String, String> page, String shape, {List<Map<String, String?>> notes = const []}) =>
      _post('/rewrite', {'images': images, 'page': page, 'notes': notes, 'shape': shape});

  /// New books cannot be made now (Worker GET /usage, aggregates only: the month's or day's room, or the AI refusing). Null
  /// when the Worker cannot be asked: no payment is started then (App.chargeForBook).
  Future<bool?> capHit() async {
    if (!configured) return null;
    try {
      final r = await _http.get(Uri.parse('$url/usage')).timeout(const Duration(seconds: 8));
      final j = jsonDecode(utf8.decode(r.bodyBytes)) as Map<String, dynamic>;
      return r.statusCode == 200 && j['capHit'] is bool ? j['capHit'] as bool : null;
    } catch (_) {
      return null;
    }
  }

  /// Refunded books of this phone this month and the monthly limit ({refunds, limit}), or null when unknown.
  Future<({int refunds, int limit})?> refunds(String device) async {
    final r = await _post('/refunds', {'device': device});
    return r is AiOk && r.body['refunds'] is int ? (refunds: r.body['refunds'] as int, limit: r.body['limit'] as int? ?? 3) : null;
  }

  /// One refund with the person's feedback (quick-chip keys + a note); false when the server could not be reached.
  Future<bool> refund(String device, String book, List<String> chips, String text) async =>
      await _post('/refund', {'device': device, 'book': book, 'chips': chips, 'text': text}) is AiOk;

  /// 문제 신고: a reason key and a note, nothing about the phone or the book; false when it did not arrive.
  Future<bool> report(String reason, String text) async => await _post('/report', {'reason': reason, 'text': text}) is AiOk;

  /// Tells the server this phone's written [books] (already-known ones change nothing) and returns how many books the
  /// phone has ever made, or null when the server cannot be reached. Free books are counted by this, so deleting a
  /// book or reinstalling the app never gives one back.
  Future<int?> made(String device, List<String> books) async {
    final r = await _post('/made', {'device': device, 'books': books.take(50).toList()});
    return r is AiOk && r.body['made'] is int ? r.body['made'] as int : null;
  }

  /// [paid] = the purchase of the book being made: the Worker can then answer paid books only (REQUIRE_PAID).
  Future<AiResult> _post(String path, Map<String, Object?> body, {void Function()? onRetry, String? paid}) async {
    if (!configured) return const AiFailed('not configured', notSent: true);
    // only the job calls wait out the full window; the rest give up after a minute so one offline step cannot stack waits
    final long = path == '/pick' || path == '/layout' || path == '/result';
    final window = long || _requestWindow < const Duration(minutes: 1) ? _requestWindow : const Duration(minutes: 1);
    final deadline = DateTime.now().add(window);
    final payload = jsonEncode(body);
    final backoff = [2, 4, 8, 15, 30, 60];
    var attempt = 0;
    while (true) {
      AiFailed? failure;
      var retry = false;
      // a retry uses its own fresh client (no stale keep-alive socket); the shared one is never closed under other calls
      final own = attempt > 0 ? _newClient() : null;
      try {
        final remaining = deadline.difference(DateTime.now());
        final r = await (own ?? _http).post(Uri.parse('$url$path'),
            headers: {'content-type': 'application/json', 'x-app-token': token,
              if (path == '/pick' || path == '/layout') ...{'connection': 'close', 'x-paid': ?paid}}, body: payload)
          .timeout(remaining < const Duration(seconds: 300) ? remaining : const Duration(seconds: 300));
        Map<String, dynamic>? j;
        try {
          final decoded = jsonDecode(utf8.decode(r.bodyBytes).trim());
          if (decoded is Map<String, dynamic>) j = decoded;
        } catch (_) {}
        if (j?['error'] == 'off') return const AiOff();
        if (r.statusCode != 200) {
          final reason = j?['reason'] ?? j?['error'] ?? '';
          failure = AiFailed('http ${r.statusCode}${reason == '' ? '' : ':$reason'}', terminal: r.statusCode < 500 && r.statusCode != 429);
          retry = r.statusCode == 429 || r.statusCode >= 500;
          if (!retry) {
            stderr.writeln('AI $path: ${failure.why}');
            return failure;
          }
        } else {
          if (j == null) return const AiFailed('shape');
          if (j.containsKey('error')) return AiFailed('${j['error']}${j['reason'] == null ? '' : ':${j['reason']}'}', terminal: true);
          return AiOk(j);
        }
      } on SocketException catch (e) {
        final beforeSend = e.message.contains('Failed host lookup') || e.message.contains('Connection refused') ||
            e.message.contains('Network is unreachable');
        failure = AiFailed('$e', notSent: beforeSend);
        retry = true;
      } on HttpException catch (e) {
        failure = AiFailed('$e');
        retry = true;
      } on http.ClientException catch (e) {
        failure = AiFailed('$e');
        retry = true;
      } on HandshakeException catch (e) {
        failure = AiFailed('$e');
        retry = true;
      } on TlsException catch (e) {
        failure = AiFailed('$e');
        retry = true;
      } on TimeoutException catch (e) {
        failure = AiFailed('$e');
        retry = true;
      } catch (e) {
        return AiFailed('$e');
      } finally {
        own?.close();
      }
      if (!retry) return failure;
      final remaining = deadline.difference(DateTime.now());
      if (remaining <= Duration.zero) return failure;
      onRetry?.call();
      final delay = Duration(seconds: backoff[attempt < backoff.length ? attempt : backoff.length - 1]);
      attempt++;
      await _wait(delay < remaining ? delay : remaining);
    }
  }
}
