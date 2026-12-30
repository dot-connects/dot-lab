// The book pipeline behind the screens: trip scan -> on-phone filtering -> /pick -> the user's review -> /write ->
// pages -> files. Every step saves the Book (books/<id>/book.json), so a restart resumes at the review.
// Device, AI and store are injected so the order and the failure paths are tested with fakes (test/pipeline_test.dart).
import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:isolate';
import 'dart:math' as math;
import 'dart:typed_data';

import 'package:image/image.dart' as img;

import 'ai/client.dart';
import 'book/store.dart';
import 'core/book.dart';
import 'core/book_layout.dart';
import 'core/candidates.dart';
import 'core/chapters.dart';
import 'core/default_cover.dart';
import 'core/place_caption.dart';
import 'core/toc.dart';
import 'core/edit.dart' show knownFont, swapPick, textScale;
import 'core/models.dart';
import 'core/paginate.dart';
import 'core/plan_check.dart';
import 'core/prefilter.dart';
import 'core/refdocs.dart';
import 'core/route.dart';
import 'core/scenes.dart';
import 'core/selection.dart';
import 'core/text_shape.dart';
import 'core/timeline.dart';
import 'device/gallery.dart' as g;

/// What the pipeline needs from the phone. PhoneSource (lib/book/phone_source.dart) is the real one.
abstract class Source {
  /// Photo / video counts per local day of [month] (calendar dots).
  Future<Map<DateTime, (int photos, int videos)>> monthCounts(DateTime month);
  Future<List<g.Album>> scan(DateTime from, DateTime to);
  /// JPEG with the long side = [long] (photo, or a video's poster).
  Future<Uint8List?> jpeg(String id, int long, {int quality = 80});
  /// Four scenes of a video (15/40/65/90 %), 512 px.
  Future<List<Uint8List>> videoFrames(String id);
  /// Whether the phone still has this item, without decoding it.
  Future<bool> exists(String id);
  Future<String?> trim(String id, int startMs, int endMs, String out);
  Future<String?> placeOf(double lat, double lng);
  /// The video's own file, for playing it on the review (null when the phone will not give it).
  Future<String?> videoFile(String id);
}

/// Test builds for tuning the picker (--dart-define=LAB=true): each pick keeps its previews and numbers in
/// `<cache>/lab`, and 설정 offers them as one zip. Off in store builds.
const kLab = bool.fromEnvironment('LAB');

/// The developer build (--dart-define=DEV_FREE=true, installs as 여행 한 권 개발 next to the store app): books are always free,
/// and nothing about this phone (free-book count, refunds) is sent to or counted by the Worker. Off in store builds.
const kDevFree = bool.fromEnvironment('DEV_FREE');

/// Where a LAB build keeps the last pick's previews and numbers (emptied when a new trip is scanned).
Future<Directory> labDir(Directory cache) async => Directory('${cache.path}/lab');

/// The final look's images (photos at [finalPx] + 4 scenes per video + note photos): ~2.6x the book's photos.
const maxAiImages = 128;
const finalPx = 384;
/// The first look: at most this many small previews, [scoutBatch] per request, all requests at once.
const maxScout = 480, scoutBatch = 80;
/// Videos: up to [maxScoutVideos] clips get a poster look; [maxFinalVideos] go to the final look (4 scenes each).
const maxScoutVideos = 80, maxFinalVideos = 6;
const _chunk = 48;
const sceneAt = [.15, .40, .65, .90];

class PickProgress {
  final int inRange, albums, albumPhotos;
  final int blurDark, similar, capture, sent;
  final int measured, toMeasure; // photos looked at so far / to look at (the phone's own pass, before the AI)
  final int? picked;
  final int must;
  final List<String> sample; // up to 160 photo ids spread over the trip, time order (the picking mosaic)
  final List<String> sentIds; // sent to the AI, time order
  final Set<String>? pickedIds;
  final int scoutTotal, scouted; // the first look: photos in it / tagged so far
  final List<String> found; // what the picking found so far, newest last ("가장 많이 찍은 곳 · 성산일출봉 214장")
  const PickProgress({
    required this.inRange,
    required this.albums,
    required this.albumPhotos,
    this.blurDark = 0,
    this.similar = 0,
    this.capture = 0,
    this.sent = 0,
    this.measured = 0,
    this.toMeasure = 0,
    this.picked,
    this.must = 0,
    this.sample = const [],
    this.sentIds = const [],
    this.pickedIds,
    this.scoutTotal = 0,
    this.scouted = 0,
    this.found = const [],
  });
  PickProgress copyWith(
          {int? blurDark,
          int? similar,
          int? capture,
          int? sent,
          int? measured,
          int? toMeasure,
          int? picked,
          List<String>? sentIds,
          Set<String>? pickedIds,
          int? scoutTotal,
          int? scouted,
          List<String>? found}) =>
      PickProgress(
        inRange: inRange,
        albums: albums,
        albumPhotos: albumPhotos,
        blurDark: blurDark ?? this.blurDark,
        similar: similar ?? this.similar,
        capture: capture ?? this.capture,
        sent: sent ?? this.sent,
        measured: measured ?? this.measured,
        toMeasure: toMeasure ?? this.toMeasure,
        picked: picked ?? this.picked,
        must: must,
        sample: sample,
        sentIds: sentIds ?? this.sentIds,
        pickedIds: pickedIds ?? this.pickedIds,
        scoutTotal: scoutTotal ?? this.scoutTotal,
        scouted: scouted ?? this.scouted,
        found: found ?? this.found,
      );
}

enum AiState { ok, off, failed }

/// Where a book being made is, for the making screen (real steps, no timer): previews made (done/total), the AI editor
/// at work (its second pass when the first had problems), the files copied in.
enum WriteStage { previews, editor, fixing, files }

AiState stateOf(AiResult r) => switch (r) { AiOk() => AiState.ok, AiOff() => AiState.off, AiFailed() => AiState.failed };

class PickResult {
  final Book book;
  final List<(String, String)> ask;
  final AiState ai;
  const PickResult(this.book, this.ask, this.ai);
}

/// A note the user added: text pieces (by day) or a handwriting photo.
class NoteInput {
  final List<RefPiece> pieces;
  final Uint8List? image;
  const NoteInput({this.pieces = const [], this.image});
}

String fileId(String id) => id.replaceAll(RegExp(r'[^\w-]'), '_');
String _localIso(DateTime t) => t.toIso8601String().substring(0, 16);

/// How long a pick or layout job is waited for.
const _pollWindow = Duration(minutes: 25);

/// Wait before the next /result ask: [base] for the first minute, 2x until minute 5, then 4x (5 s / 10 s / 20 s).
Duration pollDelay(Duration base, Duration elapsed) => elapsed < const Duration(minutes: 1)
    ? base
    : elapsed < const Duration(minutes: 5)
        ? base * 2
        : base * 4;

class Pipeline {
  final Source src;
  final AiClient ai;
  final BookStore store;
  final Future<String> Function(String theme) layoutsJson; // assets/book/themes/<t>/layouts.json
  final String Function() newId;
  final Duration poll; // how often a running pick or layout job is asked for its result
  final Duration waitWindow;
  /// A gifted book's clips are cut from the clip file it came with (no original video on this phone): by path.
  final Future<List<Uint8List>> Function(String path)? fileFrames;
  final Future<String?> Function(String path, int startMs, int endMs, String out)? fileTrim;
  final _places = <String, String?>{};

  Pipeline(
      {required this.src,
      required this.ai,
      required this.store,
      required this.layoutsJson,
      String Function()? newId,
      this.poll = const Duration(seconds: 5),
      this.fileFrames,
      this.fileTrim,
      this.waitWindow = _pollWindow})
      : newId = newId ?? (() => DateTime.now().millisecondsSinceEpoch.toString());

  /// The phone's previews, never throwing: a broken clip or file is just missing (11-28 review: one bad GoPro clip
  /// stopped the whole picking with the "making" notification left on).
  Future<Uint8List?> _jpeg(String id, int long, {int quality = 80}) async {
    try {
      return await src.jpeg(id, long, quality: quality);
    } catch (_) {
      return null;
    }
  }

  // a video's scenes are asked for up to 5 times in one run (look, final look, previews, existence, still), each a
  // native decode: keep them by id (~160 KB a clip, capped). Failures and empty answers are not kept.
  final _frameCache = <String, List<Uint8List>>{};

  Future<List<Uint8List>> _frames(String id) async {
    final hit = _frameCache[id];
    if (hit != null) return hit;
    try {
      final fs = await src.videoFrames(id);
      if (fs.isNotEmpty) {
        if (_frameCache.length >= 120) _frameCache.remove(_frameCache.keys.first);
        _frameCache[id] = fs;
      }
      return fs;
    } catch (_) {
      return const [];
    }
  }

  Future<String?> _place(double lat, double lng) async {
    final k = '${lat.toStringAsFixed(2)},${lng.toStringAsFixed(2)}';
    if (_places.containsKey(k)) return _places[k];
    return _places[k] = await src.placeOf(lat, lng);
  }

