// The pipeline with a fake phone, a fake AI and a real store in a temp folder: order, caps and failure paths.
import 'dart:convert';
import 'dart:io';
import 'dart:math' as math;
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:image/image.dart' as img;
import 'package:tripbook/ai/client.dart';
import 'package:tripbook/book/shelf_of.dart';
import 'package:tripbook/book/store.dart';
import 'package:tripbook/core/library.dart';
import 'package:tripbook/core/models.dart';
import 'package:tripbook/flow/app.dart';
import 'package:tripbook/device/gallery.dart' as g;
import 'package:tripbook/pipeline.dart';

Uint8List _jpeg(int seed, {bool flat = false}) {
  final r = math.Random(seed);
  final im = img.Image(width: 64, height: 48);
  for (final p in im) {
    final v = flat ? 128 : r.nextInt(256);
    p
      ..r = v
      ..g = v
      ..b = v;
  }
  return img.encodeJpg(im, quality: 95);
}

Shot _shot(String id, int day, int minute, {bool video = false, String rel = 'DCIM/Camera/', double? lat}) {
  final wall = DateTime(2026, 6, day, 10, minute);
  return Shot(
    id: id,
    utc: wall.subtract(const Duration(hours: 9)).toUtc(),
    wall: video ? null : wall,
    isVideo: video,
    durationMs: video ? 10000 : 0,
    relPath: rel,
    lat: lat,
    lng: lat == null ? null : 126.5,
    w: 4000,
    h: 3000,
  );
}

class FakeSource implements Source {
  final Set<String> flat; // blurred photos
  final Map<String, int> sameAs; // burst: same pixels as another id
  final calls = <String>[];
  final frameCalls = <String>[]; // one entry per native video decode
  FakeSource({this.flat = const {}, this.sameAs = const {}});

  @override
  Future<Uint8List?> jpeg(String id, int long, {int quality = 80}) async {
    calls.add('jpeg $id $long');
    return _jpeg(sameAs[id] ?? id.hashCode, flat: flat.contains(id));
  }

  @override
  Future<bool> exists(String id) async => true;

  @override
  Future<List<Uint8List>> videoFrames(String id) async {
    frameCalls.add(id);
    return [for (var i = 0; i < 4; i++) _jpeg(i)];
  }

  @override
  Future<String?> trim(String id, int startMs, int endMs, String out) async {
    await File(out).writeAsBytes([1, 2, 3]);
    return out;
  }

  @override
  Future<String?> placeOf(double lat, double lng) async => '협재';

  @override
  Future<String?> videoFile(String id) async => null;

  @override
  Future<Map<DateTime, (int, int)>> monthCounts(DateTime month) async => {};

  @override
  Future<List<g.Album>> scan(DateTime from, DateTime to) async => [];
}

class FakeAi implements AiClient {
  @override
  Future<bool> report(String reason, String text) async => true;
  AiResult Function(List<AiImage> images)? onPick;
  AiResult Function(List<AiImage> images, String shape)? onWrite;
  AiResult Function(List<AiImage> images)? onLayout;
  final laidOut = <Map<String, Object?>>[];
  AiResult onRewrite = const AiOk({'caption': '물이 차갑다.'});
  final picked = <List<AiImage>>[];
  final written = <List<AiImage>>[];

  @override
  Future<AiResult> pick(List<AiImage> images, List<AiShot> shots,
      {required String job, String? paid, List<Map<String, String?>> notes = const [],
      void Function()? onRetry,
      Map<String, Object?> opts = const {},
      List<String> mustInclude = const [],
      int target = 0,
      Map<String, Object>? highlights}) async {
    picked.add(images);
    if (onPick != null) return onPick!(images);
    final ids = {for (final i in images) if (!i.id.startsWith('ref')) i.id}.toList();
    return AiOk({
      'picks': [for (final (k, id) in ids.indexed) {'id': id, 'score': 90 - k}],
      'ask': [if (ids.length > 2) {'a': ids[0], 'b': ids[1]}],
      'theme': 'a',
      'chapters': [{'day': '2026-06-12', 'line': '바다'}],
      'clips': [for (final id in ids) if (id.startsWith('v')) {'id': id, 'startMs': 1000, 'endMs': 4000}],
    });
  }

