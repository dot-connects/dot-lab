import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/core/models.dart';
import 'package:tripbook/core/book_layout.dart';
import 'package:tripbook/core/paginate.dart';

final defs = (jsonDecode(File('test/fixtures/r8-a-layouts.json') /* paginate rules, frozen r8 layouts */.readAsStringSync()) as List)
    .map((j) => LayoutDef.fromJson(j as Map<String, dynamic>))
    .toList();
final slotsOf = {for (final d in defs) d.id: d.slots};

Candidate c(String id, int day, int min, {bool portrait = false, bool video = false, String? place}) {
  final t = DateTime(2026, 6, day, 9, 0).add(Duration(minutes: min));
  return Candidate(
      Shot(id: id, utc: t, w: portrait ? 3 : 4, h: portrait ? 4 : 3, isVideo: video, durationMs: video ? 9000 : 0, lat: 33.4 + min / 1000, lng: 126.5),
      sharp: 500, luma: 120, dhash: 0, place: place ?? 'p$day', local: t);
}

(List<Chapter>, BookPlan) trip({int days = 3, int perDay = 12, bool withVideo = true}) {
  final chs = <Chapter>[];
  final picks = <Pick>[];
  for (var d = 0; d < days; d++) {
    final xs = [for (var i = 0; i < perDay; i++) c('d$d-$i', 12 + d, i * 20, portrait: i % 3 == 1)];
    if (withVideo && d == 1) xs.add(c('v$d', 12 + d, 500, video: true));
    chs.add(Chapter('2026-06-${12 + d}', 'p${12 + d}', xs));
    picks.addAll([for (final x in xs) Pick(x.id, '한 줄', 50)]);
  }
  return (chs, BookPlan(titles: ['제주', '', ''], theme: 'a', picks: picks, clips: withVideo ? [const Clip('v1', 0, 3000)] : const []));
}

Map<String, Candidate> index(List<Chapter> chs) => {for (final ch in chs) for (final x in ch.items) x.id: x};