  // ----- /pick -----

  /// Measure, filter and send. [shots] = the chosen albums' trip shots; [inRange] = every album's count.
  Future<PickResult> pick({
    String? bookId,
    String? purchaseToken,
    required DateTime from,
    required DateTime to,
    required List<Shot> shots,
    required int inRange,
    required int albums,
    required BookOptions opts,
    Set<String> must = const {},
    List<NoteInput> notes = const [],
    Timeline? timeline,
    void Function(PickProgress)? onProgress,
    Directory? lab, // test builds (LAB=true): keep each 256 px preview + a shot table + timings here
  }) async {
    final clock = Stopwatch()..start(), times = <String, int>{};
    void lap(String k) => times[k] = clock.elapsedMilliseconds;
    if (lab != null) await Directory('${lab.path}/thumbs').create(recursive: true);
    final byId = {for (final s in shots) s.id: s}; // one shot can sit in two albums on other platforms
    final all = byId.values.toList();
    final thumbs256 = <String, Uint8List>{}; // measure step -> scout step; dropped once the scout is done
    // only photos are measured (videos and screen captures are never judged by sharpness); a moment with very many
    // shots is thinned evenly in its own time first (40 + 6 per sqrt of its shots), so a huge trip stays quick
    final look = [for (final (i, s) in all.indexed) if (!s.isVideo && !isScreenshot(s)) i];
    final measuredIdx = [
      for (final m in momentsBy<int>(look, (i) => all[i].utc, (i) => all[i].lat == null || all[i].lng == null ? null : (all[i].lat!, all[i].lng!)))
        for (var k = 0, n = math.min(m.length, (40 + 6 * math.sqrt(m.length)).round()); k < n; k++) m[k * m.length ~/ n],
    ]..sort();
    var p = PickProgress(
      inRange: inRange,
      albums: albums,
      albumPhotos: all.length,
      must: must.length,
      toMeasure: measuredIdx.length,
      sample: [for (var k = 0; k < math.min(160, look.length); k++) all[look[k * look.length ~/ math.min(160, look.length)]].id],
    );
    onProgress?.call(p);

    // 256 px thumbnails, fetched [_chunk] at a time; each chunk is measured off the UI isolate while the next loads
    const none = (sharp: 0.0, luma: 128.0, dhash: 0);
    final m = List<({double sharp, double luma, int dhash})>.filled(all.length, none);
    final skipped = {for (final i in look) i}..removeAll(measuredIdx);
    var done = 0;
    Future<void>? measuring;
    for (var at = 0; at < measuredIdx.length; at += _chunk) {
      final part = measuredIdx.sublist(at, math.min(at + _chunk, measuredIdx.length));
      final thumbs = await Future.wait([for (final i in part) _jpeg(all[i].id, 256, quality: 70)]);
      for (final (k, i) in part.indexed) {
        if (thumbs[k] != null && thumbs256.length < 1500) thumbs256[all[i].id] = thumbs[k]!;
      }
      if (lab != null) {
        await Future.wait([
          for (final (k, i) in part.indexed)
            if (thumbs[k] != null) File('${lab.path}/thumbs/${fileId(all[i].id)}.jpg').writeAsBytes(thumbs[k]!),
        ]);
      }
      await measuring;
      measuring = _measureAll(thumbs).then((r) {
        for (final (k, i) in part.indexed) {
          m[i] = r[k];
        }
        done += part.length;
        onProgress?.call(p = p.copyWith(measured: done));
      });
    }
    await measuring;

    // place names: each distinct ~1 km cell once, all at the same time
    (double, double)? at(Shot s) {
      if (s.lat != null && s.lng != null) return (s.lat!, s.lng!);
      final v = timeline == null ? null : visitAt(timeline, s.utc);
      return v == null || v.name != null ? null : (v.lat, v.lng);
    }

    final cells = <String, (double, double)>{};
    for (final s in all) {
      final c = at(s);
      if (c != null) cells.putIfAbsent('${c.$1.toStringAsFixed(2)},${c.$2.toStringAsFixed(2)}', () => c);
    }
    lap('measured');
    await Future.wait([for (final (la, ln) in cells.values) _place(la, ln)]);
    lap('places');

    final photos = all.where((s) => !s.isVideo).toList();
    final cands = <Candidate>[];
    for (var i = 0; i < all.length; i++) {
      final s = all[i];
      String? place;
      if (s.lat != null && s.lng != null) {
        place = await _place(s.lat!, s.lng!);
      } else if (timeline != null) {
        final v = visitAt(timeline, s.utc);
        if (v != null) place = v.name ?? await _place(v.lat, v.lng);
      }
      cands.add(Candidate(s, sharp: m[i].sharp, luma: m[i].luma, dhash: m[i].dhash, place: place, local: localOf(s, photos)));
    }
    final skippedIds = {for (final i in skipped) all[i].id};

    final mustC = cands.where((c) => must.contains(c.id) && (!c.shot.isVideo || opts.extras.contains('video'))).take(10).toList();
    final free = cands.where((c) => !must.contains(c.id)).toList();
    final vids = opts.extras.contains('video') ? free.where((c) => c.shot.isVideo).toList() : <Candidate>[];
    final shotsOnly = free.where((c) => !c.shot.isVideo && !isScreenshot(c.shot)).toList();
    final capture = free.length - vids.length - shotsOnly.length;
    final good = shotsOnly.where((c) => !skippedIds.contains(c.id) && !isBad(c)).toList();
    final thinnedFree = shotsOnly.where((c) => skippedIds.contains(c.id)).length; // must ids are not counted here
    final blurDark = math.max(0, shotsOnly.length - thinnedFree - good.length);

    // the trip as moments over every photo: the shots taken in a moment say how much that place mattered
    final photoCands = [...shotsOnly, ...mustC.where((c) => !c.shot.isVideo)];
    final moments = momentsBy(photoCands, (c) => c.local, posOf);
    final momentOf = <String, int>{}, momentSize = <int, int>{};
    for (final (i, m) in moments.indexed) {
      momentSize[i] = m.length;
      for (final c in m) {
        momentOf[c.id] = i;
      }
    }
    // per moment: same-frame bursts become one frame, pose series stay whole
    final keepIds = {for (final c in good) c.id, for (final c in mustC) c.id};
    final frames = <List<Candidate>>[], series = <String, int>{};
    for (final m in moments) {
      final r = collapse([for (final c in m) if (keepIds.contains(c.id)) c], firstSeries: series.values.fold(0, math.max) + 1, must: must);
      frames.add(r.frames);
      series.addAll(r.series);
    }
    final goodIds = {for (final c in good) c.id};
    final kept = frames.fold(0, (n, f) => n + f.where((c) => goodIds.contains(c.id)).length);
    final similar = math.max(0, good.length - kept) + thinnedFree;
    final found = <String>[];
    if (moments.isNotEmpty) {
      final top = moments.reduce((a, x) => x.length > a.length ? x : a);
      final place = scenesOf(top).firstOrNull?.place ?? '';
      found.add('가장 많이 찍은 곳 · ${place.isNotEmpty ? place : '${top.first.local.month}월 ${top.first.local.day}일 ${top.first.local.hour}시쯤'} ${fmtCount(top.length)}장');
    }
    final nSeries = series.values.toSet().length;
    if (nSeries > 0) found.add('포즈만 다른 연속 사진 $nSeries묶음');
    final wide = shortlist(frames, [for (final m in moments) m.length], series, maxScout, must: must);
    p = p.copyWith(blurDark: blurDark, similar: similar, capture: capture, scoutTotal: wide.length, found: [...found]);
    onProgress?.call(p);
    lap('shortlist');

    // the first, wide look: small previews in batches at once; a small model tags each one
    final tags = <String, Tag>{};
    final tops = <(String, int)>[]; // each batch's phrase for its main scenes, with how many it marked
    final pickJobs = File('${store.root.path}/pick-jobs.json');
    final pickKey = jsonEncode([ymd(from), ymd(to), opts.toJson(), [...must]..sort()]);
    final savedJobs = await pickJobs.exists() ? (jsonDecode(await pickJobs.readAsString()) as Map).cast<String, dynamic>() : <String, dynamic>{};
    final saved = savedJobs[pickKey] as Map?;
    if (saved != null) {
      for (final e in (saved['tags'] as Map).entries) {
        final t = e.value as Map;
        tags[e.key as String] = Tag(t['kind'] as String, t['people'] as int, t['score'] as int, t['eyes'] as bool, t['hl'] as int);
      }
      for (final t in saved['tops'] as List) { tops.add((t[0] as String, t[1] as int)); }
    }
    var scouted = 0;
    // videos are looked at too (11-28: the diving was in 175 GoPro clips the look never saw): 3-60 s clips spread over
    // their own moments, one poster frame each, as batches of their own
    final clips = vids.where((c) => c.shot.durationMs >= 3000 && c.shot.durationMs <= 60000).toList();
    final clipMoments = momentsBy(clips, (c) => c.local, posOf);
    final clipRoom = slots([for (final m in clipMoments) m.length], [for (final m in clipMoments) m.length], maxScoutVideos);
    final wideVids = [for (final (i, m) in clipMoments.indexed) ...spread(m, clipRoom[i])];
    final clipMomentOf = {for (final (i, m) in clipMoments.indexed) for (final c in m) c.id: i};
    if (wideVids.isNotEmpty) p = p.copyWith(scoutTotal: wide.length + wideVids.length);
    Future<void> look1(List<Candidate> batch) async {
      final ims = <AiImage>[], ids = <String>[];
      for (final c in batch) {
        final j = thumbs256[c.id] ?? await _jpeg(c.id, 256, quality: 70);
        if (j == null) continue;
        ims.add(AiImage(c.id, j));
        ids.add(c.id);
      }
      if (ims.isNotEmpty) {
        final r = await ai.scout(ims, [for (final c in batch) _aiShot(c, scene: momentOf[c.id] ?? clipMomentOf[c.id] ?? -1)], opts: opts.toJson());
        if (r is AiOk) {
          final got = parseScout(r.body, ids);
          tags.addAll(got.tags);
          final marked = got.tags.values.where((t) => t.hl == 2).length;
          if (got.top.isNotEmpty && marked > 0) tops.add((got.top, marked));
        }
      }
      scouted += batch.length;
      onProgress?.call(p = p.copyWith(scouted: scouted));
    }

    if (saved == null) {
      await Future.wait([
        for (var k = 0; k < wide.length; k += scoutBatch) look1(wide.sublist(k, math.min(k + scoutBatch, wide.length))),
        for (var k = 0; k < wideVids.length; k += scoutBatch) look1(wideVids.sublist(k, math.min(k + scoutBatch, wideVids.length))),
      ]);
    }
    thumbs256.clear();
    lap('scout');
    if (tags.isNotEmpty) {
      int n(String k) => tags.values.where((t) => t.kind == k).length;
      final bits = [
        if (n('같이') > 0) '같이 찍은 사진 ${n('같이')}장',
        if (n('음식') > 0) '음식 ${n('음식')}장',
        if (n('명소') > 0) '명소 ${n('명소')}장',
        if (n('동물') + n('신기') > 0) '동물·신기한 장면 ${n('동물') + n('신기')}장',
      ];
      if (bits.isNotEmpty) found.add(bits.join(' · '));
      final mains = tags.values.where((t) => t.hl == 2).length;
      if (mains > 0 && tops.isNotEmpty) {
        final best = tops.reduce((a, b) => b.$2 > a.$2 ? b : a);
        found.add('이 여행의 주인공 장면 · ${best.$1} 외 $mains장');
      }
    }

    // the finalists by the recipe, then the final look at a larger size
    final target = lengthTarget[opts.length] ?? 32;
    // videos for the final look: the main scenes first, then the best, one per clip moment before any second; at most
    // [maxFinalVideos] (4 of them main scenes); without tags, evenly over the trip
    List<Candidate> chooseClips() {
      // nothing tagged (or no 3-60 s clips at all): evenly over the trip, any length, as before
      if (!wideVids.any((c) => tags.containsKey(c.id))) {
        return capEvenly(wideVids.isEmpty ? vids : wideVids, maxFinalVideos).take(maxFinalVideos).toList();
      }
      final ok = wideVids.where((c) => (tags[c.id]?.score ?? 0) > 1).toList()
        ..sort((a, b) {
          final ta = tags[a.id] ?? const Tag('기타', 0, 3, false), tb = tags[b.id] ?? const Tag('기타', 0, 3, false);
          return tb.hl != ta.hl ? tb.hl.compareTo(ta.hl) : tb.score.compareTo(ta.score);
        });
      final out = <Candidate>[], used = <int>{};
      var mainN = 0;
      for (final pass in [0, 1]) {
        for (final c in ok) {
          if (out.length >= maxFinalVideos || out.contains(c)) continue;
          final m = clipMomentOf[c.id] ?? -1, main = tags[c.id]?.hl == 2;
          if (pass == 0 && used.contains(m)) continue;
          if (main && mainN >= 4) continue;
          out.add(c);
          used.add(m);
          if (main) mainN++;
        }
      }
      return out;
    }

    final sentVids = chooseClips();
    final refImages = [for (final n in notes) if (n.image != null) n.image!];
    // must videos come on top of the chosen ones: their scenes count against the same images
    final mustVids = mustC.where((c) => c.shot.isVideo).length;
    final room = math.max(0, maxAiImages - (sentVids.length + mustVids) * sceneAt.length - refImages.length);
    final fin = finalists(wide, tags, momentOf, momentSize, series, math.min(room, (target * 2.6).round()), must: must, people: opts.people);
    final ranked = [...fin]..sort((a, b) {
        final d = (tags[b.id]?.score ?? 3) - (tags[a.id]?.score ?? 3);
        return d != 0 ? d : b.sharp.compareTo(a.sharp);
      });
    final sent = (saved == null ? {...fin, ...sentVids, ...mustC}.toList()
        : [for (final id in saved['sentIds'] as List) if (cands.any((c) => c.id == id)) cands.firstWhere((c) => c.id == id)])
      ..sort((a, b) => a.local.compareTo(b.local));
    final sentIds = {for (final c in sent) c.id};
    // the main scenes' share, told to the final look as "about N, at most M" (photos and videos together)
    final share = highlightShare(tags.values.where((t) => t.hl == 2).length, tags.length);
    final highlights = share == 0 || tops.isEmpty
        ? null
        : <String, Object>{
            'lines': [for (final (t, n) in tops) {'top': t, 'n': n}],
            // never more than the marked ones that actually go to the final look
            'n': math.min((target * share).round(), sent.where((c) => tags[c.id]?.hl == 2).length),
            'm': target ~/ 3,
          };
    p = p.copyWith(sent: sent.length, sentIds: [for (final c in sent) if (!c.shot.isVideo) c.id], found: [...found]);
    onProgress?.call(p);

    final images = <AiImage>[];
    for (final c in sent) {
      if (c.shot.isVideo) {
        final fs = await _frames(c.id);
        for (var i = 0; i < fs.length && i < sceneAt.length; i++) {
          images.add(AiImage(c.id, fs[i], atMs: (c.shot.durationMs * sceneAt[i]).round()));
        }
      } else {
        final j = await _jpeg(c.id, finalPx);
        if (j != null) images.add(AiImage(c.id, j));
      }
    }
    for (final (i, r) in refImages.indexed) {
      images.add(AiImage('ref${i + 1}', r));
    }
    final noteList = _notes(notes);
    final recommended = recommendTheme(byDay(sent), hasDiaryNotes: noteList.isNotEmpty);
    lap('previews');
    AiShot shot(Candidate c) => _aiShot(c,
        tag: tags[c.id]?.kind ?? '',
        people: tags[c.id]?.people ?? 0,
        busy: momentSize[momentOf[c.id]] ?? 0,
        series: series[c.id] ?? 0,
        hl: tags[c.id]?.hl ?? 0);
    assert(images.length <= maxAiImages, 'final look over its image cap');
    var pickJob = saved == null ? _jobName() : saved['job'] as String;
    savedJobs[pickKey] = saved ?? {
      'job': pickJob, 'sentIds': sent.map((c) => c.id).toList(),
      'tags': {for (final e in tags.entries) e.key: {'kind': e.value.kind, 'people': e.value.people,
        'score': e.value.score, 'eyes': e.value.eyes, 'hl': e.value.hl}},
      'tops': [for (final t in tops) [t.$1, t.$2]],
    };
    await pickJobs.parent.create(recursive: true);
    await pickJobs.writeAsString(jsonEncode(savedJobs), flush: true);
    final pickDeadline = DateTime.now().add(waitWindow);
    var notifiedRetry = false;
    Future<AiResult> startPick() => ai.pick(images, [for (final c in sent) shot(c)], job: pickJob, paid: purchaseToken,
        notes: noteList, opts: opts.toJson(), mustInclude: [for (final c in mustC) c.id], target: target, highlights: highlights,
        onRetry: () {
          if (notifiedRetry) return;
          notifiedRetry = true;
          p = p.copyWith(found: [...p.found, '연결이 불안정해서 다시 붙이는 중이에요']);
          onProgress?.call(p);
        });
    AiResult r = saved != null ? await _pollResult(pickJob, pickDeadline) : await _until(startPick(), pickDeadline);
    if (r is AiFailed && r.why == 'none') r = await _until(startPick(), pickDeadline);
    var restarts = 0;
    while (r is! AiOff && (r is AiFailed || r is AiOk && r.body['status'] == 'pending') && DateTime.now().isBefore(pickDeadline)) {
      if (r is AiFailed && r.terminal) {
        // a failed job never answers again: start a new one, paced and at most twice (each job takes a day slot);
        // a 4xx would fail the same way every time
        if (!restartablePick(r) || restarts >= 2) break;
        restarts++;
        await Future<void>.delayed(pollDelay(poll, waitWindow - pickDeadline.difference(DateTime.now())));
        pickJob = _jobName();
        (savedJobs[pickKey] as Map)['job'] = pickJob;
        await pickJobs.writeAsString(jsonEncode(savedJobs), flush: true);
        r = await _until(startPick(), pickDeadline);
      } else {
        await Future<void>.delayed(pollDelay(poll, waitWindow - pickDeadline.difference(DateTime.now())));
        r = await _pollResult(pickJob, pickDeadline);
        if (r is AiFailed && r.why == 'none') r = await _until(startPick(), pickDeadline);
      }
    }
    // still pending at the deadline is no answer either: keep the job and resume it later
    if (r is AiOk && r.body['status'] == 'pending') r = const AiFailed('pending_timeout');
    // no answer: the recipe's own order is the book (best first), as many as the length asks for
    // no answer: the recipe once more at the book's own size (main scenes and kinds kept), then its best first
    BookPlan fallback() {
      final book = finalists(fin, tags, momentOf, momentSize, series, target, must: must, people: opts.people);
      final order = [...book]..sort((a, b) => ranked.indexOf(a).compareTo(ranked.indexOf(b)));
      return fallbackPlan({...mustC, ...order, ...sentVids.take(maxPickVideos)}.toList(), opts,
          theme: recommended, must: sentIds.intersection(must), ranked: true, limit: target);
    }
    final plan = r is AiOk
        ? checkPick(r.body, sent, opts, recommended: recommended, must: sentIds.intersection(must), fallback: fallback)
        : fallback();

    final picks = plan.picks;
    // the person's theme (chosen before picking, operator 11-27) wins over the AI's suggestion
    final want = opts.theme ?? plan.theme;
    final theme = await _hasTheme(want) ? want : 'a';
    final book = Book(
      id: bookId ?? newId(),
      purchaseToken: purchaseToken,
      paid: purchaseToken != null,
      from: from,
      to: to,
      opts: opts,
      theme: theme,
      pool: cands,
      picks: picks,
      clips: plan.clips,
      coverType: 2,
      pickLines: plan.chapterLines,
      mustInclude: must,
      cover: plan.covers.firstOrNull ?? _bestPhoto(picks, {for (final c in cands) c.id: c}),
      groups: plan.groups,
      aiPickPending: r is! AiOk && r is! AiOff,
      pickJob: r is! AiOk && r is! AiOff ? pickJob : null,
      pickSentIds: r is! AiOk && r is! AiOff ? [for (final c in sent) c.id] : const [],
    );
    lap('ai');
    await store.save(book); // the answer is kept at once: a crash after this never pays twice
    if (book.aiPickPending) await deferPick(book);
    savedJobs.remove(pickKey);
    await pickJobs.writeAsString(jsonEncode(savedJobs), flush: true);
    if (lab != null) {
      final picked = {for (final x in picks) x.id: x}, wideIds = {for (final x in wide) x.id};
      await File('${lab.path}/pick.json').writeAsString(jsonEncode({
        'from': ymd(from),
        'to': ymd(to),
        'opts': opts.toJson(),
        'ai': stateOf(r).name,
        if (r is AiFailed) 'aiError': r.why,
        'ms': times,
        'counts': {
          'all': all.length, 'measured': measuredIdx.length, 'blurDark': blurDark, 'similar': similar, 'capture': capture,
          'moments': moments.length, 'series': nSeries, 'shortlist': wide.length, 'tagged': tags.length, 'sent': sent.length, 'picked': picks.length,
        },
        'groups': [for (final (k, ids) in plan.groups) {'kind': k, 'ids': ids}],
        'tops': [for (final (t, n) in tops) {'top': t, 'n': n}],
        'highlights': highlights,
        'wideVideos': [for (final c in wideVids) c.id],
        'covers': plan.covers,
        'shots': [
          for (final c in cands)
            {
              ...c.toJson(),
              'file': fileId(c.id),
              'shot_ms': c.shot.utc.millisecondsSinceEpoch,
              'screenshot': isScreenshot(c.shot),
              'sent': sentIds.contains(c.id),
              'moment': momentOf[c.id],
              if (series[c.id] != null) 'series': series[c.id],
              'wide': wideIds.contains(c.id),
              if (tags[c.id] != null) 'tag': tags[c.id]!.toJson(),
              if (picked[c.id] != null) 'pick': picked[c.id]!.toJson(),
            },
        ],
      }));
    }
    onProgress?.call(p.copyWith(picked: picks.length, pickedIds: {for (final x in picks) x.id}, found: [...found]));
    return PickResult(book, plan.ask, stateOf(r));
  }

