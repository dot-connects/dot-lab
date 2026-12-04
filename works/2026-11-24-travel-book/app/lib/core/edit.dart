// 다듬기 (spec 79-92, mockup edit-ui): five steps that change a working copy of the book. [원본] puts one step back to
// how the book was when 다듬기 opened; [undo] takes that step's changes back one at a time (operator 12-04).
import 'dart:convert';
import 'dart:math' as math;

import 'book.dart';
import 'book_layout.dart';
import 'models.dart';

/// A book font: [css] is the runtime's family (null = the theme's own), [preview] the app's cut-down copy for the cell
/// (`assets/fonts/preview/Pv<preview>-<w>.ttf`: 「여행 한 권」 + 「가」 only), [weights] its preview files' weights. [label] is
/// only read out by a screen reader: the cells show 「여행 한 권」 in the face itself.
class BookFont {
  final String label;
  final String? css;
  final String preview;
  final List<int> weights;
  const BookFont(this.label, this.css, this.preview, [this.weights = const [400]]);
  /// One weight only: 가늘게 · 굵게 do nothing to it.
  bool get single => weights.length == 1;
}

/// The pickable fonts (operator 12-04): 「테마 기본」 then nine faces, all OFL. One choice applies to every text.
const bookFonts = <BookFont>[
  BookFont('테마 기본', null, 'Pretendard', [300, 400, 700]),
  BookFont('프리텐다드', 'Pretendard', 'Pretendard', [300, 400, 700]),
  BookFont('마루부리', 'MaruBuri', 'MaruBuri', [300, 400, 600, 700]),
  BookFont('개구', 'Gaegu', 'Gaegu', [300, 400, 700]),
  BookFont('디필레이아', 'Diphylleia', 'Diphylleia'),
  BookFont('나눔스퀘어 네오', 'NanumSquare Neo', 'NanumSquareNeo', [300, 400, 700, 800]),
  BookFont('라인 시드', 'LINE Seed KR', 'LINESeedKR', [300, 400, 700]),
  BookFont('해바라기', 'Sunflower', 'Sunflower', [300, 500, 700]),
  BookFont('오르빗', 'Orbit', 'Orbit'),
  BookFont('연성', 'Yeon Sung', 'YeonSung'),
];

/// Fonts older books may have picked (r40-r45): no longer offered, still drawn (their files stay on the Worker).
const retiredFonts = ['Gowun Batang', 'Gowun Dodum', 'Do Hyeon', 'IBM Plex Sans KR', 'Nanum Myeongjo', 'Hahmlet', 'Jua', 'Hi Melody', 'Poor Story', 'Nanum Pen Script'];

/// What the 「테마 기본」 cell is drawn in: the face most of the theme's words are read in.
const themeFontPreview = {'a': 'MaruBuri', 'mag': 'MaruBuri', 'diary': 'MaruBuri', 'album': 'SUIT'};
BookFont themeFont(String theme) => switch (themeFontPreview[theme]) {
      'MaruBuri' => bookFonts[2],
      'SUIT' => const BookFont('테마 기본', null, 'SUIT', [400, 700]),
      _ => bookFonts[1],
    };

List<BookFont> fontsOf(String theme) => bookFonts;
/// The font to show for [css] (a stored family): unknown ones (a gifted book from a newer app) fall back to the theme's own,
/// so a missing face never breaks a page. A retired one still draws.
String? knownFont(String? css) => bookFonts.any((f) => f.css == css) || retiredFonts.contains(css) ? css : null;

/// 가늘게 · 보통 · 굵게 (book.style.weight): the preview weight for step [d] of [f] (the book itself moves each text along
/// its own face's weights, book.js weightText).
int previewWeight(BookFont f, int d) {
  final i = f.weights.indexWhere((w) => w >= 400);
  return f.weights[(i + d).clamp(0, f.weights.length - 1)];
}
const weightNames = {-1: '가늘게', 0: '보통', 1: '굵게'};

/// Global text size: every text role is multiplied by this (titles stay bigger than body: the factor is the same).
const textScale = {'s': 0.88, 'm': 1.0, 'l': 1.14};

