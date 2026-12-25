// The AI editor's page plan (/layout) -> checked -> repaired PageSpecs. Port of mockups/r11/engine/engine2.py.
// checkLayout lists what to send back for one retry; repairLayout always yields a usable book from whatever came back
// (unknown layouts and photos dropped, texts cut to the slot limit, cover forced first, index/stamps filled by code).
import 'dart:math' as math;

import 'models.dart';
import 'paginate.dart';
import 'text_shape.dart' show cutText;

class LayoutRules {
  final int hi, minDistinct;
  final double proseePerDay, memoRatio;
  final int textPages; // pages of a 'text' layout (words only) at most: a book of them reads half empty
  final double perShot; // pages a candidate at most (all placed, airy pages): diary pages hold fewer photos
  const LayoutRules(this.hi, this.minDistinct, {this.proseePerDay = 0, this.memoRatio = 0, this.textPages = 2, this.perShot = .6});
  // choose: the Worker tells the editor the photos are candidates (older apps placed every one)
  Map<String, Object> toJson(int shots, [String length = 'normal']) => {'pages': pageRange(shots, length), 'min_distinct': minDistinct, 'choose': true};

  /// [shots] = the candidates sent; the editor places as many as make a good book (operator 12-04: no fixed count),
  /// so the range is wide: up to [perShot] (all of them, pages of 1-3), and at least what the chosen [length] promised on
  /// screen (about 16 / 24 / 36 pages) as far as the photos carry it (45 of 100 candidates as pages).
  List<int> pageRange(int shots, [String length = 'normal']) {
    final least = math.min(const {'short': 13, 'normal': 20, 'long': 30}[length] ?? 20, (shots * .45).round());
    final lo = math.max(8, math.max((shots * .25).round(), least));
    return [lo, math.max(hi, math.max(lo + 6, (shots * perShot).round()))];
  }
}

// mockups/r11/engine/themes2/<theme>.json
const layoutRules = {
  'a': LayoutRules(26, 5, proseePerDay: 1, textPages: 1),
  'photo': LayoutRules(26, 6),
  'album': LayoutRules(22, 6, memoRatio: 0.45),
  'b': LayoutRules(26, 7, memoRatio: 0.6),
  'c': LayoutRules(26, 7, memoRatio: 0.7),
  'diary': LayoutRules(26, 7, textPages: 6, perShot: .7),
  'mag': LayoutRules(26, 7, textPages: 4),
};

bool isIndexLayout(LayoutDef d) => d.id.contains('/ix');

/// Pose-series pages (`<t>/seq-*`): only for a /pick 연속 group, never a home for other photos.
bool isSeriesLayout(LayoutDef d) => d.id.contains('/seq-');

/// Pages of words only are for a person who gave us words: without a diary or notes the editor had to make them up, and
/// they read like it. The magazine's contents page is part of its shape.
bool _wordsOnly(LayoutDef d) => d.kind == 'text' && d.id != 'mag/toc';

/// [cover] = the one cover design this book will get (default_cover.dart): the words are written for it.
/// What the model chooses from (index pages are appended by code, never chosen; retired ones only render old books).
List<Map<String, Object>> layoutCatalog(List<LayoutDef> defs, {bool notes = true, String? cover}) => [
      for (final d in defs)
        if (!isIndexLayout(d) && !d.retired && d.kind != 'toc' && (notes || !_wordsOnly(d)) && (cover == null || d.kind != 'cover' || d.id == cover)) {'id': d.id, 'kind': d.kind, 'slots': d.slots, 'texts': d.limits, 'when': d.when},
    ];

String orientOf(Shot s) {
  if (s.w <= 0 || s.h <= 0) return 'L';
  final r = s.w / s.h;
  return r < 0.95 ? 'P' : (r > 1.05 ? 'L' : 'S');
}

bool slotFits(String slot, Shot s) {
  if (slot == 'V') return s.isVideo;
  if (s.isVideo) return false;
  final o = orientOf(s);
  final r = s.h == 0 ? 1.0 : s.w / s.h;
  return slot == 'A' || slot == o || (slot == 'S' && r >= 0.8 && r <= 1.25) || (o == 'S' && (slot == 'P' || slot == 'L'));
}

