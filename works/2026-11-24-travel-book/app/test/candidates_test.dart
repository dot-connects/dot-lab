// 다듬기 사진 바꾸기 candidates (r42 B): same scene first, then the same day; look-alikes collapse to the sharpest;
// the editor's unplaced picks lead each group.
import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/core/book.dart';
import 'package:tripbook/core/candidates.dart';
import 'package:tripbook/core/models.dart';

Candidate _c(String id, int day, int hour, int minute, {double sharp = 100, int dhash = 0, bool video = false}) => Candidate(
    Shot(id: id, utc: DateTime.utc(2026, 6, day, hour, minute), isVideo: video, w: 4, h: 3),
    sharp: sharp, luma: 120, dhash: dhash, local: DateTime(2026, 6, day, hour, minute));

// far-apart hashes: no two of these are look-alikes unless a test says so
int _h(int i) => [0x0, 0xFFFF, 0xFFFF0000, 0xFFFF00000000, 0x7FFF000000000000, 0xFF00FF00FF00FF, 0x0F0F0F0F0F0F0F0F, 0x3333333333333333][i];

int _r(int i) => (i + 1) * 0x5E3779B97F4A7C15; // scattered bits: any two are far apart

Book _book(List<Candidate> pool, {List<String> picks = const [], List<PageSpec> pages = const []}) => Book(
    id: 'b', from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 13), opts: BookOptions(), theme: 'a', pool: pool,
    picks: [for (final p in picks) Pick(p, '', 50)], pages: [...pages]);

void main() {
  test('same scene first, then the same day; never another day, a photo on a page, a video or a weak photo', () {
    final pool = [
      _c('on', 12, 10, 0, dhash: _h(0)), // on a page: the one being swapped
      _c('s1', 12, 10, 5, dhash: _h(1)), // same scene (5 min later)
      _c('s2', 12, 10, 12, dhash: _h(2)),
      _c('d1', 12, 15, 0, dhash: _h(3)), // same day, hours later: another scene
      _c('used', 12, 10, 3, dhash: _h(4)), // on another page
      _c('blur', 12, 10, 4, sharp: 1, dhash: _h(5)),
      _c('vid', 12, 10, 6, video: true),
      _c('n1', 13, 10, 0, dhash: _h(6)), // the next day
    ];
    final b = _book(pool, picks: ['on', 'used'], pages: [PageSpec('a/drop', ['on']), PageSpec('a/drop', ['used'])]);
    final r = candidatesFor(b, 'on');
    expect(r.sameScene.map((c) => c.id), ['s1', 's2']);
    expect(r.sameDay.map((c) => c.id), ['d1']);
  });

  test("the editor's unplaced picks come first in each group, then nearest in time", () {
    final pool = [
      _c('on', 12, 10, 0, dhash: _h(0)),
      _c('near', 12, 10, 2, dhash: _h(1)),
      _c('spare', 12, 10, 15, dhash: _h(2)), // a candidate the editor left out
      _c('late', 12, 18, 0, dhash: _h(3)),
      _c('spare2', 12, 20, 0, dhash: _h(4)),
    ];
    final b = _book(pool, picks: ['on', 'spare', 'spare2'], pages: [PageSpec('a/drop', ['on'])]);
    final r = candidatesFor(b, 'on');
    expect(r.sameScene.map((c) => c.id), ['spare', 'near']);
    expect(r.sameDay.map((c) => c.id), ['spare2', 'late']);
  });

  test('look-alikes (dHash <= 10) collapse to the sharpest, in either group', () {
    final pool = [
      _c('on', 12, 10, 0, dhash: _h(0)),
      _c('a', 12, 10, 1, sharp: 50, dhash: _h(1)),
      _c('a2', 12, 10, 2, sharp: 90, dhash: _h(1) ^ 0x3FF), // 10 bits off a: the same picture, sharper
      _c('far', 12, 10, 3, sharp: 40, dhash: _h(1) ^ 0x7FF), // 11 bits off a, but 1 off a2: still a look-alike of a2
      _c('b', 12, 10, 4, dhash: _h(2)),
    ];
    final r = candidatesFor(_book(pool, pages: [PageSpec('a/drop', ['on'])]), 'on');
    expect(r.sameScene.map((c) => c.id), ['a2', 'b']);
  });

  test('at most 24 in all, the scene filling first', () {
    final pool = [
      _c('on', 12, 10, 0),
      for (var i = 0; i < 20; i++) _c('s$i', 12, 10, 1 + i, dhash: _r(i)), // one scene, distinct pictures
      for (var i = 0; i < 20; i++) _c('d$i', 12, 14, i, dhash: _r(100 + i)),
    ];
    final r = candidatesFor(_book(pool, pages: [PageSpec('a/drop', ['on'])]), 'on');
    expect(r.sameScene, hasLength(20));
    expect(r.sameDay, hasLength(4));
  });

  test('before the book has pages (picking review) the picks are the ones taken', () {
    final pool = [_c('p', 12, 10, 0), _c('q', 12, 10, 5, dhash: _h(1)), _c('r', 12, 10, 9, dhash: _h(2))];
    final r = candidatesFor(_book(pool, picks: ['p', 'q']), 'p');
    expect(r.sameScene.map((c) => c.id), ['r']);
  });

  test('a video is swapped for a video', () {
    final pool = [_c('v', 12, 10, 0, video: true), _c('v2', 12, 10, 5, video: true), _c('v3', 12, 10, 6, video: true), _c('p', 12, 10, 1)];
    final r = candidatesFor(_book(pool, pages: [PageSpec('a/vd', ['v'])]), 'v');
    expect(r.sameScene.map((c) => c.id), ['v2', 'v3']); // a video's hash says nothing: never collapsed
  });
}