  AiResult Function(List<AiImage> images)? onScout;
  final scouted = <List<AiImage>>[];
  @override
  Future<AiResult> scout(List<AiImage> images, List<AiShot> shots, {Map<String, Object?> opts = const {}}) async {
    scouted.add(images);
    if (onScout != null) return onScout!(images);
    return AiOk({'tags': [for (var n = 0; n < images.length; n++) {'n': n, 'k': '풍경', 'p': 0, 's': 4, 'e': false}]});
  }

  @override
  Future<AiResult> write(List<AiImage> images, List<AiShot> shots, String shape,
      {List<Map<String, String?>> notes = const [], Map<String, Object?> opts = const {}}) async {
    written.add(images);
    if (onWrite != null) return onWrite!(images, shape);
    return AiOk({
      'titles': ['제주 바다', '', ''],
      'captions': [for (final i in images) {'id': i.id, 'text': '캡션 ${i.id}'}],
      'chapters': [{'day': '2026-06-12', 'line': '첫날'}],
      'essay': '좋았다.',
    });
  }

  /// A plain editor: cover, then one page a photo (a captioned single-slot layout, the video layout for clips).
  /// Server job results: job name -> what /result answers; a job answers "pending" [pendingFor] times first.
  final jobs = <String, AiResult>{};
  int pendingFor = 0;
  final polled = <String>[];
  AiResult Function(String job)? onResult;

  @override
  Future<AiResult> map(List<double> box, {bool detail = false}) async => const AiFailed('no map');

  @override
  Future<AiResult> names(List<String> names) async => const AiFailed('no names');

  @override
  Future<AiResult> result(String job) async {
    polled.add(job);
    if (onResult != null) return onResult!(job);
    if (pendingFor > 0) {
      pendingFor--;
      return const AiOk({'status': 'pending'});
    }
    return jobs[job] ?? const AiFailed('none', terminal: true);
  }

  List<Map<String, Object>> lastCatalog = const [];

  @override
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
      Map<String, dynamic>? prev}) async {
    lastCatalog = catalog;
    laidOut.add({'theme': theme, 'fix': fix, 'opts': opts, 'n': images.length, 'job': job, 'scenes': scenes});
    if (onLayout != null) return onLayout!(images);
    jobs[job] = _plan(images, catalog);
    return const AiOk({'status': 'pending'});
  }

  AiResult _plan(List<AiImage> images, List<Map<String, Object>> catalog) {
    Map<String, Object> first(bool Function(Map<String, Object>) f) => catalog.firstWhere(f);
    final cover = first((l) => l['kind'] == 'cover' && (l['slots'] as List).length == 1);
    final one = first((l) => l['kind'] == 'photo' && (l['slots'] as List).length == 1 && l['slots'].toString().contains('L') &&
        (l['texts'] as Map).isNotEmpty);
    final vd = first((l) => l['kind'] == 'video');
    final photos = [for (final i in images) if (!i.id.startsWith('v')) i.id];
    return AiOk({
      'title': '제주 바다',
      'plan': '',
      'pages': [
        {'layout': cover['id'], 'intent': '', 'photos': [{'id': photos.first, 'fx': 50, 'fy': 50}], 'texts': [{'key': 'title', 'text': '제주'}]},
        for (final i in images)
          i.id.startsWith('v')
              ? {'layout': vd['id'], 'intent': '', 'photos': [{'id': i.id, 'fx': 50, 'fy': 50}], 'texts': []}
              : {
                  'layout': one['id'], 'intent': '', 'photos': [{'id': i.id, 'fx': 50, 'fy': 40}],
                  'texts': [{'key': (one['texts'] as Map).keys.first, 'text': '캡션 ${i.id}'}],
                },
      ],
    });
  }

  @override
  Future<int?> made(String device, List<String> books) async => null;

  @override
  Future<bool?> capHit() async => false;

  @override
  Future<({int refunds, int limit})?> refunds(String device) async => (refunds: 0, limit: 3);

  @override
  Future<bool> refund(String device, String book, List<String> chips, String text) async => true;

  @override
  Future<AiResult> rewrite(List<AiImage> images, Map<String, String> page, String shape, {List<Map<String, String?>> notes = const []}) async =>
      onRewrite;

  @override
  bool get configured => true;
  @override
  String get token => 't';
  @override
  String get url => 'u';
}