List<Map<String, dynamic>> _pages(Map<String, dynamic> body) =>
    [for (final p in (body['pages'] as List? ?? const [])) if (p is Map<String, dynamic>) p];
List<Map<String, dynamic>> _list(Object? x) => [for (final e in (x as List? ?? const [])) if (e is Map<String, dynamic>) e];
String _s(Object? x) => x is String ? x : '';

// "협재, 오후 한 시. …" and "서산 14:16, …": place + time first (operator's 태안 book 11-27: every caption read like that)
final _timed = RegExp(r'^[^,.\d]{1,14}[,.]?\s*(오전|오후|아침|저녁|낮|밤|새벽|해 질|해질|\d{1,2}\s*[:시])');
final _clock = RegExp(r'\d{1,2}:\d{2}');
/// The picture-poem turns the editor falls back on when it has nothing to say (operator's book 12-25).
final _airy = RegExp(r'[이가은는] 남은 |오래 남아 있|먼저 (보였|보인|자리를|퍼졌|반겼)|천천히 들어왔');
/// "탔고, 갔고, 봤고" — a past-tense syllable (final consonant ㅆ) + 고: the "did X, did Y" itinerary chain.
int _pastAnd(String s) {
  var n = 0;
  for (var i = 0; i + 2 < s.length; i++) {
    final u = s.codeUnitAt(i);
    if (u >= 0xAC00 && u <= 0xD7A3 && (u - 0xAC00) % 28 == 20 && s[i + 1] == '고' && (s[i + 2] == ',' || s[i + 2] == ' ')) n++;
  }
  return n;
}

