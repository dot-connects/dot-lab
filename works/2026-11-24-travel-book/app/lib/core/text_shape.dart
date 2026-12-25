// Each theme lays text out in one of three shapes; a book keeps the text it wrote per shape, so switching
// themes only calls the writer when that shape has never been written for this book.

const _shapes = {'diary': 'diary', 'mag': 'mag'};
const _limits = {'short': 40, 'diary': 160, 'mag': 30};

/// a, b, c, album -> short captions; diary -> two or three lines a page; mag -> headline + columns.
String shapeOf(String theme) => _shapes[theme] ?? 'short';

bool needsRewrite({required Set<String> written, required String newTheme}) => !written.contains(shapeOf(newTheme));

/// A caption (or, for mag, a headline) longer than its shape allows is dropped rather than cut mid-sentence.
String fitText(String s, String shape) {
  final t = s.trim();
  return t.runes.length <= (_limits[shape] ?? 40) ? t : '';
}

/// [s] within [max] letters for a page's text slot, never stopping inside a phrase when it can be helped ("긴 탁자 위 두" stood on a
/// cover): whole lines first, then whole sentences, then whole words.
String cutText(String s, int max) {
  final t = s.trim();
  if (t.length <= max) return t;
  for (final parts in [t.split(RegExp(r'(?<=\n)')), t.split(RegExp(r'(?<=[.!?…])\s+')).map((x) => '$x ').toList()]) {
    var out = '';
    for (final x in parts) {
      if ((out + x).trimRight().length > max) break;
      out += x;
    }
    if (out.trim().isNotEmpty) return out.trim();
  }
  final space = t.lastIndexOf(RegExp(r'\s'), max);
  return (space > 0 ? t.substring(0, space) : t.substring(0, max)).replaceFirst(RegExp(r'[\s,·—–-]+$'), '');
}
