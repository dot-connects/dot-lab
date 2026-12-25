// The "협재해변 · 오후 5:42" line: when a photo gets one, what it says, and that edits are never overwritten.
import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/core/models.dart';
import 'package:tripbook/core/place_caption.dart';

Candidate _c(String id, {String? place = '협재해변', double? lat = 33.4, bool video = false, int day = 13, int h = 17, int m = 42}) => Candidate(
    Shot(id: id, utc: DateTime.utc(2026, 6, day, h - 9, m), isVideo: video, lat: lat, lng: lat == null ? null : 126.2, w: 4, h: 3),
    sharp: 500, luma: 120, dhash: 1, place: place, local: DateTime(2026, 6, day, h, m));

void main() {
  test('the clock is 12-hour Korean: 오전/오후, noon is 오후 12, midnight is 오전 12', () {
    expect(clockKo(DateTime(2026, 6, 13, 17, 42)), '오후 5:42');
    expect(clockKo(DateTime(2026, 6, 13, 12, 0)), '오후 12:00');
    expect(clockKo(DateTime(2026, 6, 13, 0, 5)), '오전 12:05');
    expect(clockKo(DateTime(2026, 6, 13, 9, 7)), '오전 9:07');
  });

  test('the line is place and time', () => expect(whereLine(_c('a')), '협재해변 · 오후 5:42'));

  test('only scenic photos with a GPS fix and a place name qualify; never people, food, indoors or video', () {
    const scenic = Pick('a', '', 90, kind: '풍경');
    expect(wantsPlaceCaption(_c('a'), scenic), isTrue);
    for (final kind in ['사람', '음식', '실내', '이동', '']) {
      expect(wantsPlaceCaption(_c('a'), Pick('a', '', 90, kind: kind)), isFalse, reason: kind);
    }
    expect(wantsPlaceCaption(_c('a', lat: null), scenic), isFalse);
    expect(wantsPlaceCaption(_c('a', place: null), scenic), isFalse);
    expect(wantsPlaceCaption(_c('a', place: '  '), scenic), isFalse);
    expect(wantsPlaceCaption(_c('a', video: true), scenic), isFalse);
    expect(wantsPlaceCaption(_c('a'), null), isFalse);
  });

  test('one line per place and day, none on the cover or a map page, an existing line (an edit) stays, only for the first photo of a page', () {
    final pool = {for (final id in ['a', 'b', 'c', 'd', 'e']) id: _c(id)}..['d'] = _c('d', day: 14)..['e'] = _c('e', place: '성산');
    final picks = [for (final id in pool.keys) Pick(id, '', 90, kind: '풍경')];
    final pages = [
      PageSpec('a/c-bleed', ['a']), // cover: no line
      PageSpec('a/op-bleed', ['a'], text: {'dayline': '둘째 날', 'day': '6월 13일'}),
      PageSpec('a/square', ['b']), // same place, same day: no second line
      PageSpec('a/route', ['c']), // map page
      PageSpec('a/square', ['d']), // next day, same place
      PageSpec('a/square', ['e'], text: {'where': '내가 쓴 줄'}),
    ];
    addPlaceCaptions(pages, pool, picks);
    expect(pages[0].text.containsKey(whereKey), isFalse);
    expect(pages[1].text[whereKey], '협재해변 · 오후 5:42');
    expect(pages[2].text.containsKey(whereKey), isFalse);
    expect(pages[3].text.containsKey(whereKey), isFalse);
    expect(pages[4].text[whereKey], '협재해변 · 오후 5:42');
    expect(pages[5].text[whereKey], '내가 쓴 줄');
    // the line is drawn on the page's first photo: it may not describe the second one
    final two = [PageSpec('a/c-bleed', ['a']), PageSpec('a/stack', ['x', 'e'])];
    addPlaceCaptions(two, pool, picks);
    expect(two[1].text.containsKey(whereKey), isFalse);
  });
}
