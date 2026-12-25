// 어떤 책으로 만들까요? (r56, operator 12-25): 4/4 of a new book, before the picking (the length sets how many photos are
// picked). A large page of the chosen theme with the next one showing beside it, drawn by the real book runtime from the
// bundled sample photos (blank paper until it is ready); it turns by itself until touched, a tap shows it full screen. All
// six themes in one row under it, and the other choices folded into one line. The price is on this screen only.
import 'dart:async';
import 'dart:io';
import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';

import '../../book/theme_preview.dart' show ThemeRender, samplePagesOf;
import '../../core/models.dart' show BookOptions;
import '../../core/plan_check.dart' show pickableThemes;
import '../new_book/draft.dart';
import '../tokens.dart';
import '../widgets.dart';

/// Page paper of each theme (the theme CSS).
const themePaper = {
  'a': Color(0xFFF4F3EF),
  'photo': Color(0xFFFFFFFF),
  'album': Color(0xFFEEE7DA),
  'b': Color(0xFFE9EDEC),
  'c': Color(0xFFF3EFE6),
  'diary': Color(0xFFFBF2DF),
  'mag': Color(0xFFFCFCFA),
};

/// What the recommendation looks at: the trip's photos, its days, and whether a diary was put in.
typedef PickStats = ({int photos, int days, bool notes});

/// A short book for a small trip, a long one for a big one (starting values; the person can change it).
String recLength(int photos, int days) => photos < 60 ? 'short' : (photos <= 700 && days <= 6 ? 'normal' : 'long');
String recText(String theme, bool notes) => theme == 'photo' ? 'photos' : (notes ? 'caption_essay' : 'caption');

/// How each theme looks, in a few plain words.
const themeLook = {
  'a': '큰 사진 · 넓은 여백 · 한 줄 캡션',
  'photo': '글 없음 · 꽉 채운 사진 · 밤은 검은 쪽',
  'album': '인화한 사진 · 날짜 도장 · 손메모',
  'b': '장소마다 번호 · 시각과 동네 · 짧은 메모',
  'c': '모눈종이 · 빨간 펜 시각 · 크라프트 표지',
  'diary': '글이 주인공 · 날짜가 제목 · 책 같은 본문',
  'mag': '영문 제호 · 2단 기사 · 번호 붙인 안내',
};

const pageShadow = [BoxShadow(color: Color(0x40281A0A), blurRadius: 18, offset: Offset(0, 6))];

class ChooseThemeScreen extends StatefulWidget {
  final NewBookDraft draft; // opts edited in place; theme null = [recommended]
  final String recommended;
  final String title; // the title on the sample cover
  final PickStats stats;
  final String? note; // under the length line: what happens to the money
  final String action; // what the button starts
  final String? step; // "4 / 4"
  final VoidCallback onBack, onMake;
  final Future<void> Function()? onMore; // the other options (tone, format, …) on the old book-shape screen
  final int videos; // videos in the trip (the 영상 option shows only when there are some)
  final ThemeRender? render; // real page images (theme_preview.dart); null = blank paper only (tests)
  const ChooseThemeScreen({
    this.render,
    this.videos = 0,
    super.key,
    required this.draft,
    required this.recommended,
    required this.title,
    required this.stats,
    this.note,
    this.action = '이 모양으로 책 만들기',
    this.step,
    required this.onBack,
    required this.onMake,
    this.onMore,
  });
  @override
  State<ChooseThemeScreen> createState() => _ChooseThemeScreenState();
}

class _ChooseThemeScreenState extends State<ChooseThemeScreen> {
  late final _order = pickableThemes;
  late int _i;
  int _pg = 0; // the page in front (0 = cover)
  PageController? _pc; // its viewportFraction follows the screen
  Timer? _auto; // turns the page until the person touches it
  final _shots = <String, List<String>>{}; // theme -> rendered page images ([] = failed: the paper stays)
  BookOptions get o => widget.draft.opts;
  String get _t => _order[_i];