void main() {
  late Directory tmp;
  late BookStore store;
  late FakeAi ai;
  setUp(() {
    tmp = Directory.systemTemp.createTempSync('pipe');
    store = BookStore(Directory('${tmp.path}/books'));
    ai = FakeAi();
  });
  tearDown(() => tmp.deleteSync(recursive: true));

  Pipeline pipe(FakeSource src, {Duration waitWindow = const Duration(minutes: 25)}) => Pipeline(
        src: src,
        ai: ai,
        store: store,
        layoutsJson: (t) => File('assets/book/themes/$t/layouts.json').readAsString(),
        newId: () => 'b1',
        poll: Duration.zero,
        waitWindow: waitWindow,
      );

  // 3 days x 6 sharp photos, + 1 screenshot, 2 blurred (one is must-include), a 2-frame burst, 1 video
  List<Shot> trip() => [
        for (var d = 12; d <= 14; d++)
          for (var i = 0; i < 6; i++) _shot('p$d-$i', d, i * 20, lat: 33.4),
        _shot('shot1', 12, 5, rel: 'Pictures/Screenshots/'),
        _shot('blur1', 13, 7),
        _shot('blur2', 13, 9),
        _shot('burstA', 14, 50),
        _shot('burstB', 14, 50),
        _shot('v1', 13, 30, video: true),
      ];
  FakeSource src() => FakeSource(flat: {'blur1', 'blur2'}, sameAs: {'burstA': 7, 'burstB': 7});

  test('pick: filters on the phone, keeps must-include, saves a picked book', () async {
    final progress = <PickProgress>[];
    final r = await pipe(src()).pick(
      from: DateTime(2026, 6, 12),
      to: DateTime(2026, 6, 14),
      shots: [...trip(), _shot('p12-0', 12, 0, lat: 33.4)], // a duplicate (two albums) counts once
      inRange: 412,
      albums: 2,
      opts: BookOptions(),
      must: {'blur2'},
      onProgress: progress.add,
    );
    final last = progress.last;
    expect((last.inRange, last.albumPhotos), (412, 24));
    expect((last.capture, last.blurDark, last.similar), (1, 1, 1));
    expect(last.sent, 18 + 1 + 1 + 1); // 18 sharp + burst keeper + video + must
    expect(last.picked, r.book.picks.length);
    final sentIds = {for (final i in ai.picked.single) i.id};
    expect(sentIds, containsAll(['blur2', 'v1']));
    expect(sentIds, isNot(contains('shot1')));
    expect(sentIds, isNot(contains('blur1')));
    expect(ai.picked.single.where((i) => i.id == 'v1').map((i) => i.atMs), [1500, 4000, 6500, 9000]);
    expect(r.ai, AiState.ok);
    expect(r.ask, hasLength(1));
    expect(r.book.picks.map((p) => p.id), contains('blur2'));
    expect(r.book.pool, hasLength(24));
    expect(r.book.pool.first.place, '협재');
    final saved = await store.load('b1');
    expect(saved!.stage, 'picked');
  });

  test('pick: the final look carries ~2.6x the candidates up to its image cap (normal: 56 -> 128 - 8 video scenes) plus 4 scenes per video', () async {
    final shots = [
      for (var i = 0; i < 150; i++) _shot('p$i', 12 + i % 3, i % 60),
      _shot('v1', 12, 1, video: true),
      _shot('v2', 13, 1, video: true),
    ];
    await pipe(FakeSource()).pick(
        from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: shots, inRange: 152, albums: 1, opts: BookOptions(), must: {'p5'});
    final imgs = ai.picked.single;
    expect(imgs.where((i) => i.atMs == null).length, 120);
    expect(imgs.where((i) => i.atMs != null).length, 8);
    expect(imgs.length, lessThanOrEqualTo(maxAiImages));
    expect(imgs.map((i) => i.id), contains('p5'));
    expect(ai.scouted.expand((b) => b).length, 152); // the first look saw every photo and both clips of this small trip
  });

  test('M1: a book charged at the start is created paid with its id and token (leaving the picking keeps it)', () async {
    final r = await pipe(src()).pick(bookId: 'bk-paid', purchaseToken: 'play.token',
        from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    expect((r.book.id, r.book.paid, r.book.purchaseToken), ('bk-paid', true, 'play.token'));
    final free = await pipe(src()).pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    expect((free.book.paid, free.book.purchaseToken), (false, null));
  });

  test('a video is decoded once per run, however many steps look at it', () async {
    final fs = src();
    final p = pipe(fs);
    final r = await p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    await p.write(r.book);
    expect(fs.frameCalls, isNotEmpty);
    expect(fs.frameCalls.toSet().length, fs.frameCalls.length, reason: 'no clip decoded twice: ${fs.frameCalls}');
  });

  test('polling waits 5 s for a minute, 10 s until minute 5, then 20 s', () {
    const base = Duration(seconds: 5);
    expect(pollDelay(base, Duration.zero), base);
    expect(pollDelay(base, const Duration(seconds: 59)), base);
    expect(pollDelay(base, const Duration(minutes: 1)), const Duration(seconds: 10));
    expect(pollDelay(base, const Duration(minutes: 4, seconds: 59)), const Duration(seconds: 10));
    expect(pollDelay(base, const Duration(minutes: 5)), const Duration(seconds: 20));
    expect(pollDelay(Duration.zero, const Duration(minutes: 9)), Duration.zero); // tests run with no wait
  });

  test('pick with the AI off: a fallback book (no text), still saved', () async {
    ai.onPick = (_) => const AiOff();
    final r = await pipe(src())
        .pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    expect(r.ai, AiState.off);
    expect(r.ask, isEmpty);
    expect(r.book.picks, isNotEmpty);
    expect((await store.load('b1'))!.stage, 'picked');
  });

  test('pick without a Worker connection falls back and clears its saved job', () async {
    ai.onPick = (_) => const AiFailed('not configured', notSent: true);
    final r = await pipe(src(), waitWindow: Duration.zero).pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14),
        shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    expect(r.ai, AiState.failed);
    expect(r.book.picks, isNotEmpty);
    expect(r.book.aiPickPending, isTrue);
    expect(r.book.pickJob, isNotNull);
    expect(jsonDecode(await File('${store.root.path}/pick-jobs.json').readAsString()), isEmpty);
  });

  test('video option off excludes videos from scout, pick, and saved book', () async {
    final opts = BookOptions()..extras.remove('video');
    final r = await pipe(src()).pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14),
        shots: trip(), inRange: 25, albums: 1, opts: opts, must: {'v1'});
    expect(ai.scouted.expand((batch) => batch).where((i) => i.id == 'v1'), isEmpty);
    expect(ai.picked.single.where((i) => i.id == 'v1'), isEmpty);
    expect(r.book.picks.where((p) => p.id == 'v1'), isEmpty);
    await pipe(src()).finish(r.book);
    expect(r.book.pages.where((p) => p.ids.contains('v1')), isEmpty);
  });

  test('an uncertain pick saves a provisional book, then replaces its picks when the job finishes', () async {
    final p = pipe(src(), waitWindow: Duration.zero);
    ai.onPick = (_) => const AiFailed('network');
    Future<PickResult> run() => p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14),
        shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    final first = await run();
    expect(first.book.aiPickPending, isTrue);
    final saved = first.book.pickJob!;
    final scoutCalls = ai.scouted.length;
    ai.jobs[saved] = const AiOk({'picks': [
      {'id': 'p12-0', 'score': 80}, {'id': 'p12-1', 'score': 79}, {'id': 'p12-2', 'score': 78},
      {'id': 'p13-0', 'score': 77}, {'id': 'p13-1', 'score': 76}, {'id': 'v1', 'score': 75},
    ]});
    expect(await p.resumePick(first.book), isTrue);
    expect(first.book.aiPickPending, isFalse);
    expect(ai.picked, hasLength(1));
    expect(ai.scouted, hasLength(scoutCalls));
    expect(ai.polled.last, saved);
    expect(jsonDecode(await File('${store.root.path}/pick-jobs.json').readAsString()), isEmpty);
  });

  test('pick waits for an online pending job before using the phone fallback', () async {
    var polls = 0;
    ai.onPick = (images) => const AiOk({'status': 'pending'});
    ai.onResult = (_) => ++polls < 3 ? const AiOk({'status': 'pending'}) : const AiOk({'picks': [
      {'id': 'p12-0', 'score': 90}, {'id': 'p12-1', 'score': 89}, {'id': 'p12-2', 'score': 88},
      {'id': 'p13-0', 'score': 87}, {'id': 'p13-1', 'score': 86},
    ]});
    final r = await pipe(src(), waitWindow: const Duration(seconds: 1)).pick(
        from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    expect(r.ai, AiState.ok);
    expect(r.book.aiPickPending, isFalse);
    expect(polls, 3);
  });

  test('unknown saved pick job resends the same start request', () async {
    final p = pipe(src(), waitWindow: Duration.zero);
    ai.onPick = (_) => const AiFailed('network');
    Future<PickResult> run() => p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14),
        shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    final first = await run();
    final saved = first.book.pickJob;
    ai.onPick = (_) => const AiOff();
    expect(await p.resumePick(first.book), isFalse);
    expect(ai.polled.last, saved);
    expect(ai.picked, hasLength(2));
  });

  test('pairs, [+], write, pages and files', () async {
    final p = pipe(src());
    final r = await p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    final b = r.book;
    final (a, x) = r.ask.single;
    await p.applyPairs(b, r.ask, {'$a|$x': x});
    expect(b.picks.map((p) => p.id), isNot(contains(a)));
    expect(p.addable(b, DateTime(2026, 6, 12)).map((c) => c.id), [a]); // the pair's loser is the one usable photo left
    await p.add(b, [a]);
    expect((b.picks.last.id, b.mustInclude.contains(a)), (a, true)); // chosen by hand: the editor keeps it
    expect(p.addable(b, DateTime(2026, 6, 12)), isEmpty);

    expect(await p.write(b), AiState.ok);
    expect(b.stage, 'written');
    expect(b.title, '제주 바다');
    expect(b.pages.first.layout, startsWith('a/c-'));
    expect(b.pages.where((p) => p.text.values.any((t) => t.startsWith('캡션 '))), isNotEmpty);
    expect(b.pages.skip(1).first.crop.first, '50% 30%');
    expect(ai.laidOut.first['theme'], 'a');
    final days = ai.laidOut.first['scenes'] as List;
    expect(days.length, 3); // three trip days, each with its scenes in time order
    expect((days.first as Map)['label'], startsWith('첫째 날 · 6월 12일'));
    expect(b.pages.first.ids.single, b.cover); // the cover is the chosen cover photo
    final js = bookJs(b);
    final media = js['media'] as Map<String, Object?>;
    for (final m in media.values) {
      final src = (m as Map)['src'] as String;
      expect(File('${tmp.path}${src.replaceFirst('/books', '/books')}').existsSync(), isTrue, reason: src);
    }
    expect(media['v1'], anyOf(isNull, containsPair('video', '/books/b1/vid/v1.mp4')));
    final shelf = shelfOf((await store.load('b1'))!, store.root.path);
    expect(shelf.stage, 'written');
    expect(freeLeft([shelf]), 1); // a free preview holds its slot until it is received or deleted (M4)
    expect((js['pages'] as List).length, previewPages);
    expect((js['locked'] as Map)['count'], b.pages.length - previewPages);
  });

  test('write failure keeps the picks and stage; [다시 시도] writes only', () async {
    final p = pipe(src());
    final r = await p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    final picks = [for (final x in r.book.picks) x.id];
    ai.onLayout = (_) => const AiFailed('offline', terminal: true);
    expect(await p.write(r.book), AiState.failed);
    final saved = (await store.load('b1'))!;
    expect(saved.stage, 'picked');
    expect(saved.texts, isEmpty);
    expect(saved.picks.map((x) => x.id), picks);
    ai.onLayout = null;
    expect(await p.write(saved), AiState.ok);
    expect(ai.picked, hasLength(1)); // no second /pick
    expect((await store.load('b1'))!.stage, 'written');
  });

  test('a book without text when /write stays off', () async {
    final p = pipe(src());
    final r = await p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    await p.finish(r.book);
    expect(r.book.pages, isNotEmpty);
    expect(r.book.stage, 'picked'); // does not use a free book
  });

  test('pending layout keeps its provisional book and completes on resume', () async {
    final p = pipe(src(), waitWindow: Duration.zero);
    final r = await p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    ai.onLayout = (_) => const AiFailed('network');
    expect(await p.write(r.book), AiState.failed);
    await p.finish(r.book);
    await p.deferLayout(r.book);
    expect(r.book.pages, isNotEmpty);
    expect(r.book.aiLayoutPending, isTrue);
    expect(r.book.job, isNotNull);
    ai.onLayout = null;
    final resumed = await store.load(r.book.id);
    expect(await pipe(src()).write(resumed!), AiState.ok);
    expect(resumed.aiLayoutPending, isFalse);
    expect(resumed.written, isTrue);
    expect(resumed.pages.any((page) => page.text.values.any((t) => t.startsWith('캡션 '))), isTrue);
  });

  test('unlock is idempotent and pending books cannot unlock', () async {
    final source = src(), p = pipe(source);
    final r = await p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    expect(await unlockBookInStore(r.book, store), isFalse);
    expect(await p.write(r.book), AiState.ok);
    expect(freeLeft([shelfOf(r.book, store.root.path)]), 1); // a free preview holds its slot (M4)
    expect(await unlockBookInStore(r.book, store), isTrue);
    expect(await unlockBookInStore(r.book, store), isTrue);
    expect(freeLeft([shelfOf(r.book, store.root.path)]), 1);
  });

  test('a locked finished book shows the cover and 5 inner pages, an unlocked one all', () async {
    final p = pipe(src());
    final r = await p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    expect(await p.write(r.book), AiState.ok);
    final b = r.book..unlocked = false;
    final locked = bookJs(b);
    expect((locked['pages'] as List).length, previewPages); // the closed pages (their words, their layouts) are not handed over
    final l = locked['locked'] as Map;
    expect(l['count'], b.pages.length - previewPages);
    expect((l['line'] as String), contains('날'));
    expect((locked['media'] as Map).keys, containsAll(l['ids'] as List));
    b.unlocked = true;
    expect(bookJs(b).containsKey('locked'), isFalse);
    expect((bookJs(b)['pages'] as List).length, b.pages.length);
  });

  Future<PickResult> pickRun(Pipeline p) =>
      p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());

  test('a pick still pending at the deadline keeps its job and is not taken as the AI answer', () async {
    ai.onPick = (_) => const AiOk({'status': 'pending'});
    ai.onResult = (_) => const AiOk({'status': 'pending'});
    final r = await pickRun(pipe(src(), waitWindow: const Duration(milliseconds: 200)));
    expect(r.ai, AiState.failed);
    expect(r.book.aiPickPending, isTrue);
    expect(r.book.pickJob, isNotNull);
  });

  test('a pick job that failed for good (model, timeout) restarts as a new job, at most twice', () async {
    ai.onPick = (_) => const AiOk({'status': 'pending'});
    ai.onResult = (_) => const AiFailed('model:invalid_json', terminal: true);
    final r = await pickRun(pipe(src()));
    expect(ai.picked, hasLength(3));
    expect(r.book.aiPickPending, isTrue);
  });

  test('an upstream 4xx pick failure is never restarted (it would burn a day slot each time)', () async {
    ai.onPick = (_) => const AiOk({'status': 'pending'});
    ai.onResult = (_) => const AiFailed('upstream:http_400:invalid_request_error', terminal: true);
    await pickRun(pipe(src()));
    expect(ai.picked, hasLength(1));
  });

  test('a written book with a pick still pending can be received with its phone picks', () async {
    final p = pipe(src());
    final r = await pickRun(p);
    expect(await p.write(r.book), AiState.ok);
    r.book
      ..aiPickPending = true
      ..pickJob = 'jobX';
    expect(await unlockBookInStore(r.book, store), isTrue);
    expect(r.book.aiPickPending, isFalse);
    expect(r.book.pickJob, isNull);
  });

  test('a locked book stays locked while an AI pick or page swap waits', () async {
    final p = pipe(src());
    final r = await pickRun(p);
    expect(await p.write(r.book), AiState.ok);
    r.book
      ..unlocked = false
      ..aiPickPending = true;
    expect((bookJs(r.book)['pages'] as List).length, previewPages);
  });

  test('a failed retry keeps the edits made on the provisional book, and a later AI layout asks instead of replacing', () async {
    final p = pipe(src(), waitWindow: Duration.zero);
    final r = await pickRun(p);
    ai.onLayout = (_) => const AiFailed('network');
    expect(await p.write(r.book), AiState.failed);
    await p.finishProvisional(r.book);
    await p.deferLayout(r.book);
    final edited = (await store.load(r.book.id))!;
    edited.pages = edited.pages.sublist(0, edited.pages.length - 1);
    edited.provisionalEdited = true;
    await store.save(edited);
    final editedLength = edited.pages.length;
    final stale = r.book; // the timer's copy, taken before the edit
    await p.finishProvisional(stale);
    expect((await store.load(stale.id))!.pages, hasLength(editedLength));
    ai.onLayout = null;
    expect(await pipe(src()).write(stale), AiState.ok);
    final done = (await store.load(stale.id))!;
    expect(done.pages, hasLength(editedLength));
    expect(done.aiPagesReady, isNotNull);
    expect(done.aiLayoutPending, isFalse);
  });

  test('an edit made while a retry fails survives the retry saves', () async {
    final p = pipe(src(), waitWindow: Duration.zero);
    final r = await pickRun(p);
    ai.onLayout = (_) => const AiFailed('network');
    expect(await p.write(r.book), AiState.failed);
    await p.finishProvisional(r.book);
    await p.deferLayout(r.book);
    final stale = r.book; // the resume timer's copy
    final edited = (await store.load(stale.id))!;
    edited.pages = edited.pages.sublist(0, edited.pages.length - 1);
    edited.provisionalEdited = true;
    await store.save(edited);
    expect(await p.write(stale), AiState.failed); // the retry fails and saves its own object
    await p.deferLayout(stale);
    final after = (await store.load(stale.id))!;
    expect(after.pages, hasLength(edited.pages.length));
    expect(after.provisionalEdited, isTrue);
  });

  test('a book received while a stale retry runs stays unlocked', () async {
    final p = pipe(src());
    final r = await pickRun(p);
    expect(await p.write(r.book), AiState.ok);
    r.book
      ..aiPickPending = true
      ..pickJob = 'jobX'
      ..pickSentIds = [r.book.pool.first.id];
    await store.save(r.book);
    final stale = (await store.load(r.book.id))!; // the timer's snapshot
    final live = (await store.load(r.book.id))!;
    expect(await unlockBookInStore(live, store), isTrue);
    expect(await p.resumePick(stale), isFalse);
    await p.deferPick(stale);
    await p.deferLayout(stale);
    expect(await p.write(stale), AiState.ok);
    final after = (await store.load(r.book.id))!;
    expect(after.unlocked, isTrue);
    expect(after.aiPickPending, isFalse);
  });

  test('an AI layout that keeps failing ends: after 6 tries the provisional book is final and can be received', () async {
    final p = pipe(src(), waitWindow: Duration.zero);
    final r = await pickRun(p);
    ai.onLayout = (_) => const AiFailed('network');
    expect(await p.write(r.book), AiState.failed);
    await p.finishProvisional(r.book);
    var tries = 0;
    while (r.book.aiLayoutPending && tries < 10) {
      await p.deferLayout(r.book);
      tries++;
    }
    expect(tries, inInclusiveRange(5, 7));
    expect(r.book.aiLayoutPending, isFalse);
    expect(r.book.job, isNull);
    expect(await unlockBookInStore(r.book, store), isTrue);
  });

  test('layout job: named before the call, polled until the plan; a restart only waits for the saved job', () async {
    final p = pipe(src());
    final r = await p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    ai.pendingFor = 2;
    expect(await p.write(r.book), AiState.ok);
    final job = ai.laidOut.first['job'] as String;
    expect(job, matches(RegExp(r'^j[A-Za-z0-9_-]{22}$')));
    expect(ai.polled.where((j) => j == job).length, 3); // pending, pending, plan
    expect(r.book.job, isNull); // done: nothing left to resume

    // the app was closed while the job ran: the book still names it
    final b = (await store.load('b1'))!
      ..stage = 'picked'
      ..job = job;
    await store.save(b);
    final started = ai.laidOut.map((x) => x['job']).toList();
    ai.polled.clear();
    expect(await p.write(b), AiState.ok);
    expect(ai.polled.first, job); // asked for the saved job first
    expect(ai.laidOut.map((x) => x['job']).where((j) => j == job).length, 1); // never started twice
    expect(ai.laidOut.length - started.length, lessThanOrEqualTo(1)); // at most the checkLayout retry
  });

  test('a job the server no longer has: resend start with the same name', () async {
    final p = pipe(src());
    final r = await p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    r.book.job = 'gone-1';
    expect(await p.write(r.book), AiState.ok);
    expect(ai.polled.first, 'gone-1');
    expect(ai.laidOut.first['job'], 'gone-1');
  });

  test('the editor leaves candidates out: they stay spare (not copied), only a must photo is added back', () async {
    final p = pipe(src());
    final r = await p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    final photos = [for (final x in r.book.picks) if (!x.id.startsWith('v')) x.id];
    r.book.mustInclude = {photos.last};
    ai.onLayout = (images) {
      final full = ai._plan(images, ai.lastCatalog) as AiOk;
      final pages = (full.body['pages'] as List).take(3).toList(); // cover + the first two: the rest left out
      return AiOk({...full.body, 'pages': pages});
    };
    expect(await p.write(r.book), AiState.ok);
    // the retry asks for the must photo only (and a book this short), never for the candidates left out
    final fix = (ai.laidOut.last['fix'] as List).join(' | ');
    expect(fix, contains('꼭 넣을 사진이 빠졌다: ${photos.last}'));
    expect(fix, isNot(contains(photos[5])));
    final placed = {for (final pg in r.book.pages) ...pg.ids};
    expect(placed, contains(photos.last));
    expect(r.book.spare, isNotEmpty);
    expect(r.book.spare.toSet().intersection(placed), isEmpty);
    expect({...placed, ...r.book.spare}, containsAll(r.book.picks.map((x) => x.id)));
  });

  test('resumed layout fix answer places missing ids without a third paid job', () async {
    final p = pipe(src());
    final r = await p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14),
        shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    var calls = 0;
    ai.onLayout = (images) {
      calls++;
      if (calls == 2) return const AiFailed('network');
      return const AiOk({'title': '제주', 'pages': []});
    };
    await p.write(r.book);
    expect(r.book.jobFix, isTrue);
    final fixJob = r.book.job!;
    ai.jobs[fixJob] = const AiOk({'title': '제주', 'pages': []});
    final saved = (await store.load('b1'))!;
    expect(await p.write(saved), AiState.ok);
    expect(ai.laidOut, hasLength(2));
    expect(saved.job, isNull);
    expect(saved.jobFix, isFalse);
  });

  test('rewrite a page: counts, stops at the cap', () async {
    final p = pipe(src());
    final r = await p.pick(from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), shots: trip(), inRange: 25, albums: 1, opts: BookOptions());
    await p.write(r.book);
    final i = r.book.pages.indexWhere((x) => x.text.values.any((t) => t.startsWith('캡션 ')));
    final key = r.book.pages[i].text.entries.firstWhere((e) => e.value.startsWith('캡션 ')).key;
    expect(await p.rewritePage(r.book, i, max: 2), AiState.ok);
    expect(r.book.pages[i].text[key], '물이 차갑다.');
    ai.onRewrite = const AiFailed('x');
    expect(await p.rewritePage(r.book, i, max: 2), AiState.failed);
    ai.onRewrite = const AiOk({'caption': '둘'});
    expect(await p.rewritePage(r.book, i, max: 2), AiState.ok);
    expect(await p.rewritePage(r.book, i, max: 2), isNull);
    expect(r.book.rewrites, 2);
  });
}
