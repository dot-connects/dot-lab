// 선물 코드 routes of the Worker (docs/gift-code-api.md): the packed .tbook goes up in parts and comes back with a code;
// the receiver finds the code and downloads the file. Same Worker URL and x-app-token as AiClient.
import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:http/http.dart' as http;

/// Why a gift call stopped: code (no such code), expired (older than 7 days), net (no connection), cancel (the person
/// stopped the upload), server (anything else).
class GiftError implements Exception {
  final String kind;
  const GiftError(this.kind);
  @override
  String toString() => 'GiftError($kind)';
}

typedef GiftFound = ({String title, String? giver, int size, DateTime expires});

class GiftClient {
  final http.Client _http;
  final String url, token;
  final int partBytes; // exactly 8 MiB: R2 wants equal parts (all but the last), each at most 16 MB
  final int chunkBytes; // a part goes out in chunks of this size so progress moves inside a part too
  GiftClient({http.Client? client, required this.url, required this.token, this.partBytes = 8 * 1024 * 1024, this.chunkBytes = 64 * 1024})
      : _http = client ?? http.Client();

  Map<String, String> get _json => {'content-type': 'application/json', 'x-app-token': token};

  /// Uploads [file] in [partBytes] parts and returns the code and when it stops working. [onProgress] gets the bytes sent
  /// as each [chunkBytes] chunk goes out (never going back on a retried part); [cancelled] is asked between parts. Any failure aborts the upload on the server.
  Future<({String code, DateTime expires})> upload(File file,
      {required String title, required String giver, void Function(int sent, int total)? onProgress, bool Function()? cancelled}) async {
    final size = await file.length();
    final s = await _post('/gift/start', {'size': size, 'title': _cut(title, 40), 'giver': _cut(giver, 20)});
    final id = s['id'] as String, up = s['upload'] as String;
    final raf = await file.open();
    try {
      final parts = <Map<String, Object>>[];
      var shown = 0;
      void sent(int n) {
        if (n <= shown) return;
        shown = n;
        onProgress?.call(n, size);
      }
      for (var n = 1, at = 0; at < size; n++) {
        if (cancelled?.call() ?? false) throw const GiftError('cancel');
        // R2 needs every part but the last the same size: read until the part is full (read may return less)
        final want = size - at < partBytes ? size - at : partBytes;
        final bytes = BytesBuilder(copy: false);
        while (bytes.length < want) {
          final got = await raf.read(want - bytes.length);
          if (got.isEmpty) throw const GiftError('server'); // the file shrank under us
          bytes.add(got);
        }
        final from = at;
        parts.add({'n': n, 'etag': await _part(id, up, n, bytes.takeBytes(), (k) => sent(from + k))});
        at += want;
        sent(at);
      }
      if (cancelled?.call() ?? false) throw const GiftError('cancel');
      final f = await _post('/gift/finish', {'id': id, 'upload': up, 'parts': parts});
      return (code: f['code'] as String, expires: DateTime.parse(f['expires'] as String));
    } catch (e) {
      unawaited(_post('/gift/abort', {'id': id, 'upload': up}).then((_) {}, onError: (_) {})); // best effort; the cron cleans the rest
      if (e is GiftError) rethrow;
      throw const GiftError('server');
    } finally {
      await raf.close();
    }
  }

  /// One part, tried up to 3 times (a phone's upload drops now and then).
  Future<String> _part(String id, String up, int n, Uint8List bytes, void Function(int sent) onSent) async {
    for (var tries = 1;; tries++) {
      try {
        final r = await _send(() async {
          final q = _ChunkedPut(Uri.parse('$url/gift/part?id=${Uri.encodeQueryComponent(id)}&upload=${Uri.encodeQueryComponent(up)}&n=$n'), bytes, chunkBytes, onSent)
            ..headers.addAll({'x-app-token': token, 'content-type': 'application/octet-stream'});
          return http.Response.fromStream(await _http.send(q));
        }, const Duration(minutes: 3));
        return _body(r)['etag'] as String;
      } on GiftError catch (e) {
        if (tries >= 3 || e.kind != 'net' && e.kind != 'server') rethrow;
      }
    }
  }

