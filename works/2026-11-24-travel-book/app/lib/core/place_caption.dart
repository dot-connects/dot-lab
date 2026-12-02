// A small "협재해변 · 오후 5:42" line on scenic photos (operator 12-02). Built from what the pipeline already has: /pick's
// look at the photo (kind), the phone's GPS and its place name, the photo's local time. No new AI call. The line lives in
// the page's own text map under the key `where`, so 다듬기 edits and removes it like any other text.
import 'models.dart';

const whereKey = 'where';

/// "오후 5:42" (12-hour clock, 정오 = 오후 12:00, 자정 = 오전 12:00).
String clockKo(DateTime t) {
  final h = t.hour % 12 == 0 ? 12 : t.hour % 12;
  return '${t.hour < 12 ? '오전' : '오후'} $h:${t.minute.toString().padLeft(2, '0')}';
}

/// "협재해변 · 오후 5:42", with "6월 13일 · " in front when [withDate].
String whereLine(Candidate c, {required bool withDate}) =>
    [if (withDate) '${c.local.month}월 ${c.local.day}일', c.place!.trim(), clockKo(c.local)].join(' · ');

/// Landscapes and landmarks with a known place; never people, food, indoors, or videos.
bool wantsPlaceCaption(Candidate c, Pick? p) =>
    !c.shot.isVideo && p?.kind == '풍경' && c.shot.lat != null && c.shot.lng != null && (c.place?.trim().isNotEmpty ?? false);

const _dayKeys = ['dayline', 'day', 'date', 'stamp'];

/// Adds the line to the first qualifying photo of each page, at most once per place and day, and never on the cover or a
/// map page. A page that already has one (an edit) keeps it.
void addPlaceCaptions(List<PageSpec> pages, Map<String, Candidate> pool, Iterable<Pick> picks) {
  final pick = {for (final p in picks) p.id: p};
  final seen = <String>{};
  for (final (i, page) in pages.indexed) {
    if (i == 0 || page.layout.contains('/route') || page.text.containsKey(whereKey) || page.ids.isEmpty) continue;
    for (final id in page.ids) {
      final c = pool[id];
      if (c == null || !wantsPlaceCaption(c, pick[id])) continue;
      final key = '${ymd(c.local)}|${c.place!.trim()}';
      if (!seen.add(key)) break;
      final obvious = _dayKeys.any((k) => (page.text[k] ?? '').trim().isNotEmpty);
      page.text[whereKey] = whereLine(c, withDate: !obvious);
      break;
    }
  }
}