  /// Continue a phone-picked book from its original idempotent AI pick job.
  Future<bool> resumePick(Book b) async {
    if (!b.aiPickPending || b.pickJob == null) return false;
    final sent = [for (final id in b.pickSentIds) ...b.pool.where((c) => c.id == id)];
    if (sent.isEmpty) return false;
    var r = await ai.result(b.pickJob!);
    final live = await store.load(b.id);
    if (live != null && (live.unlocked || !live.aiPickPending)) return false; // received or settled meanwhile
    // AiOff: that job ended while the AI was refusing; asked again under its own name it would answer the same for a day
    if (r is AiOff || r is AiFailed && (r.why == 'none' || r.terminal && restartablePick(r))) {
      if (r is AiOff || r is AiFailed && r.why != 'none') b.pickJob = _jobName();
      await _save(b);
      final images = <AiImage>[];
      for (final c in sent) {
        if (c.shot.isVideo) {
          final frames = await _frames(c.id);
          for (final (i, frame) in frames.take(sceneAt.length).indexed) {
            images.add(AiImage(c.id, frame, atMs: (c.shot.durationMs * sceneAt[i]).round()));
          }
        } else {
          final jpg = await _jpeg(c.id, finalPx);
          if (jpg != null) images.add(AiImage(c.id, jpg));
        }
      }
      r = await ai.pick(images, [for (final c in sent) _aiShot(c)], job: b.pickJob!, paid: b.purchaseToken,
          opts: b.opts.toJson(), mustInclude: b.mustInclude.toList(), target: lengthTarget[b.opts.length] ?? 32);
    }
    if (r is! AiOk || r.body['status'] == 'pending' || r.body['picks'] is! List || (r.body['picks'] as List).length < 5) return false;
    final plan = checkPick(r.body, sent, b.opts, recommended: b.theme, must: b.mustInclude);
    if (b.pages.isEmpty) {
      b.picks = plan.picks;
      b.clips = plan.clips;
      b.pickLines = plan.chapterLines;
      b.groups = plan.groups;
      b.cover = plan.covers.firstOrNull ?? _bestPhoto(plan.picks, _pool(b));
    } else {
      b.aiPicksReady = plan.picks;
    }
    b.aiPickPending = false;
    b.pickJob = null;
    b.pickSentIds = const [];
    if (!b.aiLayoutPending) { b.pendingAttempts = 0; b.nextPendingAt = null; }
    await _save(b);
    return true;
  }