  /// What the code holds, or [GiftError] code / expired / net / server.
  Future<GiftFound> find(String code) async {
    final j = await _post('/gift/find', {'code': code});
    return (
      title: j['title'] as String? ?? '',
      giver: (j['giver'] as String?)?.isEmpty ?? true ? null : j['giver'] as String,
      size: (j['size'] as num?)?.toInt() ?? 0,
      expires: DateTime.parse(j['expires'] as String),
    );
  }

  /// Streams the gift's .tbook into [out] (never whole in memory), [onProgress] with bytes so far and the total.
  Future<void> download(String code, File out, {void Function(int got, int total)? onProgress, int maxBytes = 600 * 1024 * 1024}) async {
    final http.StreamedResponse r;
    try {
      r = await _http.send(http.Request('GET', Uri.parse('$url/gift/file?code=${Uri.encodeQueryComponent(code)}'))..headers['x-app-token'] = token)
          .timeout(const Duration(seconds: 30));
    } catch (e) {
      throw _netOr(e);
    }
    if (r.statusCode != 200) {
      await r.stream.drain<void>().catchError((_) {});
      throw _status(r.statusCode);
    }
    final total = r.contentLength ?? 0;
    if (total > maxBytes) throw const GiftError('server');
    await out.parent.create(recursive: true);
    final sink = out.openWrite();
    var got = 0;
    try {
      // a stalled download fails instead of holding the arrival screen forever
      await for (final c in r.stream.timeout(const Duration(seconds: 30))) {
        got += c.length;
        if (got > maxBytes) throw const GiftError('server');
        sink.add(c);
        onProgress?.call(got, total);
      }
      if (total > 0 && got != total) throw const GiftError('net');
    } catch (e) {
      throw e is GiftError ? e : _netOr(e);
    } finally {
      await sink.close();
    }
  }

  Future<Map<String, dynamic>> _post(String path, Map<String, Object?> body) async =>
      _body(await _send(() => _http.post(Uri.parse('$url$path'), headers: _json, body: jsonEncode(body)), const Duration(seconds: 30)));

  Future<http.Response> _send(Future<http.Response> Function() call, Duration limit) async {
    try {
      return await call().timeout(limit);
    } catch (e) {
      throw _netOr(e);
    }
  }

  Map<String, dynamic> _body(http.Response r) {
    if (r.statusCode != 200) throw _status(r.statusCode);
    try {
      return jsonDecode(utf8.decode(r.bodyBytes)) as Map<String, dynamic>;
    } catch (_) {
      throw const GiftError('server');
    }
  }

  static GiftError _status(int s) => GiftError(s == 404 ? 'code' : s == 410 ? 'expired' : 'server');

  static GiftError _netOr(Object e) =>
      e is GiftError ? e : GiftError(e is SocketException || e is TimeoutException || e is http.ClientException || e is HandshakeException ? 'net' : 'server');

  /// At most [n] UTF-16 units (what the Worker counts), never splitting a character.
  static String _cut(String s, int n) {
    final out = StringBuffer();
    for (final r in s.runes) {
      final c = String.fromCharCode(r);
      if (out.length + c.length > n) break;
      out.write(c);
    }
    return out.toString();
  }
}

/// A PUT whose body is pulled chunk by chunk: [onSent] hears each chunk as the connection takes it.
class _ChunkedPut extends http.BaseRequest {
  final Uint8List bytes;
  final int chunk;
  final void Function(int sent) onSent;
  _ChunkedPut(Uri url, this.bytes, this.chunk, this.onSent) : super('PUT', url) {
    contentLength = bytes.length;
  }

  @override
  http.ByteStream finalize() {
    super.finalize();
    return http.ByteStream(_chunks());
  }

  Stream<List<int>> _chunks() async* {
    for (var at = 0; at < bytes.length; at += chunk) {
      final end = at + chunk < bytes.length ? at + chunk : bytes.length;
      yield Uint8List.sublistView(bytes, at, end);
      onSent(end);
    }
  }
}