/// Problems worth one more call. Empty = good as is.
/// [order] = photo id -> scene position (core/scenes.dart); [kinds] = photo id -> /pick kind (음식 pages may gather a day).
/// [pool] = the candidates: the editor places as many as make a good book, only the [must] ones have to be in it.
List<String> checkLayout(Map<String, dynamic> body, List<LayoutDef> defs, Map<String, Candidate> pool, LayoutRules rules,
    {Map<String, int> order = const {}, Map<String, String> kinds = const {}, Set<String> must = const {}, bool notes = true, String length = 'normal'}) {
  final errs = <String>[];
  final by = {for (final d in defs) d.id: d};
  final pages = _pages(body);
  final range = rules.pageRange(pool.length, length);
  if (pages.length < range[0] || pages.length > range[1]) errs.add('쪽 수 ${pages.length}: ${range[0]}~${range[1]}');
  final used = <String, int>{};
  for (final (i, p) in pages.indexed) {
    final n = i + 1;
    final d = by[_s(p['layout'])];
    if (d == null || isIndexLayout(d) || d.retired) {
      errs.add('$n쪽: 없는 틀 ${p['layout']}');
      continue;
    }
    if ((n == 1) != (d.kind == 'cover')) errs.add('$n쪽: 표지 틀은 1쪽에만, 1쪽은 표지 틀');
    final ids = [for (final x in _list(p['photos'])) _s(x['id'])];
    if (ids.length != d.slots.length) errs.add('$n쪽 ${d.id}: 사진 ${ids.length}장, 이 틀의 칸은 ${d.slots.length}개 (${d.slots.join()})');
    for (var k = 0; k < math.min(ids.length, d.slots.length); k++) {
      final c = pool[ids[k]];
      if (c == null) {
        errs.add('$n쪽: 없는 사진 ${ids[k]}');
        continue;
      }
      used[ids[k]] = (used[ids[k]] ?? 0) + 1;
      if (!slotFits(d.slots[k], c.shot)) errs.add('$n쪽 ${d.id}: ${ids[k]}(${c.shot.isVideo ? 'V' : orientOf(c.shot)}) 는 ${d.slots[k]} 칸에 맞지 않는다');
    }
    for (final t in _list(p['texts'])) {
      final k = _s(t['key']), v = _s(t['text']);
      final max = d.limits[k];
      if (max == null && !d.texts.contains(k)) {
        errs.add('$n쪽 ${d.id}: 글 칸 $k 없음 (있는 칸: ${d.texts.isEmpty ? '없음' : d.texts.join(', ')})');
      } else if (max != null && v.length > max) {
        errs.add('$n쪽 ${d.id}.$k: ${v.length}자 > $max자');
      }
    }
  }
  // the trip's order: scenes never go back (a page of only food may gather that day's meals; the end may echo the start)
  if (order.isNotEmpty) {
    var seen = -1, back = <String>[];
    for (final (i, p) in pages.indexed) {
      final d = by[_s(p['layout'])];
      if (i == 0 || d == null || d.kind == 'end') continue;
      final ids = [for (final x in _list(p['photos'])) _s(x['id'])].where(order.containsKey).toList();
      if (ids.isEmpty) continue;
      final food = ids.every((id) => kinds[id] == '음식');
      final lo = ids.map((id) => order[id]!).reduce(math.min), hi = ids.map((id) => order[id]!).reduce(math.max);
      if (lo < seen && !(food && pool[ids.first] != null)) back.add('${i + 1}쪽');
      if (!food) seen = math.max(seen, hi);
    }
    if (back.isNotEmpty) errs.add('장면 순서가 거꾸로 간 쪽: ${back.take(6).join(', ')} — "여행의 흐름"의 날·장면 순서대로 놓아라');
  }
  final cover = pages.isEmpty ? <String>{} : {for (final x in _list(pages.first['photos'])) _s(x['id'])};
  used.forEach((k, v) {
    if (v > 1 && !(v == 2 && cover.contains(k))) errs.add('$k: $v번 썼다 (표지 사진만 본문에 한 번 더)');
  });
  final missing = must.where((id) => pool.containsKey(id) && !used.containsKey(id)).toList();
  if (missing.isNotEmpty) errs.add('꼭 넣을 사진이 빠졌다: ${missing.take(20).join(', ')}');
  if (pages.length > 1 && _list(pages[1]['photos']).any((x) => cover.contains(_s(x['id'])))) {
    errs.add('2쪽: 표지 사진을 바로 다음 쪽에 다시 썼다 — 다른 사진으로');
  }
  final short = [
    for (final p in pages.skip(1))
      for (final t in _list(p['texts']))
        if (!const {'title', 'period', 'stamp', 'colophon'}.contains(_s(t['key'])) && _s(t['text']).length < 60) _s(t['text']),
  ];
  final timed = [for (final t in short) _timed.hasMatch(t)];
  final nTimed = timed.where((x) => x).length;
  if (short.isNotEmpty && nTimed > math.max(2, short.length * 0.3)) {
    errs.add("짧은 글 ${short.length}개 중 $nTimed개가 '장소, 시각' 으로 시작한다 — 3할 이하로, 나머지는 본 것·한 일·들은 말로 시작해라");
  }
  final clocked = short.where(_clock.hasMatch).length;
  if (clocked > 0) errs.add('짧은 글 $clocked개에 시각을 숫자(14:16)로 썼다 — 시각은 필요할 때만, "오후 두 시" "해 질 무렵"처럼 말로');
  final textOnly = [for (final p in pages) if (by[_s(p['layout'])]?.kind == 'text') p].length;
  if (textOnly > rules.textPages) {
    errs.add('글만 있는 쪽이 $textOnly쪽이다. 최대 ${rules.textPages}쪽 — 나머지 글은 사진과 함께 있는 틀(글 칸 있는 photo 틀)에 넣어라');
  }
  final airy = short.where(_airy.hasMatch).length;
  if (airy > 1) errs.add('글 $airy개가 멋을 부렸다("~이 남은 골목", "오래 남아 있었다", "먼저 보였다") — 장소와 그때 한 일만 평범하게 적어라');
  final bodies = [for (final p in pages) for (final t in _list(p['texts'])) if (_s(t['key']) == 'body') _s(t['text'])];
  final days = {for (final c in pool.values) ymd(c.local)}.length;
  if (rules.proseePerDay > 0 && notes) {
    final need = math.min((days * rules.proseePerDay).round(), 8);
    if (bodies.length < need) errs.add('짧은 글(body)이 ${bodies.length}번뿐이다. 최소 $need번 — 날마다 한 장면을 붙잡은 2~3문장을 사진과 함께 흩어 넣어라');
  }
  for (final b in bodies) {
    if (_pastAnd(b) >= 2 || '에서는 '.allMatches(b).length >= 2) {
      errs.add("글이 일정을 나열한다: 「${b.substring(0, math.min(40, b.length))}…」 — 한 장면만 붙잡아 다시 써라");
    }
  }
  final memoRatio = rules.memoRatio * (notes ? 1 : .5); // nothing was told: half the words are enough
  if (memoRatio > 0 && pages.length > 2) {
    final mid = pages.sublist(1, pages.length - 1);
    final withText = mid.where((p) => _list(p['texts']).any((t) => _s(t['key']) != 'stamp' && _s(t['text']).isNotEmpty)).length;
    if (withText < mid.length * memoRatio) errs.add('글이 있는 쪽이 $withText/${mid.length}쪽뿐이다. 최소 ${(memoRatio * 100).round()}%');
  }
  final seq = [for (final p in pages) _s(p['layout'])];
  for (var i = 2; i < seq.length; i++) {
    if (seq[i] == seq[i - 1] && seq[i] == seq[i - 2]) {
      errs.add('${i - 1}~${i + 1}쪽: 같은 틀 ${seq[i]} 3쪽 연속');
      break;
    }
  }
  final bodySeq = [for (final s in seq) if (by[s]?.kind == 'photo') s];
  final counts = <String, int>{};
  for (final s in bodySeq) {
    counts[s] = (counts[s] ?? 0) + 1;
  }
  final top = counts.entries.fold<MapEntry<String, int>?>(null, (a, e) => a == null || e.value > a.value ? e : a);
  if (top != null && bodySeq.length >= 8 && top.value > bodySeq.length * 0.3) {
    errs.add('본문 ${bodySeq.length}쪽 중 ${top.value}쪽이 같은 틀 ${top.key} 이다(3할 넘음) — 장면에 맞는 다른 틀을 섞어라');
  }
  final bodyLayouts = bodySeq.toSet();
  final photoDefs = defs.where((d) => d.kind == 'photo').length;
  if (bodyLayouts.isNotEmpty && bodyLayouts.length < math.min(rules.minDistinct, photoDefs)) {
    errs.add('본문 틀을 ${bodyLayouts.length}가지만 썼다. 최소 ${rules.minDistinct}가지 — 장면에 맞는 다른 틀을 골라라');
  }
  // two in a row: not worth a second call by itself, said when one is made anyway
  if (errs.isNotEmpty) {
    for (var i = 2; i < seq.length; i++) {
      if (seq[i] == seq[i - 1] && by[seq[i]]?.kind == 'photo' && by[seq[i]]!.slots.length == 1 && seq[i] != 'photo/n1') {
        errs.add('$i~${i + 1}쪽: 같은 한 장 틀 ${seq[i]} 2쪽 연속 — 하나는 다른 틀로');
        break;
      }
    }
  }
  return errs;
}