/// Page background colours that suit print (null = the theme's own paper). Dark ones switch the ink automatically.
const pageSwatches = <(String?, String)>[
  (null, '테마 기본'),
  ('#FFFFFF', '새하얀'),
  ('#FBF8F1', '따뜻한 흰색'),
  ('#F5EFDF', '아이보리'),
  ('#F6EBD3', '크림'),
  ('#E9E9E6', '연회색'),
  ('#E3D5BB', '모래'),
  ('#CFDCCB', '세이지'),
  ('#C5D1DE', '더스티 블루'),
  ('#2B2B2D', '차콜'),
];
const textSizeNames = {'s': '작게', 'm': '보통', 'l': '크게'};

/// Cover colours: null = the theme's own paper.
const coverSwatches = <(String?, String)>[
  (null, '기본'),
  ('#1E1E1E', '먹'),
  ('#1F3A6E', '남색'),
  ('#B4381C', '주홍'),
  ('#24543F', '초록'),
  ('#A8742A', '황토'),
  ('#E9DFC8', '모래'),
];

/// 다듬기 in six steps (operator 12-03): 표지 = the cover's shape, 색 = cover and page colours, 글자 = size and font,
/// 문구 = title, captions, the place line, 사진 = position / zoom / swap / video range, 확인 = look through and save.
enum EditStep { cover, color, type, words, photos, check }

/// Opening 다듬기 after the confirmation uses up its one full mode: true when [b] was waiting for it (the caller saves),
/// and from then on [Book.editLimited] holds. Books confirmed before this flow never wait and stay full.
bool consumeFullEdit(Book b) {
  if (!b.editOnce) return false;
  b
    ..editOnce = false
    ..editLocked = true;
  return true;
}

/// A clip in the book plays at least [minClipMs] and at most [maxClipMs] (the longest /pick may ask for).
const minClipMs = 1000, maxClipMs = 6000;

/// The trim the handles ask for, forced into the rules: inside the video, [minClipMs]..[maxClipMs] long. The handle the
/// person is moving ([movedStart]) wins; the other one gives way only as far as it must. [durMs] <= 0 = length unknown
/// (the clip's own end is then the limit).
(int, int) clampTrim(int start, int end, int durMs, {required bool movedStart}) {
  final dur = durMs > 0 ? durMs : math.max(end, minClipMs);
  if (dur <= minClipMs) return (0, dur);
  if (movedStart) {
    final s = start.clamp(0, dur - minClipMs);
    return (s, end.clamp(s + minClipMs, math.min(dur, s + maxClipMs)));
  }
  final e = end.clamp(minClipMs, dur);
  return (start.clamp(math.max(0, e - maxClipMs), e - minClipMs), e);
}

const stepNames = ['표지', '색', '글자', '문구', '사진', '확인'];

/// Photo [old] left a page for [newId]. A candidate the editor left out (already a pick, r46) swaps places with it:
/// [old] becomes the unplaced candidate. Any other photo takes [old]'s pick.
void swapPick(Book b, String old, String newId) {
  final had = b.picks.any((x) => x.id == newId);
  if (!had) b.picks = [for (final x in b.picks) x.id == old ? Pick(newId, '', x.score) : x];
  b.spare = [for (final s in b.spare) if (s != newId) s, if (had && b.picks.any((x) => x.id == old)) old];
}

/// What [BookEdit.remove] did to the page.
enum RemoveResult { closedUp, filled, pageDropped, kept }

class BookEdit {
  final Book b; // the working copy
  final Book start; // as 다듬기 found it
  final List<LayoutDef> defs; // the theme's designs
  late final Map<String, LayoutDef> _def = {for (final d in defs) d.id: d};
  late List<int> origin = [for (var i = 0; i < b.pages.length; i++) i]; // current page -> start page
  int moved = 0, swapped = 0, removed = 0;
  final Set<String> trimmed = {}; // videos whose clip the person changed (their cut file is made again on save)
  final Set<int> typedPages = {};
  // each step's own changes, newest last: undoing in one step never touches another step's work
  final Map<EditStep, List<_Undo>> _hist = {for (final s in EditStep.values) s: []};
  Object? _lastTag; // one run of typing into one field is one step back

  BookEdit(Book book, this.defs)
      : b = _copy(book),
        start = _copy(book);

