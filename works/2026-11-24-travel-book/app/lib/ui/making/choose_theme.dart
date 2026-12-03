// 어떤 책으로 만들까요? (mockup r33 1A, operator 11-29): before the picking (length sets the photo count). One large page
// of the chosen theme, rendered by the real book runtime from the person's photos (a stand-in until it is ready); it
// turns by itself every 2.8 s until touched, a swipe or a tap turns it; 7 theme chips change the theme; length and text below.
import 'dart:async';
import 'dart:io';
import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';

import '../../book/theme_preview.dart' show ThemeRender, samplePages, samplePhotoAsset, samplePhotoIds;
import '../../core/models.dart' show BookOptions;
import '../../core/plan_check.dart' show pickableThemes;
import '../new_book/draft.dart';
import '../tokens.dart';
import '../widgets.dart';

/// Page paper of each theme (the theme CSS).
const themePaper = {
  'a': Color(0xFFF4F3EF),
  'photo': Color(0xFFF4F2ED),
  'album': Color(0xFFEEE7DA),
  'b': Color(0xFFF4F2EC),
  'c': Color(0xFFF3EFE6),
  'diary': Color(0xFFF7F4EE),
  'mag': Color(0xFFF1EFEA),
};

/// What the recommendation looks at in the picked photos.
typedef PickStats = ({int photos, int portrait, int days, bool notes});

String recLength(int photos) => photos <= 20 ? 'short' : (photos <= 40 ? 'normal' : 'long');
String recText(String theme, bool notes) => theme == 'photo' ? 'photos' : (notes ? 'caption_essay' : 'caption');

/// What kind of trip each theme suits, and three words for how it looks (mockup r33).
const themeFit = {
  'a': ('풍경이 좋았던 여행', '큰 사진 · 넓은 여백 · 한 줄 캡션'),
  'photo': ('말이 필요 없는 여행', '글 없음 · 꽉 채운 사진 · 밤은 검은 쪽'),
  'album': ('여럿이 가서 사진이 많은 여행', '인화한 사진 · 날짜 도장 · 손메모'),
  'b': ('여러 곳을 들른 여행', '장소마다 번호 · 시각과 동네 · 짧은 메모'),
  'c': ('일정과 먹은 것을 남기고 싶은 여행', '모눈종이 · 빨간 펜 시각 · 크라프트 표지'),
  'diary': ('글로 남기고 싶은 여행', '글이 주인공 · 날짜가 제목 · 책 같은 본문'),
  'mag': ('화보 같은 사진이 있는 여행', '영문 제호 · 2단 기사 · 뽑아 쓴 한 문장'),
};

/// What sets each theme apart, in a few plain words (≤14 characters): shown under its cover in the theme row.
const themeCaption = {
  'a': '큰 사진, 넓은 여백',
  'photo': '글 없이 꽉 채워서',
  'album': '인화 사진에 손메모',
  'b': '장소마다 번호 카드',
  'c': '모눈종이에 빨간 펜',
  'diary': '글이 주인공',
  'mag': '영문 제호, 2단 기사',
};

const pageShadow = [BoxShadow(color: Color(0x40281A0A), blurRadius: 18, offset: Offset(0, 6))];

/// A light stand-in for a rendered page: the theme's paper with the person's photos.
/// [kind] 0 = cover (photo + big place title), 1 = one photo with margin, 2 = two photos.
class PagePreview extends StatelessWidget {
  final String theme, title;
  final int kind;
  final List<String> photos; // the first one or two are used
  final double w;
  const PagePreview({super.key, required this.theme, required this.title, required this.kind, required this.photos, required this.w});

  Widget _img(BuildContext c, String p) => ClipRRect(
        borderRadius: BorderRadius.circular(1.5),
        child: Image(image: sizedImage(c, p, w, w), fit: BoxFit.cover, width: double.infinity, height: double.infinity, gaplessPlayback: true),
      );