  Future<void> acceptAiPicks(Book b) async {
    final picks = b.aiPicksReady;
    if (picks == null) return;
    b.picks = picks;
    b.aiPicksReady = null;
    b.job = null;
    b.jobFix = false;
    b.aiLayoutPending = true;
    b.stage = 'picked';
    await finish(b);
    await store.save(b);
  }


  // ----- the user's review (each change is saved) -----

  Map<String, Candidate> _pool(Book b) => {for (final c in b.pool) c.id: c};

  /// [chosen] = "a|b" -> kept id; unanswered pairs keep the higher score.
  Future<void> applyPairs(Book b, List<(String, String)> ask, Map<String, String> chosen) async {
    final p = resolveAsk(BookPlan(titles: const [], theme: b.theme, picks: b.picks, ask: ask, clips: b.clips), chosen, keep: {...b.mustInclude, ?b.cover});
    b
      ..picks = p.picks
      ..clips = p.clips;
    if (!b.picks.any((x) => x.id == b.cover)) b.cover = _bestPhoto(b.picks, _pool(b));
    await store.save(b);
  }

  /// Picked candidates by trip day, time order.
  List<(DateTime, List<Candidate>)> picksByDay(Book b) {
    final pool = _pool(b);
    final out = <String, List<Candidate>>{};
    for (final p in b.picks) {
      final c = pool[p.id];
      if (c != null) out.putIfAbsent(tripDay(c.local), () => []).add(c);
    }
    final days = out.keys.toList()..sort();
    return [for (final d in days) (DateTime.parse(d), out[d]!..sort((a, x) => a.local.compareTo(x.local)))];
  }