/// Fill gaps left by the editor with the same deterministic layouts as the offline book.
List<PageSpec> placeMissing(List<PageSpec> pages, List<Candidate> picked, BookPlan plan, BookOptions opts, List<LayoutDef> defs,
    {required String title}) {
  final byId = {for (final c in picked) c.id: c};
  final by = {for (final d in defs) d.id: d};
  final used = {for (final page in pages) ...page.ids};
  final leftovers = [for (final p in plan.picks) if (!used.contains(p.id) && byId[p.id] != null) byId[p.id]!];
  if (leftovers.isEmpty) return pages;
  final byDay = <String, List<Candidate>>{};
  for (final c in leftovers) {
    byDay.putIfAbsent(ymd(c.local), () => []).add(c);
  }
  final chapters = [for (final day in (byDay.keys.toList()..sort())) Chapter(day, null, byDay[day]!)];
  final extra = paginate(plan, chapters, opts, defs, cover: '', title: title, leftovers: true);
  final added = <PageSpec>[];
  for (final page in extra.pages) {
    final d = defs.where((x) => x.id == page.layout).firstOrNull;
    if (d == null || d.kind == 'cover' || d.kind == 'end' || isIndexLayout(d) || page.ids.any(used.contains)) continue;
    added.add(page);
    used.addAll(page.ids);
  }
  final result = [...pages];
  for (final page in added) {
    final day = ymd(byId[page.ids.first]!.local);
    final ending = result.indexWhere((p) => by[p.layout]?.kind == 'end' || (by[p.layout] != null && isIndexLayout(by[p.layout]!)));
    final limit = ending < 0 ? result.length : ending;
    var at = limit;
    for (var i = 1; i < limit; i++) {
      final id = result[i].ids.where(byId.containsKey).firstOrNull;
      if (id == null) continue;
      final other = ymd(byId[id]!.local);
      if (other.compareTo(day) <= 0) at = i + 1;
      if (other.compareTo(day) > 0) {
        at = i;
        break;
      }
    }
    result.insert(at, page);
  }
  return result;
}