  @override
  Widget build(BuildContext context) {
    final m = w * .09, p0 = photos.first, p1 = photos.length > 1 ? photos[1] : photos.first;
    final words = theme != 'photo';
    Widget bars() => Padding(
          padding: EdgeInsets.only(top: m * .7),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            for (final f in const [.72, .46])
              Container(width: (w - 2 * m) * f, height: math.max(1.5, w * .018), margin: EdgeInsets.only(bottom: w * .022), color: const Color(0x332B2621)),
          ]),
        );
    final child = switch (kind) {
      0 when theme == 'mag' || theme == 'photo' => Stack(fit: StackFit.expand, children: [
          _img(context, p0),
          const DecoratedBox(
              decoration: BoxDecoration(gradient: LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, stops: [.5, 1], colors: [Color(0x00000000), Color(0x73000000)]))),
          Positioned(
            left: m,
            right: m,
            bottom: m,
            child: Text(title, maxLines: 2, overflow: TextOverflow.ellipsis, style: ui(w * .13, w: FontWeight.w800, color: Colors.white, h: 1.05)),
          ),
        ]),
      0 => Padding(
          padding: EdgeInsets.all(m),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Expanded(child: _img(context, p0)),
            SizedBox(height: m * .8),
            Text(title, maxLines: 1, overflow: TextOverflow.ellipsis, style: ui(w * .11, w: FontWeight.w800, h: 1.1)),
          ]),
        ),
      1 => Padding(
          padding: EdgeInsets.all(m * 1.3),
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [Expanded(child: _img(context, p0)), if (words) bars()]),
        ),
      _ => Padding(
          padding: EdgeInsets.all(m),
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Expanded(child: _img(context, p0)),
            SizedBox(height: m * .5),
            Expanded(child: _img(context, p1)),
            if (words) bars(),
          ]),
        ),
    };
    return Container(
      width: w,
      height: w * 4 / 3,
      clipBehavior: Clip.antiAlias,
      decoration: BoxDecoration(color: themePaper[theme] ?? C.paper, borderRadius: BorderRadius.circular(3)),
      child: child,
    );
  }
}

/// The photos page [kind] of theme number [ti] shows: always the bundled samples (offset per theme so the fans differ).
List<String> previewPhotos(String theme, int ti, int kind) {
  const n = 10;
  final at = ti * 3 + [0, 3, 5][kind % 3];
  return [samplePhotoAsset(samplePhotoIds[at % n]), samplePhotoAsset(samplePhotoIds[(at + 1) % n])];
}

class ChooseThemeScreen extends StatefulWidget {
  final NewBookDraft draft; // opts edited in place; theme null = [recommended]
  final String recommended;
  final List<String> photos; // picked photo paths, in time order
  final String title; // the place on the cover page
  final PickStats stats;
  final String? price; // "1,500원" on a paid book
  final String? lead, action; // before the picking: what the previews are made from, and what the button starts
  final VoidCallback onBack, onMake;
  final Future<void> Function()? onMore; // the other options (tone, format, …) on the old book-shape screen
  final int videos; // videos in the trip (the 영상 option shows only when there are some)
  final ThemeRender? render; // real page images (theme_preview.dart); null = the stand-ins only (tests)
  const ChooseThemeScreen({
    this.render,
    this.videos = 0,
    super.key,
    required this.draft,
    required this.recommended,
    required this.photos,
    required this.title,
    required this.stats,
    this.price,
    this.lead,
    this.action,
    required this.onBack,
    required this.onMake,
    this.onMore,
  });
  @override
  State<ChooseThemeScreen> createState() => _ChooseThemeScreenState();
}

class _ChooseThemeScreenState extends State<ChooseThemeScreen> {
  late final _order = pickableThemes; // a fixed order; the recommendation is marked, not moved first
  late final _chipKeys = [for (final _ in _order) GlobalKey()];
  late int _i;
  int _pg = 0, _dir = 1; // the page shown (0 = cover), and the way it last turned
  double _dx = 0; // the swipe so far
  Timer? _auto; // turns the page until the person touches it
  final _shots = <String, List<String>>{}; // theme -> rendered page images ([] = failed: the stand-ins stay)
  BookOptions get o => widget.draft.opts;
  String get _t => _order[_i];