  /// What can take photo [id]'s place: the same scene, then the same day (core/candidates.dart candidatesFor).
  List<Candidate> alternatives(Book b, String id) {
    final r = candidatesFor(b, id);
    return [...r.sameScene, ...r.sameDay];
  }

  Future<void> swap(Book b, String oldId, String newId) async {
    b.picks = [for (final p in b.picks) p.id == oldId ? Pick(newId, '', p.score) : p];
    // a video swapped for another keeps a clip: its opening seconds until the person picks a scene
    final old = b.clips.where((c) => c.id == oldId).firstOrNull, nv = _pool(b)[newId];
    if (old != null) {
      b.clips = [
        for (final c in b.clips) if (c.id != oldId) c,
        if (nv != null && nv.shot.isVideo) Clip(newId, 0, clipEnd(0, old.endMs - old.startMs, nv.shot.durationMs)),
      ];
    }
    if (b.cover == oldId) b.cover = newId;
    b.mustInclude.remove(oldId);
    await store.save(b);
  }

  Future<void> remove(Book b, String id) async {
    b.picks = [for (final p in b.picks) if (p.id != id) p];
    b.clips = [for (final c in b.clips) if (c.id != id) c];
    b.mustInclude.remove(id);
    if (b.cover == id) b.cover = _bestPhoto(b.picks, _pool(b));
    await store.save(b);
  }

  /// The person chose where a video's clip starts (one of its four scenes); the clip keeps its length.
  Future<void> setClipStart(Book b, String id, int startMs) async {
    final c = b.clips.where((x) => x.id == id).firstOrNull, v = _pool(b)[id];
    if (v == null || !v.shot.isVideo) return;
    final len = c == null ? 4000 : c.endMs - c.startMs, dur = v.shot.durationMs;
    final s = startMs.clamp(0, dur - len < 0 ? 0 : dur - len);
    b.clips = [for (final x in b.clips) if (x.id != id) x, Clip(id, s, clipEnd(s, len, dur))];
    await store.save(b);
  }

  /// 다듬기 changed the range of these videos: the old cut files go and [_copyMedia] cuts them again.
  Future<void> recutClips(Book b, Set<String> ids) async {
    final dir = store.dir(b.id);
    for (final id in ids) {
      final v = File('${dir.path}/vid/${fileId(id)}.mp4');
      if (b.gifted) {
        // cut from the clip the gift came with; a failed cut keeps the old file
        final orig = File('${dir.path}/vid/${fileId(id)}.orig.mp4'), clip = b.clips.where((c) => c.id == id).firstOrNull;
        if (clip == null || !await orig.exists() || fileTrim == null) continue;
        final tmp = '${v.path}.part';
        try {
          if (await fileTrim!(orig.path, clip.startMs, clip.endMs, tmp) != null && await File(tmp).exists()) {
            if (await v.exists()) await v.delete();
            await File(tmp).rename(v.path);
          }
        } catch (_) {
          if (await File(tmp).exists()) await File(tmp).delete();
        }
        continue;
      }
      if (await v.exists()) await v.delete();
    }
    if (!b.gifted) await _copyMedia(b, ids);
  }

  /// Scene frames of video [id] of [b]: a gifted book's come from its own clip file.
  Future<List<Uint8List>> framesOf(Book b, String id) async {
    if (!b.gifted) return _frames(id);
    final orig = File('${store.dir(b.id).path}/vid/${fileId(id)}.orig.mp4');
    if (!await orig.exists() || fileFrames == null) return const [];
    final key = 'gift:${orig.path}', hit = _frameCache[key];
    if (hit != null) return hit; // a card that mounts again must not decode the four frames again
    try {
      final fs = await fileFrames!(orig.path);
      if (fs.isNotEmpty) {
        if (_frameCache.length >= 120) _frameCache.remove(_frameCache.keys.first);
        _frameCache[key] = fs;
      }
      return fs;
    } catch (_) {
      return const [];
    }
  }

  /// The file to preview video [id] of [b] from.
  Future<String?> videoFileOf(Book b, String id) async {
    if (!b.gifted) return videoFile(id);
    final orig = File('${store.dir(b.id).path}/vid/${fileId(id)}.orig.mp4');
    return await orig.exists() ? orig.path : null;
  }

  Future<String?> videoFile(String id) async {
    try {
      return await src.videoFile(id);
    } catch (_) {
      return null;
    }
  }

  /// A video's four scenes (15/40/65/90 % of its length).
  Future<List<Uint8List>> frames(String id) => _frames(id);

  Future<void> setCover(Book b, String id) async {
    b.cover = id;
    await store.save(b);
  }

  /// 꼭 넣기 on a picked photo: the editor may leave the others out, never these.
  Future<void> setMust(Book b, String id, bool on) async {
    b.mustInclude = {...b.mustInclude.where((x) => x != id), if (on) id};
    await store.save(b);
  }

  /// [직접 더하기] on a day: its usable photos that are not picked yet, in time order.
  List<Candidate> addable(Book b, DateTime day) {
    final picked = {for (final p in b.picks) p.id};
    final d = ymd(day);
    final xs = b.pool.where((x) => !picked.contains(x.id) && !x.shot.isVideo && !isBad(x) && !isScreenshot(x.shot) && tripDay(x.local) == d).toList()
      ..sort((a, x) => a.local.compareTo(x.local));
    return xs;
  }

  /// Adds the photos the person chose there; they are theirs, so the editor keeps them.
  Future<void> add(Book b, Iterable<String> ids) async {
    final room = math.max(0, maxBookImages - b.picks.length), take = ids.take(room).toList();
    b.picks = [...b.picks, for (final id in take) Pick(id, '', 50)];
    b.mustInclude = {...b.mustInclude, ...take};
    await store.save(b);
  }

  // ----- /layout (the AI editor) -----

  /// The AI editor lays out the whole book from the theme's designer layouts (order, layout per page, photos, texts).
  /// The work runs as a server job (b.job, saved at once): closing the app does not lose it, and calling this again
  /// after a restart only waits for the same job (no second model call, no second charge).
  /// One more job when checkLayout finds problems; whatever comes back is repaired into a usable book.
  /// A failure leaves the book at "picked" with its picks untouched: [다시 시도] calls this again (no new /pick).
  /// Saves a book held by a background retry. That object can be older than the stored copy: edits made on the
  /// provisional book and a tap on [책 받기] meanwhile must survive, so the stored state is merged in first.
  Future<void> _save(Book b) async {
    final stored = await store.load(b.id);
    if (stored != null) {
      if (stored.provisionalEdited) {
        b
          ..provisionalEdited = true
          ..pages = stored.pages;
      }
      if (stored.unlocked && !b.unlocked) {
        b
          ..unlocked = true
          ..aiPickPending = false
          ..pickJob = null
          ..pickSentIds = const []
          ..aiPicksReady = null;
      }
    }
    await store.save(b);
  }

  /// Edits made on the provisional book live in the stored copy (another screen's object), not necessarily in [b].
  Future<void> _syncEdits(Book b) async {
    final stored = await store.load(b.id);
    if (stored != null && stored.provisionalEdited) {
      b
        ..provisionalEdited = true
        ..pages = stored.pages;
    }
  }

