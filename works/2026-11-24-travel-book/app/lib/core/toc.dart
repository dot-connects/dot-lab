// 차례 쪽 (operator 12-02, printed photobook reference): an optional page right after the cover for a, b and diary, built
// from the trip's days and places with the real page numbers. Made by code, never chosen by the AI (kind `toc`).
import 'dart:convert';

import 'models.dart';

const tocKey = 'toc';
const maxTocRows = 8;

/// "03" / "03–08": page numbers are the page's place in the book (the cover is 0, the contents page 1).
String _range(int a, int b) => a == b ? a.toString().padLeft(2, '0') : '${a.toString().padLeft(2, '0')}–${b.toString().padLeft(2, '0')}';

/// The contents rows for [pages] (as they will stand, the contents page already counted at index 1): consecutive pages of
/// one day make a row, its first place the title and the other places the line under it. More than [maxTocRows] days:
/// neighbouring days share a row.
List<Map<String, Object>> tocRows(List<PageSpec> pages, Map<String, Candidate> pool, {int firstPage = 2}) {
  final groups = <({String day, int from, int to, List<String> places})>[];
  for (var i = firstPage; i < pages.length; i++) {
    final c = pages[i].ids.map((id) => pool[id]).nonNulls.firstOrNull;
    final day = c == null ? (groups.isEmpty ? '' : groups.last.day) : ymd(c.local);
    final places = [for (final id in pages[i].ids) pool[id]?.place?.trim()].whereType<String>().where((p) => p.isNotEmpty).toList();
    if (groups.isNotEmpty && groups.last.day == day) {
      final g = groups.removeLast();
      groups.add((day: day, from: g.from, to: i, places: [...g.places, ...places]));
    } else {
      groups.add((day: day, from: i, to: i, places: places));
    }
  }
  final per = (groups.length / maxTocRows).ceil().clamp(1, 1 << 20);
  final rows = <Map<String, Object>>[];
  for (var k = 0; k < groups.length; k += per) {
    final chunk = groups.skip(k).take(per).toList();
    final uniq = <String>[];
    for (final p in chunk.expand((g) => g.places)) {
      if (!uniq.contains(p)) uniq.add(p);
    }
    rows.add({'r': _range(chunk.first.from, chunk.last.to), 't': uniq.isEmpty ? _dayLabel(chunk.first.day) : uniq.first, 's': uniq.skip(1).take(3).toList()});
  }
  return rows;
}

String _dayLabel(String ymdText) {
  final d = DateTime.tryParse(ymdText);
  return d == null ? '' : '${d.month}월 ${d.day}일';
}

/// Puts the contents page at index 1 when the book asks for it ([wanted]) and the theme has a `toc` design. Returns whether it did.
bool insertToc(List<PageSpec> pages, Map<String, Candidate> pool, List<LayoutDef> defs, {required bool wanted}) {
  final def = defs.where((d) => d.kind == 'toc').firstOrNull;
  if (!wanted || def == null || pages.length < 3 || pages[1].layout == def.id) return false;
  pages.insert(1, PageSpec(def.id, const [], text: {'hd': '차례'}));
  pages[1].text[tocKey] = jsonEncode(tocRows(pages, pool));
  return true;
}