  // toJson hands out the book's own lists: a JSON round trip is the deep copy
  static Book copyBook(Book x) => _copy(x);
  static Book _copy(Book x) => Book.fromJson(jsonDecode(jsonEncode(x.toJson())) as Map<String, dynamic>);

  // ----- 표지 -----
  List<LayoutDef> get coverLayouts => [for (final d in defs) if (d.kind == 'cover') d];

  /// The cover as design [id] would make it (same photo and words), without changing the book.
  PageSpec? coverAs(String id) {
    final d = _def[id], p = b.pages.firstOrNull;
    if (d == null || p == null) return null;
    final photo = p.ids.firstOrNull ?? b.cover ?? start.pages.first.ids.firstOrNull;
    final ids = [if (d.slots.isNotEmpty && photo != null) photo];
    // frames placed by hand belong to this shape: another shape starts from its own layout
    return PageSpec(id, ids, crop: [for (final _ in ids) p.crop.firstOrNull ?? '50% 50%'], text: {...p.text}, free: id == p.layout ? {...p.free} : null);
  }

  void setCoverLayout(String id) {
    if (id == b.pages.first.layout || coverAs(id) == null) return;
    _push(EditStep.cover);
    _setCover(id);
  }

  void _setCover(String id) {
    final c = coverAs(id);
    if (c != null) b.pages[0] = c;
  }

  // ----- 색 · 글자 -----
  void setCoverColor(String? hex) => _set(EditStep.color, b.coverColor, hex, () => b.coverColor = hex);
  void setPageColor(String? hex) => _set(EditStep.color, b.pageColor, hex, () => b.pageColor = hex);
  void setFont(String? css) => _set(EditStep.type, b.font, css, () => b.font = css);
  void setWeight(int w) => _set(EditStep.type, b.weight, w, () => b.weight = w);
  void setTextSize(String k) => _set(EditStep.type, b.textSize, k, () => b.textSize = k);
  void _set(EditStep s, Object? was, Object? now, void Function() f) {
    if (was == now) return;
    _push(s);
    f();
  }

  // ----- 제목·한 줄 -----
  void setText(int page, String key, String value) {
    if (page >= b.pages.length || b.pages[page].text[key] == value) return;
    _push(EditStep.words, 'text:$page:$key');
    b.pages[page].text[key] = value;
    if (page == 0 && key == 'title') b.title = value;
    typedPages.add(page);
  }

  /// Pages the words step walks: the cover and every page that had words or has them now (emptied ones stay).
  bool hasWords(int i) =>
      i == 0 || typedPages.contains(i) || [b.pages[i].text, start.pages[origin[i]].text].any((t) => t.values.any((v) => v.trim().isNotEmpty));

  List<String> get titleIdeas => {for (final t in b.texts.values) ...t.titles}.toList();

  // ----- 사진 -----
  /// Video [id] plays from [startMs] to [endMs] (forced into [clampTrim]'s rules); returns the clip as kept.
  Clip? setTrim(String id, int startMs, int endMs, {required bool movedStart}) {
    final v = b.pool.where((c) => c.id == id).firstOrNull;
    if (v == null || !v.shot.isVideo) return null;
    final (s, e) = clampTrim(startMs, endMs, v.shot.durationMs, movedStart: movedStart);
    final clip = Clip(id, s, e);
    if (clipOf(id) case final c? when c.startMs == s && c.endMs == e) return c;
    _push(EditStep.photos);
    b.clips = [for (final c in b.clips) if (c.id != id) c, clip];
    trimmed.add(id);
    return clip;
  }

  Clip? clipOf(String id) => b.clips.where((c) => c.id == id).firstOrNull;

  void setCrop(int page, int slot, String pos) {
    if (page >= b.pages.length) return;
    final p = b.pages[page];
    if (slot >= p.crop.length || p.crop[slot] == pos) return;
    _push(EditStep.photos);
    p.crop[slot] = pos;
    moved++;
  }

  // ----- 틀 (자유 다듬기) -----
  /// Frame [key] (`s<slot>` or `t:<text key>`) of [page] placed by hand; one undo, like a photo move.
  void setFrame(int page, String key, FreeFrame f) => setFrames(page, {key: f});