void main() {
  test('portrait photos never land in L slots, landscape never in P slots', () {
    final (chs, plan) = trip();
    final byId = index(chs);
    final r = paginate(plan, chs, BookOptions(), defs, cover: 'a/c1', title: '제주');
    for (final pg in r.pages) {
      final slots = slotsOf[pg.layout]!;
      for (var i = 0; i < pg.ids.length && i < slots.length; i++) {
        final s = byId[pg.ids[i]]!.shot;
        if (slots[i] == 'L') expect(s.portrait, isFalse, reason: '${pg.layout} slot $i');
        if (slots[i] == 'P') expect(s.portrait, isTrue, reason: '${pg.layout} slot $i');
      }
    }
  });

  test('body placement never duplicates a pick', () {
    final (chs, plan) = trip(days: 2, perDay: 20);
    final r = paginate(plan, chs, BookOptions(), defs, cover: 'a/c1', title: '제주');
    final body = [for (final page in r.pages.skip(1)) if (defs.firstWhere((d) => d.id == page.layout).kind != 'numbers') ...page.ids];
    expect(body.toSet().length, body.length);
    expect(r.spare, isEmpty);
  });

  test('every readable pick is on a page, including video', () {
    final (chs, plan) = trip(days: 3, perDay: 17);
    final r = paginate(plan, chs, BookOptions(), defs, cover: 'a/c1', title: '제주');
    final placed = {for (final pg in r.pages.skip(1)) ...pg.ids}..removeWhere((id) => r.pages.last.ids.contains(id) && r.pages.last.layout == 'a/en' && false);
    final all = plan.picks.map((p) => p.id).toSet();
    expect(all.difference({...placed, ...r.pages.first.ids}), isEmpty);
    expect(r.spare, isEmpty);
    expect(r.pages.any((p) => p.layout == 'a/vd' && p.ids.contains('v1')), isTrue);
  });

  test('turning numbers off removes the numbers page; a kind with no layout is skipped', () {
    final (chs, plan) = trip();
    final on = paginate(plan, chs, BookOptions()..extras = {'numbers', 'video'}, defs, cover: 'a/c1', title: '제주');
    final off = paginate(plan, chs, BookOptions()..extras = {'video'}, defs, cover: 'a/c1', title: '제주');
    expect(on.pages.last.layout, 'a/en');
    expect(off.pages.any((p) => p.layout == 'a/en'), isFalse);
    // theme a has no essay or map layout: asking for them adds nothing and does not fail
    final extra = paginate(plan, chs, BookOptions()..extras = {'essay', 'map'}, defs, cover: 'a/c1', title: '제주');
    expect(extra.pages.where((p) => p.layout.contains('essay') || p.layout.contains('map')), isEmpty);
  });

  test('a chapter opens with its opener then a one-photo page', () {
    final (chs, plan) = trip(withVideo: false);
    final r = paginate(plan, chs, BookOptions(), defs, cover: 'a/c1', title: '제주');
    for (var i = 0; i < r.pages.length - 1; i++) {
      if (r.pages[i].layout == 'a/op') expect(slotsOf[r.pages[i + 1].layout]!.length, 1, reason: 'after page $i');
    }
    expect(r.pages.where((p) => p.layout == 'a/op').length, 3);
    expect(r.pages[1].text['day_name'], '첫째 날');
    expect(r.pages[1].text['date'], '06.12 금');
  });

  test('normal length lands near the recommendation; short <= normal <= long', () {
    final (chs, plan) = trip(days: 3, perDay: 14);
    int n(String len) => paginate(plan, chs, BookOptions()..length = len, defs, cover: 'a/c1', title: '제주').pages.length;
    final target = recommendPages(plan.picks.length, 3);
    expect(n('normal'), inInclusiveRange(target - 3, target + 3));
    // theme a has one landscape one-photo layout, so a long book cannot always reach x1.4: it only has to grow
    expect(n('short') <= n('normal') && n('normal') <= n('long'), isTrue);
  });

  test('cover texts: period, nights, running head', () {
    final (chs, plan) = trip();
    final r = paginate(plan, chs, BookOptions(), defs, cover: 'a/c1', title: '제주');
    expect(r.pages.first.layout, 'a/c1');
    expect(r.pages.first.text['period'], '2026.06.12 — 06.14');
    expect(r.pages.first.text['nights'], '2박 3일');
    expect(r.pages[1].text['running'], '제주 2박 3일');
    expect(r.pages[1].text['folio'], '1');
  });

  test('travelKm sums straight-line hops', () {
    final a = c('a', 12, 0), b = c('b', 12, 1000); // 1 degree of latitude apart
    expect(travelKm([a, b]), closeTo(111.2, 0.5));
  });

  // paginate is the fallback book when the AI editor is off: it must stay sound on every designer theme (r11)
  for (final t in ['a', 'photo', 'album', 'b', 'c', 'diary', 'mag']) {
    test('fallback on designer theme $t: cover fits, every pick placed or spare, slots fit', () {
      final ds = (jsonDecode(File('assets/book/themes/$t/layouts.json').readAsStringSync()) as List)
          .map((j) => LayoutDef.fromJson(j as Map<String, dynamic>))
          .toList();
      final slots = {for (final d in ds) d.id: d.slots};
      final (chs, plan) = trip();
      final byId = index(chs);
      final r = paginate(plan, chs, BookOptions(), ds, cover: '', title: '제주');
      expect(ds.firstWhere((d) => d.id == r.pages.first.layout).kind, 'cover');
      final placed = {for (final p in r.pages.skip(1)) ...p.ids};
      expect({...placed, ...r.pages.first.ids}, containsAll(plan.picks.map((p) => p.id)));
      expect(r.spare, isEmpty);
      final retired = {for (final d in ds) if (d.retired) d.id};
      expect(r.pages.map((p) => p.layout).where(retired.contains), isEmpty); // r46: kept only for old books
      for (final pg in r.pages) {
        for (var i = 0; i < pg.ids.length; i++) {
          final s = slots[pg.layout]![i], x = byId[pg.ids[i]]!;
          if (s == 'P') expect(x.shot.portrait, isTrue, reason: '${pg.layout} $i');
          if (s == 'L') expect(x.shot.portrait, isFalse, reason: '${pg.layout} $i');
        }
      }
    });
  }

  test('the app writes the cover period: Korean with the year, or figures where the AI used figures', () {
    final d = DateTime(2025, 12, 19), e = DateTime(2025, 12, 25);
    expect(koPeriod(d, e), '2025년 12월 19일 – 25일');
    expect(koPeriod(DateTime(2025, 12, 29), DateTime(2026, 1, 3)), '2025년 12월 29일 – 2026년 1월 3일');
    expect(koPeriod(d, d), '2025년 12월 19일');
    expect(numPeriod(DateTime(2026, 11, 30), DateTime(2026, 12, 2)), '2026. 11. 30 – 12. 2');
    final pages = [
      PageSpec('a/c1', ['x'], text: {'title': '캐나다', 'period': '2025년 12월 19일부터 이레'}),
      PageSpec('a/c2', ['x'], text: {'period': '2025. 12. 19 — 12.'}),
    ];
    fixPeriods(pages, d, e);
    expect(pages[0].text['period'], '2025년 12월 19일 – 25일');
    expect(pages[1].text['period'], '2025. 12. 19 – 25'); // cut inside the second date: written again
  });

  test('repair inserts omitted picks beside their day and keeps video on a V page', () {
    final a = c('a', 12, 0), b = c('b', 12, 10), v = c('v', 13, 0, video: true);
    final picked = [a, b, v];
    final plan = BookPlan(titles: const [], theme: 'a', picks: [for (final x in picked) Pick(x.id, '', 50)], clips: [const Clip('v', 1000, 5000)]);
    final ds = [const LayoutDef('cover', 'cover', ['A']), const LayoutDef('photo', 'photo', ['A']), const LayoutDef('video', 'video', ['V'])];
    final body = {'title': 'Trip', 'pages': [
      {'layout': 'cover', 'photos': [{'id': 'a'}]},
      {'layout': 'photo', 'photos': [{'id': 'a'}]},
    ]};
    expect(checkLayout(body, ds, {for (final x in picked) x.id: x}, const LayoutRules(10, 1), must: {'b', 'v'}).any((e) => e.contains('b') && e.contains('v')), isTrue);
    final repaired = repairLayout(body, ds, {for (final x in picked) x.id: x}, fallbackTitle: 'Trip');
    final pages = placeMissing(repaired.pages, picked, plan, BookOptions(), ds, title: repaired.title);
    expect({for (final page in pages) ...page.ids}, containsAll(['a', 'b', 'v']));
    expect(pages.any((p) => p.layout == 'video' && p.ids.single == 'v'), isTrue);
    expect(pages.where((p) => p.layout == 'cover'), hasLength(1));
    expect(pages.where((p) => p.layout == 'chapter'), isEmpty);
    expect(pages.where((p) => p.ids.contains('b')).every((p) => !p.text.containsKey('running')), isTrue);
  });

  test('leftovers use plain photo pages even when a chapter opener is available', () {
    final a = c('a', 12, 0), b = c('b', 12, 10);
    final ds = [const LayoutDef('cover', 'cover', ['A']), const LayoutDef('chapter', 'chapter', ['A']),
      const LayoutDef('photo', 'photo', ['A'])];
    final plan = BookPlan(titles: const [], theme: 'a', picks: [Pick(a.id, '', 50), Pick(b.id, '', 50)]);
    final pages = placeMissing([PageSpec('cover', ['a']), PageSpec('photo', ['a'])], [a, b], plan, BookOptions(), ds, title: 'Trip');
    expect(pages.map((p) => p.layout), ['cover', 'photo', 'photo']);
    expect(pages.last.text.containsKey('running'), isFalse);
  });
}