  Future<AiState> write(Book b, {List<NoteInput> notes = const [], void Function(WriteStage stage, int done, int total)? onStage}) async {
    _ensureClips(b);
    await _syncEdits(b);
    final pool = _pool(b);
    final picked = [for (final p in b.picks) pool[p.id]].whereType<Candidate>().toList();
    late final List<LayoutDef> defs;
    final mapping = _routeMap(b); // Overpass takes ~40 s: it runs beside the previews
    final theme = layoutRules.containsKey(b.theme) ? b.theme : 'a';
    final rules = layoutRules[theme]!;
    final byId = {for (final c in picked) c.id: c};
    final tags = {for (final p in b.picks) p.id: p};
    // /pick's page groups go to the editor as "연속 1", "음식 1": one page each
    final groupOf = <String, String>{};
    for (final (i, (k, ids)) in b.groups.indexed) {
      for (final id in ids) {
        groupOf.putIfAbsent(id, () => '$k ${i + 1}');
      }
    }
    final shots = [
      for (final c in picked)
        AiShot(c.id, _localIso(c.local), c.place,
            video: c.shot.isVideo,
            durMs: c.shot.durationMs,
            w: c.shot.w,
            h: c.shot.h,
            kind: tags[c.id]?.kind ?? '',
            what: tags[c.id]?.what ?? '',
            group: groupOf[c.id] ?? ''),
    ];
    final scenes = scenesOf(picked);
    final order = sceneIndex(scenes);
    final kinds = {for (final p in b.picks) p.id: p.kind};
    final hasNotes = notes.isNotEmpty;
    final coverPic = _pool(b)[b.cover];
    String? coverId() => coverPic == null ? null : coverFor(b.theme, defs, coverPic.shot)?.id;
    List<AiImage>? images;
    Future<List<AiImage>> previews() async {
      if (images != null) return images!;
      final out = <AiImage>[];
      for (final c in picked) {
        if (c.shot.isVideo) {
          final fs = await _frames(c.id); // one scene per video
          if (fs.isNotEmpty) out.add(AiImage(c.id, fs[fs.length > 1 ? 1 : 0]));
        } else {
          final j = await _jpeg(c.id, 512);
          if (j != null) out.add(AiImage(c.id, j));
        }
        onStage?.call(WriteStage.previews, out.length, picked.length);
      }
      onStage?.call(WriteStage.editor, 0, 0);
      return images = out;
    }

    Future<AiResult> run({List<String>? fix, Map<String, dynamic>? prev}) => _job(
        b,
        (job) async => ai.layout(await previews(), shots,
            job: job, paid: b.purchaseToken, theme: theme, catalog: layoutCatalog(defs, notes: hasNotes, cover: coverId()), rules: rules.toJson(picked.length, b.opts.length), scenes: outlineJson(scenes), notes: _notes(notes),
            opts: {...b.opts.toJson(), if (byId.containsKey(b.cover)) 'cover': b.cover}, mustInclude: [for (final id in b.mustInclude) if (byId.containsKey(id)) id], fix: fix, prev: prev));
    await previews();
    final readable = {for (final image in images!) image.id};
    byId.removeWhere((id, _) => !readable.contains(id));
    await mapping;
    defs = offered(await _layouts(b.theme), b);
    final resumedFix = b.jobFix;
    final r = await run();
    if (r is! AiOk) {
      if (b.job == null) b.jobFix = false;
      b.aiError = r is AiFailed ? r.why : 'off';
      if (r is! AiOff) b.aiLayoutPending = true;
      await _save(b);
      return r is AiOff ? AiState.off : AiState.failed;
    }
    var body = r.body;
    final must = b.mustInclude.intersection(byId.keys.toSet());
    final errs = checkLayout(body, defs, byId, rules, order: order, kinds: kinds, must: must, notes: hasNotes, length: b.opts.length);
    if (errs.isNotEmpty && !resumedFix) {
      b.job = null; // the retry is a new job
      b.jobFix = true;
      await _save(b);
      onStage?.call(WriteStage.fixing, 0, 0);
      final r2 = await run(fix: errs.take(20).toList(), prev: body);
      if (r2 is! AiOk && b.job != null) {
        b.aiError = r2 is AiFailed ? r2.why : 'off';
        b.aiLayoutPending = true;
        await _save(b);
        return AiState.failed;
      }
      if (r2 is AiOk && checkLayout(r2.body, defs, byId, rules, order: order, kinds: kinds, must: must, notes: hasNotes, length: b.opts.length).length < errs.length) body = r2.body;
    }
    final out = repairLayout(body, defs, byId, fallbackTitle: _defaultTitle(b), coverPhoto: b.cover);
    // the editor chose how many candidates the book takes (operator 12-04); only the person's must photos are added
    // when it left them out. The rest stay in b.spare as 다듬기 candidates. An answer with no page at all places every
    // candidate, as before (always a book).
    final placeAll = out.pages.length < 2;
    final plan = BookPlan(titles: const [], theme: b.theme, picks: [for (final p in b.picks) if (placeAll || must.contains(p.id)) p], clips: b.clips);
    final pages = placeMissing(out.pages, byId.values.toList(), plan, b.opts, defs, title: out.title);
    if (pages.length < 2) {
      b.job = null; // the same failed job would be polled forever
      b.jobFix = false;
      await _save(b);
      return AiState.failed;
    }
    final used = {for (final p in pages) ...p.ids};
    if (b.title.isEmpty) b.title = out.title;
    fixPeriods(pages, b.from, b.to);
    useThemeCover(b.theme, pages, defs, _pool(b), b.from, b.to);
    addPlaceCaptions(pages, _pool(b), b.picks);
    insertToc(pages, _pool(b), defs, wanted: b.opts.extras.contains('toc'));
    await _syncEdits(b);
    b
      ..pages = b.provisionalEdited ? b.pages : pages
      ..aiPagesReady = b.provisionalEdited ? pages : null
      ..original = pages
      ..spare = [for (final p in b.picks) if (!used.contains(p.id)) p.id]
      ..aiError = null
      ..aiLayoutPending = false
      ..pendingAttempts = 0
      ..nextPendingAt = null
      ..stage = 'written';
    onStage?.call(WriteStage.files, 0, used.length);
    await _copyMedia(b, used);
    b.job = null;
    b.jobFix = false;
    await _save(b);
    return AiState.ok;
  }

  Future<void> chooseAiPages(Book b, {required bool replace}) async {
    if (b.aiPagesReady == null) return;
    if (replace) b.pages = b.aiPagesReady!;
    b.aiPagesReady = null;
    b.provisionalEdited = false;
    await store.save(b);
  }

  /// 다닌 길: the route and its maps, fetched once and saved in the book. No map (offline, Overpass busy) -> no route
  /// page this time; b.map stays null so the next write asks again. Never throws.
  Future<void> _routeMap(Book b) async {
    if (b.map != null || !b.opts.extras.contains('map')) return; // 동선 지도 off: no fetch, no route page
    try {
      final r = routeOf(b.pool);
      if (r == null) {
        b.map = {};
        return;
      }
      final legs = (r['legs'] as List).cast<Map<String, Object?>>();
      final got = await Future.wait([
        ai.map((r['box'] as List).cast<double>()),
        for (final l in legs) ai.map((l['box'] as List).cast<double>(), detail: true),
      ]);
      final base = got.first;
      if (base is! AiOk) return;
      final m = <String, dynamic>{...r, 'base': base.body};
      nameStops(m, base.body);
      await _koreanNames(m);
      for (final (i, l) in legs.indexed) {
        final g = got[i + 1];
        if (g is AiOk) l['map'] = g.body;
      }
      legs.retainWhere((l) => l['map'] != null && (l['n'] as int) > 0);
      b.map = m;
    } catch (_) {}
  }

  /// The map's names that are not Korean (OSM has no name:ko for 렘봉안) in Korean, from a small model; kept as they
  /// are when that fails.
  Future<void> _koreanNames(Map<String, dynamic> m) async {
    final hangul = RegExp(r'[가-힣]');
    final all = [...(m['stops'] as List), ...(m['legs'] as List)].cast<Map>();
    final latin = {for (final s in all) s['label'] as String}.where((n) => !hangul.hasMatch(n)).take(12).toList();
    if (latin.isEmpty) return;
    final r = await ai.names(latin);
    if (r is! AiOk || r.body['ko'] is! List) return;
    final ko = (r.body['ko'] as List).whereType<String>().toList();
    if (ko.length != latin.length) return;
    final to = {for (final (i, n) in latin.indexed) if (ko[i].trim().isNotEmpty) n: ko[i].trim()};
    for (final s in all) {
      s['label'] = to[s['label']] ?? s['label'];
    }
  }

  /// Start a layout job (unless b.job already names one) and wait for its plan. The job name is saved before the call,
  /// so an app closed mid-way finds it again.
  Future<AiResult> _pollResult(String job, DateTime deadline) async {
    AiResult r = await _until(ai.result(job), deadline);
    for (var attempt = 1; attempt < 3 && r is AiFailed && !r.terminal && !r.notSent && DateTime.now().isBefore(deadline); attempt++) {
      await Future<void>.delayed(poll * attempt);
      r = await _until(ai.result(job), deadline);
    }
    return r;
  }

  Future<AiResult> _job(Book b, Future<AiResult> Function(String job) start) async {
    AiResult r;
    final deadline = DateTime.now().add(waitWindow);
    if (b.job == null) {
      b.job = _jobName(); // unguessable: the job name is the only key to its result (the server checks nothing else)
      await _save(b);
      r = await _until(start(b.job!), deadline);
    } else {
      r = await _pollResult(b.job!, deadline);
    }
    if (r is AiFailed && r.why == 'none') r = await _until(start(b.job!), deadline);
    while (r is AiOk && r.body['status'] == 'pending' && DateTime.now().isBefore(deadline)) {
      await Future<void>.delayed(pollDelay(poll, waitWindow - deadline.difference(DateTime.now())));
      r = await _pollResult(b.job!, deadline);
    }
    if (r is AiOk && r.body['status'] == 'pending') return const AiFailed('pending_timeout');
    if (r is! AiOk || r.body['pages'] is! List) {
      if (r is AiOk || r is AiFailed && r.terminal || r is AiOff) b.job = null;
      await _save(b);
      return r is AiOk ? const AiFailed('shape') : r;
    }
    return r;
  }

  Future<AiResult> _until(Future<AiResult> request, DateTime deadline) async {
    final remaining = deadline.difference(DateTime.now());
    if (remaining <= Duration.zero) return const AiFailed('deadline');
    try {
      return await request.timeout(remaining);
    } on TimeoutException {
      return const AiFailed('deadline');
    }
  }