  /// Several frames of [page] at once (뒤로 보내기 moves the frames it goes under too): still one undo.
  void setFrames(int page, Map<String, FreeFrame> fs) {
    if (page >= b.pages.length) return;
    final free = b.pages[page].free;
    if (fs.entries.every((x) => free[x.key] == x.value)) return;
    _push(EditStep.photos);
    free.addAll(fs);
  }

  /// 처음 자리로: frame [key] goes back to the theme's layout.
  void clearFrame(int page, String key) {
    if (page >= b.pages.length || !b.pages[page].free.containsKey(key)) return;
    _push(EditStep.photos);
    b.pages[page].free.remove(key);
  }

  /// Frames that differ from how 다듬기 found them (the 확인 chip 「틀 n곳」).
  int get framesChanged {
    var n = 0;
    for (final (i, p) in b.pages.indexed) {
      final was = start.pages[origin[i]].free;
      n += {...p.free.keys, ...was.keys}.where((k) => p.free[k] != was[k]).length;
    }
    return n;
  }

  /// A gifted book keeps its photos: no swap, add or remove (its size, position and clips are still editable).
  bool get gifted => b.editLimited;

  /// The photo in [slot] becomes [newId] (the caller copies its file in).
  void swap(int page, int slot, String newId) {
    if (gifted) return;
    final p = b.pages[page];
    if (slot >= p.ids.length) return;
    _push(EditStep.photos);
    _replace(page, slot, newId);
    swapped++;
  }

  /// Take the photo in [slot] off the page: a design with the remaining slots closes the page up; else the next
  /// photo of the same day fills the slot ([alts], best first); else a one-photo page goes (never the cover).
  RemoveResult remove(int page, int slot, List<String> alts) {
    if (gifted) return RemoveResult.kept;
    final p = b.pages[page];
    if (slot >= p.ids.length) return RemoveResult.kept;
    final d = _def[p.layout];
    final rest = d == null || slot >= d.slots.length ? const <String>[] : ([...d.slots]..removeAt(slot));
    // a page closing up turns into a pose-series page only if it was one (those are only for a 연속 group)
    final fit = rest.isEmpty
        ? null
        : defs.where((x) => x.kind == d!.kind && x.id != d.id && !x.retired && (!isSeriesLayout(x) || isSeriesLayout(d)) && _same(x.slots, rest)).firstOrNull;
    final old = p.ids[slot];
    if (fit != null) {
      _push(EditStep.photos);
      b.pages[page] = PageSpec(fit.id, [...p.ids]..removeAt(slot), crop: [...p.crop]..removeAt(slot), text: _closeUp(p.text, slot, p.ids.length));
      _drop(old);
      removed++;
      return RemoveResult.closedUp;
    }
    final next = alts.where((a) => !_onPages(a)).firstOrNull;
    if (next != null) {
      _push(EditStep.photos);
      _replace(page, slot, next);
      removed++;
      return RemoveResult.filled;
    }
    if (page > 0 && p.ids.length == 1) {
      _push(EditStep.photos);
      b.pages.removeAt(page);
      origin.removeAt(page);
      _drop(old);
      removed++;
      return RemoveResult.pageDropped;
    }
    return RemoveResult.kept;
  }

  bool canUndo(EditStep s) => _hist[s]!.isNotEmpty;

  /// 되돌리기: step [s]'s last change goes back (a 처음으로 counts as one change).
  void undo(EditStep s) {
    final h = _hist[s]!;
    if (h.isEmpty) return;
    h.removeLast()(this);
    _lastTag = null;
  }

  /// Before a change in step [s]: what that step holds now goes on its history. A [tag] equal to the last one joins it.
  void _push(EditStep s, [Object? tag]) {
    if (tag != null && tag == _lastTag) return;
    _lastTag = tag;
    final h = _hist[s]!..add(_snapOf(s));
    if (h.length > 80) h.removeAt(0); // ponytail: fixed cap, changes older than the last 80 cannot be undone
  }