  @override
  void initState() {
    super.initState();
    _preselect();
    _i = math.max(0, _order.indexOf(o.theme ?? widget.recommended));
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && !MediaQuery.disableAnimationsOf(context)) {
        _auto = Timer.periodic(const Duration(milliseconds: 2800), (_) => mounted ? _next() : null);
      }
    });
    _renderAll();
  }

  /// First visit (or after "추천으로 되돌리기" on the more screen): everything at the recommendation.
  void _preselect() {
    if (o.theme != null) return;
    o
      ..theme = widget.recommended
      ..length = recLength(widget.stats.photos, widget.stats.days)
      ..textAmount = recText(widget.recommended, widget.stats.notes);
  }

  /// The chosen theme first, then the others in the background, one at a time (each is a headless WebView).
  Future<void> _renderAll() async {
    final r = widget.render;
    if (r == null) return;
    while (mounted) {
      final t = [_t, ..._order].where((x) => !_shots.containsKey(x)).firstOrNull;
      if (t == null) return;
      List<String> got;
      try {
        got = await r(t, widget.title);
      } catch (e) {
        debugPrint('theme preview $t failed: $e');
        got = const [];
      }
      if (mounted) setState(() => _shots[t] = got);
    }
  }

  @override
  void dispose() {
    _auto?.cancel();
    _pc?.dispose();
    super.dispose();
  }

  void _stopAuto() {
    _auto?.cancel();
    _auto = null;
  }

  void _next() {
    final c = _pc;
    if (c == null || !c.hasClients) return;
    _pg + 1 >= samplePagesOf(_t).length
        ? c.jumpToPage(0)
        : c.nextPage(duration: const Duration(milliseconds: 420), curve: Curves.easeInOutCubic);
  }

  void _select(int i) {
    _stopAuto(); // a tap on a theme is a touch too
    final was = o.theme;
    setState(() {
      _i = i;
      _pg = 0;
      o.theme = _order[i];
      if (o.theme == 'photo') {
        o.textAmount = 'photos';
      } else if (was == 'photo') {
        o.textAmount = recText(o.theme!, widget.stats.notes);
      }
    });
    if (_pc?.hasClients ?? false) _pc!.jumpToPage(0);
  }

  /// Page [k] of theme [t], [w] wide: the rendered image, or the theme's blank paper until it is there (never a drawing
  /// that turns into something else).
  Widget _page(String t, int k, double w) {
    final shot = _shots[t];
    final paper = Container(width: w, height: w * 4 / 3, color: themePaper[t]);
    return ClipRRect(
      borderRadius: BorderRadius.circular(3),
      child: AnimatedSwitcher(
        duration: Duration(milliseconds: MediaQuery.disableAnimationsOf(context) ? 0 : 260),
        child: shot != null && k < shot.length
            ? Image(
                key: ValueKey(shot[k]),
                image: ResizeImage(FileImage(File(shot[k])), width: (w * MediaQuery.devicePixelRatioOf(context)).round()),
                width: w,
                height: w * 4 / 3,
                fit: BoxFit.cover,
                gaplessPlayback: true,
                errorBuilder: (_, e, _) {
                  debugPrint('theme preview image failed: $e');
                  return paper;
                },
              )
            : paper,
      ),
    );
  }

  /// The sample book over the whole screen, from the page in front.
  void _open() {
    _stopAuto();
    final t = _t, n = _shots[t]?.length ?? 0, pc = PageController(initialPage: _pg);
    if (n == 0) return pc.dispose(); // still being drawn: nothing to enlarge
    showDialog<void>(
      context: context,
      barrierColor: const Color(0xFFE6DDCF),
      builder: (c) {
        final size = MediaQuery.sizeOf(c), w = math.min(size.width - 24, (size.height - 170) * .75);
        return GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTap: () => Navigator.of(c).pop(),
          child: SafeArea(
            child: Column(children: [
              Align(
                alignment: Alignment.centerRight,
                child: Semantics(button: true, label: '닫기', child: const SizedBox(width: 52, height: 52, child: Icon(Icons.close_rounded, size: 24, color: C.ink))),
              ),
              Expanded(
                child: PageView.builder(
                  controller: pc,
                  itemCount: n,
                  itemBuilder: (_, k) => Center(child: Container(decoration: const BoxDecoration(boxShadow: pageShadow), child: _page(t, k, w))),
                ),
              ),
              Padding(
                padding: const EdgeInsets.fromLTRB(20, 12, 20, 24),
                child: Text('${themeNames[t]} · 샘플이에요', style: ui(13, color: C.body).copyWith(decoration: TextDecoration.none)),
              ),
            ]),
          ),
        );
      },
    ).whenComplete(() => Future<void>.delayed(const Duration(milliseconds: 400), pc.dispose)); // after the dialog has faded
  }

  /// One theme of the row: its cover and its name.
  Widget _chip(int i, double w) {
    final t = _order[i], on = i == _i;
    return Semantics(
      button: true,
      selected: on,
      child: GestureDetector(
        key: ValueKey('theme-$t'),
        behavior: HitTestBehavior.opaque,
        onTap: () => _select(i),
        child: Column(children: [
          Container(
            padding: const EdgeInsets.all(2),
            decoration: BoxDecoration(borderRadius: BorderRadius.circular(5), border: Border.all(color: on ? C.ink : Colors.transparent, width: 2)),
            child: _page(t, 0, w - 8),
          ),
          const SizedBox(height: 4),
          FittedBox(
            fit: BoxFit.scaleDown,
            child: Text(themeNames[t]!, maxLines: 1, style: ui(11.5, w: on ? FontWeight.w800 : FontWeight.w500, color: on ? C.ink : C.body)),
          ),
        ]),
      ),
    );
  }

  /// d1 (r39): one card, a row per choice: the name on the left, the choices on the right. The recommended value is
  /// preselected and carries the small brown dot; a row that does not apply is not there (no videos, a words-free theme).
  Widget _optionsCard(void Function(VoidCallback f) set) {
    final s = widget.stats, noWords = _t == 'photo', lenRec = recLength(s.photos, s.days), textRec = recText(_t, s.notes);
    final print = o.format != 'phone'; // print formats want the original files (set on the more screen)
    final rows = <Widget>[
      OptRow('길이', [for (final l in lengthNames.keys) OptChoice(l, '${lengthNames[l]!} ${lengthPages[l]}', rec: l == lenRec)], o.length,
          (v) => set(() => o.length = v)),
      if (!noWords)
        OptRow('글', [
          for (final (k, l) in const [('photos', '사진만'), ('caption', '짧은 캡션'), ('caption_essay', '캡션 + 글')]) OptChoice(k, l, rec: k == textRec),
        ], o.textAmount, (v) => set(() => o.textAmount = v)),
      OptRow('사람 사진', const [OptChoice('mix', '섞어서', rec: true), OptChoice('scenery', '풍경 위주'), OptChoice('people', '사람 위주')], o.people,
          (v) => set(() => o.people = v)),
      if (widget.videos > 0)
        OptRow('영상', const [OptChoice('video', '넣기', rec: true), OptChoice('photos', '빼기')], o.extras.contains('video') ? 'video' : 'photos',
            (v) => set(() => v == 'video' ? o.extras.add('video') : o.extras.remove('video')),
            note: '${widget.videos}개'),
      OptRow('화질', const [OptChoice('reduced', '가볍게', rec: true), OptChoice('original', '원본 · 인쇄용')], print ? 'original' : o.quality,
          (v) => set(() => o.quality = v),
          locked: print, note: print ? '인쇄 판형' : null),
    ];
    return Container(
      key: const ValueKey('options-card'),
      padding: const EdgeInsets.symmetric(horizontal: 12),
      decoration: BoxDecoration(color: C.card, borderRadius: BorderRadius.circular(18), border: Border.all(color: C.cardEdge)),
      child: Column(children: [
        for (final (i, r) in rows.indexed) ...[
          if (i > 0) const Divider(height: 1, thickness: 1, color: C.line),
          r,
        ],
      ]),
    );
  }

  Future<void> _options() async {
    _stopAuto();
    var more = false;
    await showSheet<void>(
      context,
      (c) => StatefulBuilder(
        builder: (c, set) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, mainAxisSize: MainAxisSize.min, children: [
          Text('길이와 글', style: ui(17, w: FontWeight.w700)),
          const SizedBox(height: 12),
          _optionsCard((f) {
            set(f);
            setState(() {});
          }),
          Padding(
            padding: const EdgeInsets.fromLTRB(4, 9, 4, 0),
            child: Row(children: [const _Dot(C.oak2), const SizedBox(width: 6), Text('추천', style: ui(11.5, color: C.ink2))]),
          ),
          if (widget.onMore != null)
            GestureDetector(
              behavior: HitTestBehavior.opaque,
              onTap: () {
                more = true;
                Navigator.of(c).pop();
              },
              child: Padding(
                padding: const EdgeInsets.fromLTRB(4, 14, 2, 14),
                child: Row(children: [
                  Text('더 고르기', style: ui(13, w: FontWeight.w700)),
                  const SizedBox(width: 8),
                  Expanded(child: Text('말투 · 장 나누기 · 넣을 쪽 · 판형', maxLines: 1, overflow: TextOverflow.ellipsis, style: ui(12, color: C.ink2))),
                  const Icon(Icons.chevron_right, size: 20, color: C.ink2),
                ]),
              ),
            )
          else
            const SizedBox(height: 14),
          Btn('확인', onTap: () => Navigator.of(c).pop()),
        ]),
      ),
    );
    if (!more || !mounted) return;
    await widget.onMore!();
    if (!mounted) return;
    setState(() {
      _preselect();
      final i = _order.indexOf(o.theme ?? widget.recommended);
      if (i >= 0 && i != _i) {
        _i = i;
        _pg = 0;
      }
    });
  }

  /// "보통 약 24쪽 · 짧은 캡션": what is chosen now, folded into one line.
  Widget _optionsLine() {
    final chips = [
      '${lengthNames[o.length]} 약 ${lengthPages[o.length]}쪽',
      if (_t != 'photo') const {'photos': '사진만', 'caption': '짧은 캡션', 'caption_essay': '캡션 + 글'}[o.textAmount]!,
      if (o.people != 'mix') o.people == 'people' ? '사람 위주' : '풍경 위주',
      if (widget.videos > 0) o.extras.contains('video') ? '영상 넣기' : '영상 빼기',
      if (o.format != 'phone') '인쇄 판형',
    ];
    return Semantics(
      button: true,
      child: GestureDetector(
        key: const ValueKey('options-line'),
        behavior: HitTestBehavior.opaque,
        onTap: _options,
        child: Container(
          padding: const EdgeInsets.fromLTRB(12, 9, 10, 9),
          decoration: cardDeco(),
          child: Row(children: [
            Expanded(
              child: Wrap(spacing: 6, runSpacing: 5, children: [
                for (final c in chips)
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
                    decoration: BoxDecoration(color: C.tint, borderRadius: BorderRadius.circular(14)),
                    child: Text(c, style: ui(12, w: FontWeight.w600, h: 1.2)),
                  ),
              ]),
            ),
            const SizedBox(width: 8),
            Text('바꾸기', style: ui(13, w: FontWeight.w700)),
            const Icon(Icons.chevron_right, size: 18, color: C.ink),
          ]),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final s = widget.stats, t = _t, pages = samplePagesOf(t);
    final mq = MediaQuery.of(context), width = mq.size.width, text = mq.textScaler.scale(1);
    final row = math.min(width - 40, maxContentW), chipW = (row - 5.0 * (_order.length - 1)) / _order.length;
    // what the rest of the screen takes: the preview gets the room that is left, so nothing scrolls on a usual phone
    final rest = 44 + 54 + 16 + 44 * text + 12 + (chipW - 8) * 4 / 3 + 12 + 18 * text + 12 + 46 * text + 8 + (widget.note == null ? 18 : 36) * text + 92;
    final pageH = (mq.size.height - mq.padding.vertical - rest).clamp(200.0, 460.0), w = math.min(pageH * .75, width * .72);
    final frac = ((w + 14) / width).clamp(.2, 1.0);
    if (_pc == null || (_pc!.viewportFraction - frac).abs() > .002) {
      final old = _pc;
      _pc = PageController(initialPage: _pg, viewportFraction: frac);
      if (old != null) WidgetsBinding.instance.addPostFrameCallback((_) => old.dispose());
    }
    return NbScaffold(
      onBack: widget.onBack,
      right: widget.step == null ? null : topLabel(widget.step!),
      title: '어떤 책으로 만들까요?',
      body: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        // a swipe turns the page, a tap opens the sample large; any touch stops the turning by itself
        Listener(
          onPointerDown: (_) => _stopAuto(),
          child: SizedBox(
            key: const ValueKey('theme-page'),
            height: w * 4 / 3 + 8,
            child: OverflowBox(
              maxWidth: width, // out to the screen's edges: the pages beside it show
              child: PageView.builder(
                controller: _pc,
                clipBehavior: Clip.none,
                itemCount: pages.length,
                onPageChanged: (k) => setState(() => _pg = k),
                itemBuilder: (_, k) => Align(
                  alignment: Alignment.topCenter,
                  child: Semantics(
                    button: true,
                    label: '크게 보기',
                    child: GestureDetector(
                      onTap: k == _pg ? _open : () => _pc!.animateToPage(k, duration: const Duration(milliseconds: 300), curve: Curves.easeOutCubic),
                      child: Stack(children: [
                        Container(decoration: const BoxDecoration(boxShadow: pageShadow), child: _page(t, k, w)),
                        if (k == _pg && (_shots[t]?.isNotEmpty ?? false))
                          Positioned(
                            right: 7,
                            top: 7,
                            child: Container(
                              width: 28,
                              height: 28,
                              decoration: const BoxDecoration(color: Color(0x8C2B2621), shape: BoxShape.circle),
                              child: const Icon(Icons.zoom_out_map_rounded, size: 15, color: Colors.white),
                            ),
                          ),
                      ]),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
        const SizedBox(height: 8),
        Text(themeNames[t]!, key: const ValueKey('theme-name'), textAlign: TextAlign.center, style: ui(17, w: FontWeight.w700, h: 1.3)),
        Text(themeLook[t]!, textAlign: TextAlign.center, maxLines: 1, overflow: TextOverflow.ellipsis, style: ui(12.5, color: C.body, h: 1.45)),
        const SizedBox(height: 12),
        Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          for (var i = 0; i < _order.length; i++) ...[if (i > 0) const SizedBox(width: 5), SizedBox(width: chipW, child: _chip(i, chipW))],
        ]),
        const SizedBox(height: 12),
        _optionsLine(),
        const SizedBox(height: 8),
        Text(
          [if (o.length == recLength(s.photos, s.days)) '사진 ${fmtInt(s.photos)}장 · ${s.days == 1 ? '당일' : '${s.days}일'} 여행에 맞춘 길이예요' else '사진 ${fmtInt(s.photos)}장 · ${s.days == 1 ? '당일' : '${s.days}일'} 여행', if (widget.note != null) widget.note!].join('\n'),
          textAlign: TextAlign.center,
          style: ui(12, color: C.ink2, h: 1.45),
        ),
      ]),
      foot: [Btn(widget.action, onTap: widget.onMake)],
    );
  }
}

class _Dot extends StatelessWidget {
  final Color color;
  const _Dot(this.color);
  @override
  Widget build(BuildContext context) => Container(width: 5, height: 5, decoration: BoxDecoration(color: color, shape: BoxShape.circle));
}

class OptChoice {
  final String value, label;
  final bool rec; // the recommended one: carries the brown dot
  const OptChoice(this.value, this.label, {this.rec = false});
}

/// One row of the options card: the name (and a small note) on the left, the choices on the right.
class OptRow extends StatelessWidget {
  final String label;
  final String? note;
  final List<OptChoice> choices;
  final String value;
  final ValueChanged<String> onChanged;
  final bool locked;
  const OptRow(this.label, this.choices, this.value, this.onChanged, {super.key, this.note, this.locked = false});
  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 8),
        child: Row(children: [
          SizedBox(
            width: 78,
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(label, style: ui(13, w: FontWeight.w700, h: 1.25)),
              if (note != null) Text(note!, style: ui(11, color: C.ink2, h: 1.25)),
            ]),
          ),
          Expanded(
            child: IgnorePointer(
              ignoring: locked,
              child: Opacity(
                opacity: locked ? .55 : 1,
                child: Container(
                  padding: const EdgeInsets.all(3),
                  decoration: BoxDecoration(color: C.tint, borderRadius: BorderRadius.circular(14)),
                  child: Row(children: [
                    for (final c in choices)
                      Expanded(
                        child: GestureDetector(
                          behavior: HitTestBehavior.opaque,
                          onTap: () => onChanged(c.value),
                          child: Container(
                            height: 36,
                            alignment: Alignment.center,
                            decoration: BoxDecoration(color: c.value == value ? C.ink : Colors.transparent, borderRadius: BorderRadius.circular(11)),
                            child: Row(mainAxisSize: MainAxisSize.min, children: [
                              if (c.rec) ...[_Dot(c.value == value ? C.oak1 : C.oak2), const SizedBox(width: 4)],
                              Flexible(
                                child: Text(c.label,
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: ui(12.5, w: c.value == value ? FontWeight.w700 : FontWeight.w600, color: c.value == value ? C.paper : C.ink)),
                              ),
                            ]),
                          ),
                        ),
                      ),
                  ]),
                ),
              ),
            ),
          ),
        ]),
      );
}