  /// Pages + image/video files. Also used for a book without text ([글 없이 만들기] / AI off).
  Future<void> finish(Book b) async {
    _ensureClips(b);
    final pool = _pool(b);
    final text = b.texts[shapeOf(b.theme)];
    if (b.title.isEmpty) b.title = (text?.titles.firstWhere((t) => t.isNotEmpty, orElse: () => '') ?? '').isNotEmpty ? text!.titles.first : _defaultTitle(b);
    final picks = [
      for (final p in b.picks) Pick(p.id, text?.captions[p.id] ?? '', p.id == b.cover ? 1000 : p.score), // the cover photo ranks first
    ];
    final candidates = [for (final p in picks) pool[p.id]].whereType<Candidate>().toList();
    final picked = <Candidate>[];
    for (final c in candidates) {
      // exists only: no decode (the book's own copy is made later by _copyMedia)
      final ok = c.shot.isVideo ? (await _frames(c.id)).isNotEmpty : await src.exists(c.id);
      if (ok) picked.add(c);
    }
    final chapters = b.opts.chapterBy == 'place' ? byPlace(picked) : byDay(picked);
    final plan = BookPlan(
      titles: text?.titles ?? const [],
      theme: b.theme,
      picks: picks,
      chapterLines: {...b.pickLines, ...?text?.chapterLines},
      essay: text?.essay ?? '',
      clips: b.clips,
      aiText: text != null,
    );
    final defs = await _layouts(b.theme);
    final out = paginate(plan, chapters, b.opts, defs, cover: '', title: b.title);
    useThemeCover(b.theme, out.pages, defs, pool, b.from, b.to);
    addPlaceCaptions(out.pages, pool, b.picks);
    insertToc(out.pages, pool, defs, wanted: b.opts.extras.contains('toc'));
    b
      ..pages = out.pages
      ..original = out.pages
      ..spare = [...out.spare, for (final c in candidates) if (!picked.contains(c)) c.id];
    await _copyMedia(b, {for (final pg in out.pages) ...pg.ids});
    await store.save(b);
  }

  static const maxPendingAttempts = 6;

  /// A pick job that failed for good may be started again unless the server called the request itself wrong (4xx).
  static bool restartablePick(AiFailed r) => r.terminal && !RegExp(r'http_4(?!29)\d\d').hasMatch(r.why);

  Future<void> deferLayout(Book b) async {
    final hard = RegExp(r'http_4(?!29)\d\d').hasMatch(b.aiError ?? '');
    if (b.pendingAttempts >= maxPendingAttempts || hard) {
      // retries never end well: the provisional book is the book (unlockable); no hourly paid jobs for ever
      b
        ..aiLayoutPending = false
        ..stage = b.pages.isEmpty ? b.stage : 'written'
        ..job = null
        ..jobFix = false
        ..pendingAttempts = 0
        ..nextPendingAt = null;
      await _save(b);
      return;
    }
    b.aiLayoutPending = true;
    await _deferPending(b);
  }

  Future<void> deferPick(Book b) async {
    if (b.pendingAttempts >= maxPendingAttempts) {
      b
        ..aiPickPending = false
        ..pickJob = null
        ..pickSentIds = const []
        ..pendingAttempts = 0
        ..nextPendingAt = null;
      await _save(b);
      return;
    }
    await _deferPending(b);
  }

  /// A failed retry must not re-paginate a provisional book the person already edited.
  Future<void> finishProvisional(Book b) async {
    final stored = await store.load(b.id);
    if ((stored?.pages ?? b.pages).isEmpty) await finish(b);
  }

  Future<void> _deferPending(Book b) async {
    final minutes = [1, 5, 15, 30, 60];
    b.nextPendingAt = DateTime.now().add(Duration(minutes: minutes[b.pendingAttempts < minutes.length ? b.pendingAttempts : minutes.length - 1]));
    b.pendingAttempts++;
    await _save(b);
  }

  Future<bool> _hasTheme(String t) async {
    try {
      await layoutsJson(t);
      return true;
    } catch (_) {
      return false;
    }
  }

  /// The theme's page designs (다듬기 swaps cover / closes up a page with them).
  Future<List<LayoutDef>> layouts(String theme) => _layouts(theme);

  /// 다듬기 put new photos on pages: their files must sit in the book's folder before the WebView shows them.
  Future<void> copyMedia(Book b, Set<String> ids) => _copyMedia(b, ids);

  Future<List<LayoutDef>> _layouts(String theme) async {
    String raw;
    try {
      raw = await layoutsJson(theme);
    } catch (_) {
      raw = await layoutsJson('a'); // M1 ships theme a only
    }
    return [for (final j in jsonDecode(raw) as List) LayoutDef.fromJson(j as Map<String, dynamic>)];
  }

  Future<void> _copyMedia(Book b, Set<String> ids) async {
    final dir = store.dir(b.id);
    // every export is a ~1100-1470 px screenshot of a page, so 2400 px is plenty even for 원본 그대로
    final long = b.opts.quality == 'original' ? 2400 : 1600;
    final pool = _pool(b);
    for (final id in ids) {
      final c = pool[id];
      if (c == null) continue;
      final f = File('${dir.path}/img/${fileId(id)}.jpg');
      if (!await f.exists()) {
        final bytes = c.shot.isVideo ? (await _frames(id)).firstOrNull : await _jpeg(id, long, quality: 90);
        if (bytes != null) {
          await f.parent.create(recursive: true);
          await f.writeAsBytes(bytes, flush: true);
        }
      }
      if (c.shot.isVideo) {
        final clip = b.clips.where((x) => x.id == id).firstOrNull;
        final v = File('${dir.path}/vid/${fileId(id)}.mp4');
        if (clip != null && !await v.exists()) {
          await v.parent.create(recursive: true);
          try {
            await src.trim(id, clip.startMs, clip.endMs, v.path);
          } catch (_) {
            // a failed cut must not stop the book (the page keeps its still frame); drop any half-written file
            if (await v.exists()) await v.delete();
          }
        }
      }
    }
  }

  // ----- after the book is made -----

  /// [글 다시 쓰기] for one page's first caption. False when the 20 are spent or the AI did not answer.
  Future<AiState?> rewritePage(Book b, int page, {int max = 20, List<NoteInput> notes = const []}) async {
    if (b.rewrites >= max || page < 0 || page >= b.pages.length) return null;
    final spec = b.pages[page];
    final c = spec.ids.isEmpty ? null : _pool(b)[spec.ids.first];
    if (c == null) return null;
    final shape = shapeOf(b.theme);
    final j = c.shot.isVideo ? (await _frames(c.id)).firstOrNull : await _jpeg(c.id, 512);
    final r = await ai.rewrite([if (j != null) AiImage(c.id, j)],
        {'local': _localIso(c.local), 'place': c.place ?? '', 'caption': spec.text[_captionKey(spec)] ?? ''}, shape,
        notes: _notes(notes));
    final cap = r is AiOk && r.body['caption'] is String ? fitText(r.body['caption'] as String, shape) : null;
    if (cap == null) return r is AiOff ? AiState.off : AiState.failed;
    b.rewrites++;
    spec.text[_captionKey(spec)] = cap;
    final t = b.texts[shape];
    if (t != null) t.captions[c.id] = cap;
    await store.save(b);
    return AiState.ok;
  }

  /// [사진 바꾸기] on a page: the new photo takes the first slot; other shapes' saved text no longer matches it.
  Future<void> swapOnPage(Book b, int page, String newId) async {
    final spec = b.pages[page];
    if (spec.ids.isEmpty) return;
    final old = spec.ids.first;
    b.pages[page] = PageSpec(spec.layout, [newId, ...spec.ids.skip(1)], crop: spec.crop, text: {...spec.text, 'caption0': ''});
    swapPick(b, old, newId);
    b.texts.removeWhere((k, _) => k != shapeOf(b.theme));
    await _copyMedia(b, {newId});
    await store.save(b);
  }

  // ----- helpers -----

  /// 128 random bits, base64url (22 chars) behind a "j": a job name nobody can guess.
  static String _jobName() {
    final r = math.Random.secure();
    return 'j${base64Url.encode(List<int>.generate(16, (_) => r.nextInt(256))).replaceAll('=', '')}';
  }

  void _ensureClips(Book b) {
    final pool = _pool(b);
    final clipped = {for (final c in b.clips) c.id};
    b.clips = [
      ...b.clips,
      for (final p in b.picks)
        if (!clipped.contains(p.id) && (pool[p.id]?.shot.isVideo ?? false)) defaultClip(pool[p.id]!.shot),
    ];
  }

  /// The page's own words to rewrite: its first filled text slot that is not a heading or a date.
  String _captionKey(PageSpec p) =>
      p.text.entries.where((e) => e.value.isNotEmpty && !const {'title', 'period', 'stamp', 'colophon', 'dayline', 'day', 'date'}.contains(e.key)).firstOrNull?.key ??
      'caption0';