  @override
  void initState() {
    super.initState();
    _preselect();
    _i = math.max(0, _order.indexOf(o.theme ?? widget.recommended));
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && !MediaQuery.disableAnimationsOf(context)) {
        _auto = Timer.periodic(const Duration(milliseconds: 2800), (_) => mounted ? _turn(1) : null);
      }
    });
    _renderAll();
  }

  /// First visit (or after "추천으로 되돌리기" on the more screen): everything at the recommendation.
  void _preselect() {
    if (o.theme != null) return;
    o
      ..theme = widget.recommended
      ..length = recLength(widget.stats.photos)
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
        got = await r(t, widget.photos, widget.title);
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
    super.dispose();
  }

  void _stopAuto() {
    _auto?.cancel();
    _auto = null;
  }

  void _turn(int d) => setState(() {
        _dir = d;
        _pg = (_pg + d) % samplePages[_t]!.length; // past the last page: back to the cover
      });

  void _select(int i) {
    _stopAuto(); // a chip tap is a touch too
    final was = o.theme;
    setState(() {
      _i = i;
      _pg = 0;
      _dir = 1;
      o.theme = _order[i];
      if (o.theme == 'photo') {
        o.textAmount = 'photos';
      } else if (was == 'photo') {
        o.textAmount = recText(o.theme!, widget.stats.notes);
      }
    });
    final c = _chipKeys[i].currentContext;
    if (c != null) Scrollable.ensureVisible(c, alignment: .5, duration: const Duration(milliseconds: 250));
  }

  /// One theme in the row: its cover (rendered once ready, the stand-in until then), its name and what sets it apart.
  Widget _chip(int i) {
    final t = _order[i], on = i == _i, shot = _shots[t], w = _cardW;
    final cover = shot != null && shot.isNotEmpty
        ? ClipRRect(
            borderRadius: BorderRadius.circular(3),
            child: Image(
              image: ResizeImage(FileImage(File(shot[0])), width: (w * MediaQuery.devicePixelRatioOf(context)).round()),
              width: w,
              height: w * 4 / 3,
              fit: BoxFit.cover,
              gaplessPlayback: true,
              errorBuilder: (_, e, _) => PagePreview(theme: t, title: widget.title, kind: 0, photos: previewPhotos(t, i, 0), w: w),
            ),
          )
        : PagePreview(theme: t, title: widget.title, kind: 0, photos: previewPhotos(t, i, 0), w: w);
    return GestureDetector(
      key: _chipKeys[i],
      behavior: HitTestBehavior.opaque,
      onTap: () => _select(i),
      child: Container(
        width: w + 6,
        margin: const EdgeInsets.only(right: 8),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Container(
            padding: const EdgeInsets.all(2),
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(5),
              border: Border.all(color: on ? C.ink : Colors.transparent, width: 1.5),
            ),
            child: cover,
          ),
          const SizedBox(height: 5),
          Text.rich(
            TextSpan(text: themeNames[t], children: [
              if (t == widget.recommended) TextSpan(text: ' 추천', style: ui(9.5, w: FontWeight.w700, color: C.oak2)),
            ]),
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: ui(12.5, w: on ? FontWeight.w800 : FontWeight.w600, color: C.ink),
          ),
          Text(themeCaption[t]!, maxLines: 2, style: ui(10.5, color: C.ink2, h: 1.3)),
        ]),
      ),
    );
  }

  static const _cardW = 78.0;

  /// Page [k] of theme [t]: the rendered image once it is there, the light stand-in until then.
  Widget _page(String t, int k, double w) {
    final shot = _shots[t], kind = k == 0 ? 0 : 2 - k % 2;
    Widget stand() => PagePreview(theme: t, title: widget.title, kind: kind, photos: previewPhotos(t, _order.indexOf(t), kind), w: w);
    return Container(
      key: ValueKey('$t/$k'), // the same key for both: the image replaces the stand-in without a turn
      decoration: const BoxDecoration(boxShadow: pageShadow),
      child: shot != null && k < shot.length
          ? ClipRRect(
              borderRadius: BorderRadius.circular(3),
              child: Image(
                image: ResizeImage(FileImage(File(shot[k])), width: (w * MediaQuery.devicePixelRatioOf(context)).round()),
                width: w,
                height: w * 4 / 3,
                fit: BoxFit.cover,
                gaplessPlayback: true,
                errorBuilder: (_, e, _) {
                  debugPrint('theme preview image failed: $e');
                  return stand();
                },
              ),
            )
          : stand(),
    );
  }

  /// d1 (r39): one card, a row per choice: the name on the left, the choices on the right. The recommended value is
  /// preselected and carries the small brown dot; a row that does not apply is not there (no videos, a words-free theme).
  Widget _optionsCard(PickStats s, String lenRec, String textRec, bool noWords) {
    final print = o.format != 'phone'; // print formats want the original files (set on the more screen)
    final rows = <Widget>[
      OptRow('길이', [for (final l in lengthNames.keys) OptChoice(l, '${lengthNames[l]!} ${lengthPages[l]}', rec: l == lenRec)], o.length,
          (v) => setState(() => o.length = v)),
      if (!noWords)
        OptRow('글', [
          for (final (k, l) in const [('photos', '사진만'), ('caption', '짧은 캡션'), ('caption_essay', '캡션 + 글')]) OptChoice(k, l, rec: k == textRec),
        ], o.textAmount, (v) => setState(() => o.textAmount = v)),
      OptRow('사람 사진', const [OptChoice('mix', '섞어서', rec: true), OptChoice('scenery', '풍경 위주'), OptChoice('people', '사람 위주')], o.people,
          (v) => setState(() => o.people = v)),
      if (widget.videos > 0)
        OptRow('영상', const [OptChoice('video', '넣기', rec: true), OptChoice('photos', '빼기')], o.extras.contains('video') ? 'video' : 'photos',
            (v) => setState(() => v == 'video' ? o.extras.add('video') : o.extras.remove('video')),
            note: '${widget.videos}개'),
      OptRow('화질', const [OptChoice('reduced', '가볍게', rec: true), OptChoice('original', '원본 · 인쇄용')], print ? 'original' : o.quality,
          (v) => setState(() => o.quality = v),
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

  @override
  Widget build(BuildContext context) {
    final s = widget.stats, t = _t, rec = t == widget.recommended, pages = samplePages[t]!;
    final mq = MediaQuery.of(context), still = MediaQuery.disableAnimationsOf(context);
    final pageH = (mq.size.height - mq.padding.vertical - 620).clamp(180.0, 400.0), w = pageH * .75;
    final lenRec = recLength(s.photos), textRec = recText(t, s.notes), noWords = t == 'photo';
    return NbScaffold(
      onBack: widget.onBack,
      title: '어떤 책으로 만들까요?',
      lead: widget.lead ?? '샘플 사진으로 모양을 미리 봐요. 책은 고른 ${fmtInt(s.photos)}장으로 만들어요',
      body: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        SizedBox(
          height: 78 * 4 / 3 + 5 + 4 + 5 + 17 + 28,
          // all 7 built (not a lazy list), so the chosen one can always be scrolled into view
          child: SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            clipBehavior: Clip.none,
            child: Row(crossAxisAlignment: CrossAxisAlignment.stretch, children: [for (var i = 0; i < _order.length; i++) _chip(i)]),
          ),
        ),
        const SizedBox(height: 12),
        // a tap or a swipe to the left turns to the next page, to the right back; any touch stops the turning by itself
        GestureDetector(
          key: const ValueKey('theme-page'),
          behavior: HitTestBehavior.opaque,
          onTap: () {
            _stopAuto();
            _turn(1);
          },
          onHorizontalDragStart: (_) {
            _stopAuto();
            _dx = 0;
          },
          onHorizontalDragUpdate: (e) => _dx += e.delta.dx,
          onHorizontalDragEnd: (e) {
            final v = e.primaryVelocity ?? 0;
            if (_dx.abs() > 36 || v.abs() > 300) _turn((_dx.abs() > 36 ? _dx : v) < 0 ? 1 : -1);
          },
          child: SizedBox(
            height: pageH,
            child: ClipRect(
              child: AnimatedSwitcher(
                duration: Duration(milliseconds: still ? 0 : 380),
                switchInCurve: Curves.easeOutCubic,
                switchOutCurve: Curves.easeInCubic,
                transitionBuilder: (child, a) {
                  // the new page comes in from the side it was turned from, the old one leaves the other way
                  final dx = (child.key == ValueKey('$t/$_pg') ? _dir : -_dir) * .45;
                  return FadeTransition(
                    opacity: a,
                    child: SlideTransition(position: Tween(begin: Offset(dx, 0), end: Offset.zero).animate(a), child: child),
                  );
                },
                child: _page(t, _pg, w),
              ),
            ),
          ),
        ),
        const SizedBox(height: 11),
        Center(
          child: SizedBox(
            width: w,
            child: Row(children: [
              for (var k = 0; k < pages.length; k++)
                Expanded(
                  child: Container(
                    height: 3,
                    margin: EdgeInsets.only(right: k < pages.length - 1 ? 4 : 0),
                    decoration: BoxDecoration(color: k <= _pg ? C.ink : C.line, borderRadius: BorderRadius.circular(2)),
                  ),
                ),
            ]),
          ),
        ),
        const SizedBox(height: 6),
        Text('${_pg + 1} / ${pages.length} · ${pages[_pg].$4}', textAlign: TextAlign.center, style: ui(11, color: C.ink2)),
        const SizedBox(height: 6),
        Row(mainAxisAlignment: MainAxisAlignment.center, children: [
          Text(themeNames[t]!, style: ui(17, w: FontWeight.w700, h: 1.3)),
          if (rec)
            Container(
              margin: const EdgeInsets.only(left: 6),
              padding: const EdgeInsets.fromLTRB(6, 2, 6, 3),
              decoration: BoxDecoration(color: C.ink, borderRadius: BorderRadius.circular(6)),
              child: Text('추천', style: ui(10.5, w: FontWeight.w700, color: C.paper)),
            ),
        ]),
        Text.rich(
          TextSpan(children: [TextSpan(text: themeFit[t]!.$1, style: ui(12.5, w: FontWeight.w700, color: C.ink)), const TextSpan(text: '에 어울려요')]),
          textAlign: TextAlign.center,
          style: ui(12.5, color: C.body, h: 1.45),
        ),
        Text(themeFit[t]!.$2, textAlign: TextAlign.center, style: ui(11.5, color: C.ink2, h: 1.4)),
        const SizedBox(height: 14),
        _optionsCard(s, lenRec, textRec, noWords),
        Padding(
          padding: const EdgeInsets.fromLTRB(4, 9, 4, 0),
          child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
            const Padding(padding: EdgeInsets.only(top: 5), child: _Dot(C.oak2)),
            const SizedBox(width: 6),
            Expanded(child: Text('사진 ${fmtInt(s.photos)}장 · ${s.days}일에 맞춘 추천이에요', style: ui(11.5, color: C.ink2, h: 1.4))),
          ]),
        ),
        if (widget.onMore != null)
          Align(
            alignment: Alignment.centerLeft,
            child: GestureDetector(
              behavior: HitTestBehavior.opaque,
              onTap: () async {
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
              },
              child: Padding(
                padding: const EdgeInsets.fromLTRB(4, 14, 2, 2),
                child: Row(children: [
                  Text('더 고르기', style: ui(13, w: FontWeight.w700)),
                  const SizedBox(width: 8),
                  Expanded(child: Text('말투 · 장 나누기 · 넣을 쪽 · 판형', maxLines: 1, overflow: TextOverflow.ellipsis, style: ui(12, color: C.ink2))),
                  const Icon(Icons.chevron_right, size: 20, color: C.ink2),
                ]),
              ),
            ),
          ),
      ]),
      foot: [Btn(widget.action ?? (widget.price == null ? '이 모양으로 책 만들기' : '이 모양으로 책 만들기 · ${widget.price}'), onTap: widget.onMake)],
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
