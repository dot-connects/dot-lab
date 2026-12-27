// One cover design per theme: the one the theme is chosen by (theme_preview.dart), the one shown while the book is made and
// the one the book gets. The AI's own choice of cover design is not used (operator 12-25: three different covers for one
// book); its words are kept where this design has a place for them.
import 'book_layout.dart' show coverCrop, slotFits;
import 'models.dart';
import 'paginate.dart' show koPeriod, numPeriod;

const themeCover = {
  'a': 'a/c-plate',
  'photo': 'photo/c1',
  'b': 'b/c-window',
  'mag': 'mag/c-mast',
  'album': 'album/cover-board',
  'diary': 'diary/c-window',
};

/// The theme's cover design for [shot], or (its slot does not take the photo's shape) the theme's first one that does.
LayoutDef? coverFor(String theme, List<LayoutDef> defs, Shot shot) {
  final covers = [for (final d in defs) if (d.kind == 'cover' && !d.retired && d.slots.length == 1) d];
  // 'S' windows crop any photo to about a square (paginate.dart _fits)
  bool fits(LayoutDef d) => d.slots.single == 'S' || slotFits(d.slots.single, shot);
  // a wide photo filling a tall cover loses the people at its sides: it lies whole over the words instead
  final own = theme == 'photo' && shot.w > shot.h * 1.1 ? 'photo/c2' : themeCover[theme];
  return covers.where((d) => d.id == own && fits(d)).firstOrNull ?? covers.where(fits).firstOrNull;
}

/// The cover's date line, in the way the theme's sample shows it.
String coverPeriod(String theme, DateTime from, DateTime to) => (theme == 'photo' || theme == 'album' ? numPeriod : koPeriod)(from, to);

/// The cover page before the AI has written anything.
PageSpec? themeCoverPage(String theme, List<LayoutDef> defs, Shot shot, String title, DateTime from, DateTime to) {
  final d = coverFor(theme, defs, shot);
  return d == null ? null : _page(d, PageSpec(d.id, [shot.id], crop: [coverCrop(shot)], text: {'title': title, 'period': coverPeriod(theme, from, to)}));
}

PageSpec _page(LayoutDef d, PageSpec p) => PageSpec(d.id, p.ids, crop: p.crop, text: {
      for (final e in p.text.entries) if (d.texts.contains(e.key)) e.key: e.value,
      if (d.texts.contains('mast') && (p.text['mast'] ?? '').isEmpty) 'mast': 'TRAVEL',
    });

/// Puts the finished book's first page into its theme's cover design, dated by the app.
void useThemeCover(String theme, List<PageSpec> pages, List<LayoutDef> defs, Map<String, Candidate> pool, DateTime from, DateTime to) {
  if (pages.isEmpty || defs.where((d) => d.id == pages.first.layout).firstOrNull?.kind != 'cover' || pages.first.ids.length != 1) return;
  final shot = pool[pages.first.ids.single]?.shot;
  final d = shot == null ? null : coverFor(theme, defs, shot);
  if (d == null) return;
  if (d.id != pages.first.layout) pages[0] = _page(d, pages.first);
  if (d.texts.contains('period')) pages.first.text['period'] = coverPeriod(theme, from, to);
}
