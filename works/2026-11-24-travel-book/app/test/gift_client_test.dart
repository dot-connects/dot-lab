// GiftClient against a fake Worker: start / part / finish in order, abort on failure or cancel, find's 404 / 410, the
// download streamed to a file.
import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:tripbook/ai/gift_client.dart';

http.Response _j(Object body, [int status = 200]) => http.Response(jsonEncode(body), status, headers: {'content-type': 'application/json; charset=utf-8'});

void main() {
  late Directory tmp;
  setUp(() => tmp = Directory.systemTemp.createTempSync('gift'));
  tearDown(() => tmp.deleteSync(recursive: true));

  File file(int n) => File('${tmp.path}/b.tbook')..writeAsBytesSync(List.generate(n, (i) => i % 251));

  test('upload: start, the parts in order with their bytes, finish with the etags; progress per part', () async {
    final calls = <String>[];
    final parts = <int, List<int>>{};
    Map<String, dynamic>? finish, start;
    final c = GiftClient(
        url: 'https://w',
        token: 'tok',
        partBytes: 10,
        client: MockClient((r) async {
          expect(r.headers['x-app-token'], 'tok');
          calls.add('${r.method} ${r.url.path}');
          switch (r.url.path) {
            case '/gift/start':
              start = jsonDecode(r.body) as Map<String, dynamic>;
              return _j({'id': 'g1', 'upload': 'u1'});
            case '/gift/part':
              expect(r.url.queryParameters['id'], 'g1');
              expect(r.url.queryParameters['upload'], 'u1');
              final n = int.parse(r.url.queryParameters['n']!);
              parts[n] = r.bodyBytes;
              return _j({'etag': 'e$n'});
            case '/gift/finish':
              finish = jsonDecode(r.body) as Map<String, dynamic>;
              return _j({'code': 'K7Q4MX', 'expires': '2026-12-11T05:00:00.000Z'});
          }
          return _j({}, 500);
        }));
    final seen = <int>[];
    final r = await c.upload(file(25), title: '캐나다', giver: '민지', onProgress: (s, t) {
      expect(t, 25);
      seen.add(s);
    });
    expect(r.code, 'K7Q4MX');
    expect(r.expires, DateTime.utc(2026, 12, 11, 5));
    expect(start, {'size': 25, 'title': '캐나다', 'giver': '민지'});
    expect(calls, ['POST /gift/start', 'PUT /gift/part', 'PUT /gift/part', 'PUT /gift/part', 'POST /gift/finish']);
    expect([for (final n in [1, 2, 3]) parts[n]!.length], [10, 10, 5]);
    expect([...parts[1]!, ...parts[2]!, ...parts[3]!], file(25).readAsBytesSync());
    expect(finish, {
      'id': 'g1',
      'upload': 'u1',
      'parts': [
        {'n': 1, 'etag': 'e1'},
        {'n': 2, 'etag': 'e2'},
        {'n': 3, 'etag': 'e3'}
      ]
    });
    expect(seen, [10, 20, 25]);
  });

  test('upload: progress moves chunk by chunk inside a part and never goes back when a part is retried', () async {
    var failed = false;
    final c = GiftClient(url: 'https://w', token: 't', partBytes: 10, chunkBytes: 4, client: MockClient((r) async {
      return switch (r.url.path) {
        '/gift/start' => _j({'id': 'g', 'upload': 'u'}),
        '/gift/part' when r.url.queryParameters['n'] == '2' && !failed => () {
            failed = true;
            return _j({}, 500);
          }(),
        '/gift/part' => _j({'etag': 'e'}),
        '/gift/finish' => _j({'code': 'AAAAAA', 'expires': '2026-12-11T05:00:00Z'}),
        _ => _j({'ok': true}),
      };
    }));
    final seen = <int>[];
    await c.upload(file(25), title: 't', giver: '', onProgress: (s, _) => seen.add(s));
    expect(seen, [4, 8, 10, 14, 18, 20, 24, 25]);
  });

  test('upload: the default part is exactly 8 MiB (R2 wants equal parts)', () {
    expect(GiftClient(url: 'u', token: 't').partBytes, 8 * 1024 * 1024);
  });

  test('upload: long title and name are cut to the server limits', () async {
    Map<String, dynamic>? start;
    final c = GiftClient(url: 'https://w', token: 't', client: MockClient((r) async {
      if (r.url.path == '/gift/start') {
        start = jsonDecode(r.body) as Map<String, dynamic>;
        return _j({}, 400);
      }
      return _j({});
    }));
    await expectLater(c.upload(file(3), title: '가' * 50, giver: 'n' * 30), throwsA(isA<GiftError>()));
    expect((start!['title'] as String).length, 40);
    expect((start!['giver'] as String).length, 20);
  });

  test('upload: a part that fails once is tried again; one that keeps failing aborts the upload', () async {
    var tries = 0;
    final calls = <String>[];
    GiftClient make(bool heals) => GiftClient(url: 'https://w', token: 't', partBytes: 10, client: MockClient((r) async {
          calls.add(r.url.path);
          return switch (r.url.path) {
            '/gift/start' => _j({'id': 'g', 'upload': 'u'}),
            '/gift/part' => heals && tries++ > 0 ? _j({'etag': 'e'}) : _j({'error': 'x'}, 502),
            '/gift/finish' => _j({'code': 'AAAAAA', 'expires': '2026-12-11T05:00:00Z'}),
            _ => _j({'ok': true}),
          };
        }));
    expect((await make(true).upload(file(5), title: 't', giver: '')).code, 'AAAAAA');
    calls.clear();
    await expectLater(make(false).upload(file(5), title: 't', giver: ''), throwsA(isA<GiftError>().having((e) => e.kind, 'kind', 'server')));
    await Future<void>.delayed(Duration.zero); // the abort is not awaited
    expect(calls, ['/gift/start', '/gift/part', '/gift/part', '/gift/part', '/gift/abort']);
  });

  test('upload: cancelled between parts stops and aborts; nothing is finished', () async {
    final calls = <String>[];
    var cancel = false;
    final c = GiftClient(url: 'https://w', token: 't', partBytes: 10, client: MockClient((r) async {
      calls.add(r.url.path);
      if (r.url.path == '/gift/part') cancel = true; // the person taps 취소 during the first part
      return r.url.path == '/gift/start' ? _j({'id': 'g', 'upload': 'u'}) : _j({'etag': 'e', 'ok': true});
    }));
    await expectLater(c.upload(file(25), title: 't', giver: '', cancelled: () => cancel), throwsA(isA<GiftError>().having((e) => e.kind, 'kind', 'cancel')));
    await Future<void>.delayed(Duration.zero);
    expect(calls, ['/gift/start', '/gift/part', '/gift/abort']);
  });

  test('find: what the code holds; 404 = code, 410 = expired, no connection = net', () async {
    GiftClient answer(http.Response Function(http.Request) f) => GiftClient(url: 'https://w', token: 't', client: MockClient((r) async => f(r)));
    final g = await answer((r) {
      expect(jsonDecode(r.body), {'code': 'K7Q4MX'});
      return _j({'title': '캐나다', 'giver': '', 'size': 47185920, 'expires': '2026-12-11T05:00:00Z'});
    }).find('K7Q4MX');
    expect((g.title, g.giver, g.size), ('캐나다', null, 47185920)); // an empty name is no name
    Future<String> kind(Future<void> f) => f.then((_) => 'ok', onError: (Object e) => (e as GiftError).kind);
    expect(await kind(answer((_) => _j({'error': 'code'}, 404)).find('AAAAAA')), 'code');
    expect(await kind(answer((_) => _j({'error': 'expired'}, 410)).find('AAAAAA')), 'expired');
    expect(await kind(answer((_) => _j({}, 500)).find('AAAAAA')), 'server');
    expect(await kind(answer((_) => throw const SocketException('Failed host lookup')).find('AAAAAA')), 'net');
    expect(await kind(answer((_) => throw http.ClientException('reset')).find('AAAAAA')), 'net');
  });

  test('download: streamed to the file with progress; 410 = expired; a short body = net', () async {
    final bytes = List.generate(3000, (i) => i % 256);
    GiftClient serve(int status, List<int> body, {int? length}) => GiftClient(url: 'https://w', token: 't', client: MockClient.streaming((r, _) async {
          expect(r.url.path, '/gift/file');
          expect(r.url.queryParameters['code'], 'K7Q4MX');
          expect(r.headers['x-app-token'], 't');
          return http.StreamedResponse(Stream.fromIterable([body.sublist(0, body.length ~/ 2), body.sublist(body.length ~/ 2)]), status,
              contentLength: length ?? body.length);
        }));
    final out = File('${tmp.path}/in/K7Q4MX.tbook');
    final seen = <(int, int)>[];
    await serve(200, bytes).download('K7Q4MX', out, onProgress: (g, t) => seen.add((g, t)));
    expect(out.readAsBytesSync(), bytes);
    expect(seen, [(1500, 3000), (3000, 3000)]);
    Future<String> kind(Future<void> f) => f.then((_) => 'ok', onError: (Object e) => (e as GiftError).kind);
    expect(await kind(serve(410, utf8.encode('{"error":"expired"}')).download('K7Q4MX', out)), 'expired');
    expect(await kind(serve(404, utf8.encode('{"error":"code"}')).download('K7Q4MX', out)), 'code');
    expect(await kind(serve(200, bytes, length: 4000).download('K7Q4MX', out)), 'net');
    expect(await kind(serve(200, bytes).download('K7Q4MX', out, maxBytes: 100)), 'server');
  });
}