  // ----- 처음으로 -----
  /// Step [s] back to how 다듬기 found it; one 되돌리기 takes the whole reset back.
  void reset(EditStep s) {
    if (s == EditStep.check || !changed(s)) return;
    _push(s);
    switch (s) {
      case EditStep.cover:
        _setCover(start.pages.first.layout);
      case EditStep.color:
        b.coverColor = start.coverColor;
        b.pageColor = start.pageColor;
      case EditStep.type:
        b.font = start.font;
        b.textSize = start.textSize;
        b.weight = start.weight;
      case EditStep.words:
        b.title = start.title;
        for (final (i, o) in origin.indexed) {
          final was = start.pages[o].text;
          b.pages[i].text
            ..clear()
            ..addAll({for (final k in {...b.pages[i].text.keys, ...was.keys}) k: was[k] ?? ''});
        }
        typedPages.clear();
      case EditStep.photos:
        final text = {for (final (i, o) in origin.indexed) o: b.pages[i].text};
        final cover = b.pages.first;
        b.pages = [
          for (final (o, p) in start.pages.indexed)
            o == 0
                ? PageSpec(cover.layout, [...p.ids], crop: [...p.crop], text: text[0] ?? {...p.text}, free: cover.layout == p.layout ? {...p.free} : null)
                : PageSpec(p.layout, [...p.ids], crop: [...p.crop], text: text[o] ?? {...p.text}, free: {...p.free}),
        ];
        if (cover.ids.isEmpty) b.pages[0] = PageSpec(cover.layout, [], text: b.pages[0].text);
        origin = [for (var i = 0; i < b.pages.length; i++) i];
        b.picks = [...start.picks];
        b.cover = start.cover;
        b.spare = [...start.spare];
        _setCover(cover.layout); // the cover's slots follow its design, not the start cover's
        moved = swapped = removed = 0;
        b.clips = [...start.clips];
        trimmed.clear();
      case EditStep.check:
    }
  }

  bool changed(EditStep s) => switch (s) {
        EditStep.cover => b.pages.first.layout != start.pages.first.layout,
        EditStep.color => b.coverColor != start.coverColor || b.pageColor != start.pageColor,
        EditStep.type => b.font != start.font || b.textSize != start.textSize || b.weight != start.weight,
        EditStep.words => b.title != start.title || typedPages.isNotEmpty,
        EditStep.photos => moved + swapped + removed > 0 || trimmed.isNotEmpty || framesChanged > 0,
        EditStep.check => false,
      };
  bool get anyChange => EditStep.values.any(changed);

  /// Copies the edit into [into] — a copy of it, so later edits never reach [into] (a failed save + 버리기).
  void applyTo(Book into) {
    final c = _copy(b);
    into
      ..title = c.title
      ..coverColor = c.coverColor
      ..font = c.font
      ..textSize = c.textSize
      ..weight = c.weight
      ..pageColor = c.pageColor
      ..pages = c.pages
      ..picks = c.picks
      ..cover = c.cover
      ..spare = c.spare
      ..clips = c.clips
      ..texts = c.texts;
  }

  // ----- helpers -----
  bool _same(List<String> a, List<String> x) => a.length == x.length && [for (var i = 0; i < a.length; i++) a[i] == x[i]].every((e) => e);
  bool _onPages(String id) => b.pages.any((p) => p.ids.contains(id));

  void _replace(int page, int slot, String newId) {
    final p = b.pages[page], old = p.ids[slot];
    for (final k in _slotKeys(p.text, slot, p.ids.length)) {
      p.text[k] = ''; // the old photo's caption / time would sit under the new one
    }
    if (slot == 0) p.text.remove('where'); // the place line described the old photo
    p.ids[slot] = newId;
    p.crop[slot] = '50% 50%';
    swapPick(b, old, newId);
    if (b.cover == old) b.cover = newId;
  }

  void _drop(String id) {
    if (_onPages(id)) return;
    b.picks = [for (final x in b.picks) if (x.id != id) x];
    if (b.cover == id) b.cover = b.pages.first.ids.firstOrNull;
  }