/// Where a cover photo is cut when nobody aimed it: a tall one keeps its upper part (faces).
String coverCrop(Shot s) => s.portrait ? '50% 35%' : '50% 50%';

/// The editor's fx, fy name the point of the photo to keep in the middle; a page's crop is an object-position, where 20%
/// puts the photo's 20% line on the frame's 20% line. With half the photo cut away the point lands in the middle at twice
/// the distance from 50 (with less cut away this still moves toward it, never past the photo's edge).
String _aim(Map<String, dynamic> x) {
  int at(Object? v) => (50 + (((v is num ? v : 50).clamp(0, 100)) - 50) * 2).clamp(0, 100).round();
  return '${at(x['fx'])}% ${at(x['fy'])}%';
}

const monthsEn = ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'];

/// Always a book: what the model got wrong is dropped or cut, never shown broken.
({String title, List<PageSpec> pages}) repairLayout(Map<String, dynamic> body, List<LayoutDef> defs, Map<String, Candidate> pool,
    {required String fallbackTitle, String? coverPhoto}) {
  final by = {for (final d in defs) d.id: d};
  final pages = <PageSpec>[];
  final usedBody = <String>{};
  for (final p in _pages(body)) {
    var d = by[_s(p['layout'])];
    if (d == null || isIndexLayout(d) || d.retired) continue;
    // a title is never cut (operator 12-03: 이탈리아 came out as 이탈): a cover whose title room is too small for it
    // gives way to a cover design with the same photo slots and room for the whole title
    if (d.kind == 'cover') {
      final t = [for (final x in _list(p['texts'])) if (_s(x['key']) == 'title') _s(x['text']).trim()].firstOrNull ?? '';
      final room = d.limits['title'];
      if (room != null && t.length > room) {
        final slots = d.slots.join();
        d = defs.where((o) => o.kind == 'cover' && o.slots.join() == slots && (o.limits['title'] == null || o.limits['title']! >= t.length)).firstOrNull ?? d;
      }
    }
    final photos = [for (final x in _list(p['photos'])) if (pool.containsKey(_s(x['id']))) x];
    if (photos.length < d.slots.length) continue; // an empty slot would show a hole
    if ({for (final x in photos.take(d.slots.length)) _s(x['id'])}.length != d.slots.length) continue;
    final ids = <String>[], crop = <String>[];
    for (final x in photos.take(d.slots.length)) {
      ids.add(_s(x['id']));
      crop.add(_aim(x));
    }
    if (d.kind != 'cover' && ids.any(usedBody.contains)) continue; // a photo twice inside the book
    if (d.kind != 'cover') usedBody.addAll(ids);
    final text = <String, String>{};
    for (final t in _list(p['texts'])) {
      final k = _s(t['key']);
      if (!d.texts.contains(k)) continue;
      final max = d.limits[k];
      final v = _s(t['text']).trim();
      text[k] = max != null && v.length > max && !(d.kind == 'cover' && k == 'title') ? cutText(v, max) : v;
    }
    pages.add(PageSpec(d.id, ids, crop: crop, text: text));
  }
  // cover first, exactly once
  final covers = pages.where((p) => by[p.layout]?.kind == 'cover').toList();
  pages.removeWhere((p) => by[p.layout]?.kind == 'cover');
  final coverDef = defs.where((d) => d.kind == 'cover' && d.slots.length == 1).firstOrNull;
  final title = _s(body['title']).trim().isNotEmpty ? _s(body['title']).trim() : fallbackTitle;
  if (covers.isNotEmpty && (coverPhoto == null || covers.first.ids.contains(coverPhoto))) {
    pages.insert(0, covers.first);
  } else if (covers.isNotEmpty && pool[coverPhoto] != null) {
    // the person chose the cover photo: keep the editor's words, put their photo in a cover layout that fits it
    final c = covers.first, shot = pool[coverPhoto]!.shot;
    final d = by[c.layout]!.slots.length == 1 && slotFits(by[c.layout]!.slots.first, shot)
        ? by[c.layout]!
        : defs.where((d) => d.kind == 'cover' && d.slots.length == 1 && slotFits(d.slots.first, shot)).firstOrNull ?? by[c.layout]!;
    // where the editor aimed when it used this photo inside the book; else a tall photo keeps its upper part (faces)
    final aimed = [for (final p in _pages(body)) for (final x in _list(p['photos'])) if (_s(x['id']) == coverPhoto && x['fx'] is num && x['fy'] is num) x].firstOrNull;
    final crop = aimed != null
        ? _aim(aimed)
        : coverCrop(shot);
    pages.insert(0, PageSpec(d.id, [coverPhoto!], crop: [crop], text: {for (final e in c.text.entries) if (d.texts.contains(e.key)) e.key: e.value}));
  } else if (coverDef != null) {
    final pic = pool[coverPhoto] != null ? coverPhoto : pool.values.where((c) => !c.shot.isVideo).firstOrNull?.id;
    if (pic != null) pages.insert(0, PageSpec(coverDef.id, [pic], crop: [coverCrop(pool[pic]!.shot)], text: {'title': title}));
  }
  _stamps(pages, by, pool);
  final ix = defs.where((d) => isIndexLayout(d) && !d.retired).toList()..sort((a, b) => a.slots.length.compareTo(b.slots.length));
  if (ix.isNotEmpty) {
    final order = [for (final p in pages.skip(1)) ...p.ids].where((id) => !(pool[id]?.shot.isVideo ?? true)).toSet().toList();
    // the largest index the book can fill; evenly sampled when it has more photos (an empty cell would show a hole)
    final d = ix.lastWhere((d) => d.slots.length <= order.length, orElse: () => ix.first);
    final n = d.slots.length;
    if (order.length >= n) pages.add(PageSpec(d.id, [for (var i = 0; i < n; i++) order[(i * (order.length - 1) / math.max(n - 1, 1)).round()]]));
  }
  return (title: title, pages: pages);
}

/// A layout with a 'stamp' slot gets the developer's date ("JUN 13") of the first photo of that day in the book.
void _stamps(List<PageSpec> pages, Map<String, LayoutDef> by, Map<String, Candidate> pool) {
  final seen = <String>{};
  for (final p in pages.skip(1)) {
    for (final id in p.ids) {
      final c = pool[id];
      if (c == null) continue;
      final day = ymd(c.local);
      if (seen.add(day) && (by[p.layout]?.texts.contains('stamp') ?? false) && (p.text['stamp'] ?? '').isEmpty) {
        p.text['stamp'] = '${monthsEn[c.local.month - 1]} ${c.local.day}';
      }
    }
  }
}