  AiShot _aiShot(Candidate c, {String tag = '', int people = 0, int busy = 0, int series = 0, int scene = -1, int hl = 0}) => AiShot(
      c.id, _localIso(c.local), c.place,
      video: c.shot.isVideo,
      durMs: c.shot.durationMs,
      w: c.shot.w,
      h: c.shot.h,
      tag: tag,
      people: people,
      busy: busy,
      series: series,
      scene: scene,
      hl: hl);

  List<Map<String, String?>> _notes(List<NoteInput> ns) =>
      [for (final p in trimForAi([for (final n in ns) ...n.pieces])) {'day': p.day, 'text': p.text}];

  String? _bestPhoto(List<Pick> picks, Map<String, Candidate> pool) {
    final xs = picks.where((p) => !(pool[p.id]?.shot.isVideo ?? true)).toList()..sort((a, b) => b.score.compareTo(a.score));
    return xs.firstOrNull?.id;
  }

  String _defaultTitle(Book b) {
    final n = <String, int>{};
    final pool = _pool(b);
    for (final p in b.picks) {
      final pl = pool[p.id]?.place;
      if (pl != null) n[pl] = (n[pl] ?? 0) + 1;
    }
    final where = n.isEmpty ? '여행' : (n.entries.toList()..sort((a, x) => x.value.compareTo(a.value))).first.key;
    final d = b.to.difference(b.from).inDays + 1;
    return d == 1 ? '$where 당일' : '$where ${d - 1}박 $d일';
  }
}

/// A top-level function so the isolate closure captures only the thumbnails.
Future<List<({double sharp, double luma, int dhash})>> _measureAll(List<Uint8List?> thumbs) =>
    Isolate.run(() => [for (final t in thumbs) _measure(t)]);

/// Decode + measure in the worker isolate. An unreadable thumbnail counts as blurred (it is never sent).
({double sharp, double luma, int dhash}) _measure(Uint8List? jpeg) {
  final im = jpeg == null ? null : img.decodeImage(jpeg);
  if (im == null) return (sharp: 0, luma: 0, dhash: 0);
  return measure(im);
}

/// What book.js renders: {id, theme, format, pages, media:{id:{src, video?}}}; files are served under /books/.
/// The layouts this book may use. Pose-series pages (`<t>/seq-*`) only when /pick found a 연속 group with 3+ picked
/// shots. 다닌 길 (`<t>/route`, route-pins, route-legs) only with its map fetched; close-ups (legs) need 2 places.
/// The map pages' `when` gets this trip's facts, so the editor can judge which of the three fits (operator 11-28).
List<LayoutDef> offered(List<LayoutDef> defs, Book b) {
  final picked = {for (final p in b.picks) p.id};
  final series = b.groups.any((g) => g.$1 == '연속' && g.$2.where(picked.contains).length >= 3);
  final m = b.map;
  final route = b.opts.extras.contains('map') && m != null && m['base'] != null;
  final legs = route && ((m['legs'] as List?)?.length ?? 0) >= 2;
  final stops = route ? [for (final s in (m['stops'] as List)) (s as Map)['label']] : const [];
  final stays = legs ? [for (final l in (m['legs'] as List)) (l as Map)['label']] : const [];
  final facts = route
      ? ' (이 여행: ${stops.join(' → ')}, 들른 곳 ${stops.length}곳, 이동 약 ${m['km']} km${legs ? ', 오래 머문 곳 ${stays.join('·')}' : ''})'
      : '';
  bool isMap(LayoutDef d) => d.id.endsWith('/route') || d.id.endsWith('/route-pins') || d.id.endsWith('/route-legs');
  return [
    for (final d in defs)
      if ((!isSeriesLayout(d) || series) && (!isMap(d) || route) && (!d.id.endsWith('/route-legs') || legs))
        isMap(d) ? LayoutDef(d.id, d.kind, d.slots, texts: d.texts, limits: d.limits, when: d.when + facts, formats: d.formats) : d,
  ];
}

/// 다닌 길 pins (style b): of the photos in the book with a position, the best one nearest each stop (at most 5).
List<Map<String, Object>> _pins(Book b, Map<String, Candidate> pool, Set<String> ids) {
  final stops = ((b.map?['stops'] as List?) ?? const []).cast<Map>();
  final score = {for (final p in b.picks) p.id: p.score};
  final best = <int, (String, double, double, num)>{};
  for (final id in ids) {
    final c = pool[id];
    if (c == null || c.shot.isVideo || c.shot.lat == null || c.shot.lng == null || stops.isEmpty) continue;
    var near = 0;
    var nd = double.infinity;
    for (final (i, s) in stops.indexed) {
      final d = km((c.shot.lat!, c.shot.lng!), ((s['lat'] as num).toDouble(), (s['lng'] as num).toDouble()));
      if (d < nd) {
        near = i;
        nd = d;
      }
    }
    final sc = score[id] ?? 0;
    if (best[near] == null || sc > best[near]!.$4) best[near] = (id, c.shot.lat!, c.shot.lng!, sc);
  }
  final keys = best.keys.toList()..sort();
  return [for (final k in keys.take(5)) {'id': best[k]!.$1, 'lat': best[k]!.$2, 'lng': best[k]!.$3}];
}

/// Pages shown before the book is confirmed (cover + 5; operator 12-03, was 4).
const previewPages = 6;

/// How many of [b]'s pages are open before it is confirmed: until [previewPages] pages with photos have been seen (a page
/// of words or a contents page does not use one up), at most two more than that; the last two always stay closed.
int openPages(Book b) {
  var n = 0, seen = 0;
  while (n < b.pages.length && n < previewPages + 2 && seen < previewPages) {
    if (b.pages[n++].ids.isNotEmpty) seen++;
  }
  return math.max(math.min(n, b.pages.length - 2), 1);
}

/// Where the closed pages go: "둘째 날 서귀포시 · 셋째 날 우도" (the days of their photos, up to three, each with the places
/// not named before it).
String _closedLine(Book b, List<PageSpec> closed, Map<String, Candidate> pool) {
  const nth = ['첫째', '둘째', '셋째', '넷째', '다섯째', '여섯째', '일곱째', '여덟째', '아홉째', '열째'];
  final days = <int, Set<String>>{};
  for (final id in {for (final p in closed) ...p.ids}) {
    final c = pool[id];
    if (c == null) continue;
    final n = DateTime.parse(tripDay(c.local)).difference(DateTime(b.from.year, b.from.month, b.from.day)).inHours ~/ 24;
    if (n < 0 || n >= nth.length) continue;
    final at = days.putIfAbsent(n, () => {});
    if (c.place?.trim().isNotEmpty ?? false) at.add(c.place!.trim());
  }
  final ks = days.keys.toList()..sort();
  if (b.to.difference(b.from).inDays < 1) return days.values.expand((x) => x).toSet().take(3).join(', ');
  if (ks.length > 3) return '${nth[ks.first]} 날부터 ${nth[ks.last]} 날까지';
  final seen = <String>{};
  return [for (final k in ks) ['${nth[k]} 날', ...days[k]!.where(seen.add).take(1)].join(' ')].join(' · ');
}

Map<String, Object?> bookJs(Book b, {String base = '/books'}) {
  final pool = {for (final c in b.pool) c.id: c};
  final locked = b.written && !b.unlocked;
  final open = openPages(b), visible = locked ? b.pages.take(open).toList() : b.pages, closed = locked ? b.pages.skip(open).toList() : const <PageSpec>[];
  final peek = {for (final p in closed) ...p.ids}.take(12).toList(); // the closed pages' photos, for the one blurred sheet
  final ids = {for (final p in visible) ...p.ids, ...peek};
  return {
    'id': b.id,
    'theme': b.theme,
    'format': b.opts.format,
    'toneMatch': b.opts.toneMatch,
    if (b.coverType != 0) 'coverType': b.coverType,
    'pages': [for (final p in visible) p.toJson()],
    if (closed.isNotEmpty) 'locked': {'count': closed.length, 'line': _closedLine(b, closed, pool), 'ids': peek},
    'style': {'font': knownFont(b.font), 'size': textScale[b.textSize] ?? 1.0, 'weight': b.weight, 'cover': b.coverColor, 'page': b.pageColor},
    if (b.map?['base'] != null && b.pages.any((p) => p.layout.contains('/route'))) 'route': {...b.map!, 'pins': _pins(b, pool, ids)},
    'media': {
      for (final id in ids)
        id: {
          'src': '$base/${b.id}/img/${fileId(id)}.jpg',
          if ((pool[id]?.shot.isVideo ?? false) && b.clips.any((c) => c.id == id)) 'video': '$base/${b.id}/vid/${fileId(id)}.mp4',
        },
    },
  };
}

/// A clip's end: [len] after [start] (at most 6 s, as /pick allows), never past the video's end.
int clipEnd(int start, int len, int dur) {
  final e = start + len.clamp(1000, 6000);
  return e > dur ? dur : e;
}