  /// Text keys that belong to photo [slot]: numbered families (cap, cap2, cap3 / cap1..cap4) by number; on a
  /// one-photo page every caption-like key. A single key shared by several photos belongs to the page.
  static List<String> _slotKeys(Map<String, String> text, int slot, int photos) {
    final re = RegExp(r'^(.*?)(\d*)$');
    final fam = <String, List<(String, int)>>{};
    for (final k in text.keys) {
      final m = re.firstMatch(k)!;
      fam.putIfAbsent(m.group(1)!, () => []).add((k, m.group(2)!.isEmpty ? 0 : int.parse(m.group(2)!)));
    }
    const pageWide = {'title', 'period', 'dayline', 'day', 'date', 'index', 'mast', 'stamp', 'colophon'};
    final out = <String>[];
    for (final e in fam.entries) {
      if (pageWide.contains(e.key)) continue;
      if (e.value.length == 1 && e.value.first.$2 == 0) {
        if (photos == 1) out.add(e.value.first.$1);
        continue;
      }
      final one = e.value.any((x) => x.$2 == 1); // cap1..capN vs cap, cap2..
      for (final (k, n) in e.value) {
        if ((one ? n - 1 : (n == 0 ? 0 : n - 1)) == slot) out.add(k);
      }
    }
    return out;
  }

  /// Photo [slot] left the page: its numbered words go and the later photos' words move up one.
  static Map<String, String> _closeUp(Map<String, String> text, int slot, int photos) {
    final out = {...text};
    final keyAt = <int, Map<String, String>>{}; // slot -> family -> key
    for (var i = 0; i < photos; i++) {
      for (final k in _slotKeys(text, i, photos)) {
        keyAt.putIfAbsent(i, () => {})[RegExp(r'^(.*?)\d*$').firstMatch(k)!.group(1)!] = k;
      }
    }
    for (var i = slot; i < photos; i++) {
      for (final e in (keyAt[i] ?? const <String, String>{}).entries) {
        final next = keyAt[i + 1]?[e.key];
        out[e.value] = next == null ? '' : text[next] ?? '';
      }
    }
    return out;
  }

  /// What step [s] holds now, as a function that puts it back. Each step keeps only its own part of the book.
  _Undo _snapOf(EditStep s) {
    switch (s) {
      case EditStep.cover:
        final c = _pageJson(b.pages.first);
        return (e) => e.b.pages[0] = _keepText(_page(c), e.b.pages[0]);
      case EditStep.color:
        final (cc, pc) = (b.coverColor, b.pageColor);
        return (e) => e.b
          ..coverColor = cc
          ..pageColor = pc;
      case EditStep.type:
        final (f, z, w) = (b.font, b.textSize, b.weight);
        return (e) => e.b
          ..font = f
          ..textSize = z
          ..weight = w;
      case EditStep.words:
        final title = b.title, typed = {...typedPages};
        final text = {for (final (i, o) in origin.indexed) o: {...b.pages[i].text}};
        return (e) {
          e.b.title = title;
          for (final (i, o) in e.origin.indexed) {
            final t = text[o];
            if (t != null) {
              e.b.pages[i].text
                ..clear()
                ..addAll(t);
            }
          }
          e.typedPages
            ..clear()
            ..addAll(typed);
        };
      case EditStep.photos:
      case EditStep.check:
        final pages = [for (final p in b.pages) _pageJson(p)], org = [...origin], picks = [...b.picks], cover = b.cover;
        final spare = [...b.spare], clips = [...b.clips], trim = {...trimmed};
        final (mv, sw, rm) = (moved, swapped, removed);
        return (e) {
          // words typed since stay on a page that still holds the same photos (a swap or a removal changes them)
          final now = {for (final (i, o) in e.origin.indexed) o: e.b.pages[i]};
          e.b.pages = [
            for (final (i, j) in pages.indexed)
              if (now[org[i]] case final n? when e._same(n.ids, [...(j['ids'] as List).cast<String>()])) _keepText(_page(j), n) else _page(j),
          ];
          e.origin = [...org];
          e.b
            ..picks = [...picks]
            ..cover = cover
            ..spare = [...spare]
            ..clips = [...clips];
          e.trimmed
            ..clear()
            ..addAll(trim);
          e
            ..moved = mv
            ..swapped = sw
            ..removed = rm;
        };
    }
  }

  static Map<String, dynamic> _pageJson(PageSpec p) => jsonDecode(jsonEncode(p.toJson())) as Map<String, dynamic>;
  static PageSpec _page(Map<String, dynamic> j) => PageSpec.fromJson(jsonDecode(jsonEncode(j)) as Map<String, dynamic>);
  static PageSpec _keepText(PageSpec p, PageSpec from) {
    p.text
      ..clear()
      ..addAll(from.text);
    return p;
  }
}

typedef _Undo = void Function(BookEdit e);
