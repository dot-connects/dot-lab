// D1 first run (mockups/r37-onboarding-b): ONE stage behind a three-page pager. A pile of 18 polaroids (2,282 장) is
// sorted into date rows (44 장) and bound into one book (1 권). The photos never page: they move between three poses,
// one AnimationController per slide (enter, sort, bind). Every frame only changes Transform / Opacity values.
// The permission request is the caller's job.
import 'dart:math' as math;
import 'dart:ui' show ImageFilter;

import 'package:material_ui/material_ui.dart';

import '../core/library.dart' show freeBooks;
import 'price_sheet.dart' show priceLine;
import 'tokens.dart';
import 'widgets.dart';

const _p = 'assets/sample/';
const _settle = Cubic(.22, 1, .36, 1), _spring = Cubic(.34, 1.45, .64, 1);
const _stageW = 360.0, _stageH = 400.0;
const _oy = 44.0; // the mockup's y values are on its 780 dp phone; the stage starts 44 dp down

// (photo, pile x, pile y, pile rotation in degrees, row, col, kind) — row -1 = dropped. z-order = list order.
const _items = [
  ('d5', 70, 186, -12, -1, 0, 'blur'), ('hyeopjae', 172, 176, 6, 0, 0, ''), ('haenyeo', 270, 190, 10, 0, 2, ''),
  ('udo', 100, 226, -8, -1, 0, 'burst'), ('udo', 116, 234, 1, -1, 0, 'burst'), ('udo', 134, 244, -4, 1, 0, ''),
  ('tangerine', 300, 266, -8, 0, 3, ''), ('hallasan', 222, 242, 14, -1, 0, 'blur'), ('haenyeo_2', 56, 296, 8, 1, 1, ''),
  ('seongsan', 252, 322, 5, 1, 3, ''), ('shot', 92, 352, -13, -1, 0, ''), ('hallasan_2', 184, 356, 11, 2, 2, ''),
  ('road', 298, 372, -6, 2, 3, ''), ('d9', 262, 256, -15, -1, 0, 'blur'), ('doldam', 216, 300, -3, 1, 2, ''),
  ('oreum', 62, 378, 4, 2, 0, ''), ('road_2', 196, 206, -7, 0, 1, ''), ('woljeongri_2', 128, 312, 7, 2, 1, ''),
];
const _days = [('6월 12일', '금', '15장'), ('13일', '토', '16장'), ('14일', '일', '13장')];
const _copy = [
  ('여행 사진 2천 장,\n다시 본 적 있어요?', '날짜만 고르면 그 여행이 넘겨 보는 책 한 권이 돼요.'),
  ('잘 나온 것만\n날짜별로 골라요', '흐린 사진·연사·스크린샷은 알아서 빼요. 마음에 안 들면 바꾸면 돼요.'),
  ('원본 사진은\n폰을 떠나지 않아요', '작게 줄인 미리보기만 잠깐 AI에 보내고, 작업이 끝나면 지워요.'),
];
const _caps = ['제주 2박 3일, 폰에 쌓인 사진', '2,238장은 뺐어요', '여름, 섬 · 32쪽'];

class _Tile {
  final int i, j; // z index; j = index among the dropped ones
  final String photo, kind;
  final double x, y, r;
  final int row, col;
  const _Tile(this.i, this.j, this.photo, this.x, this.y, this.r, this.row, this.col, this.kind);
  bool get kept => row >= 0;
  int get n => row * 4 + col;
  double get sg => i.isOdd ? 1 : -1;
}

final _tiles = () {
  var j = 0;
  return [
    for (final (i, a) in _items.indexed)
      _Tile(i, a.$5 < 0 ? j++ : 0, a.$1, a.$2.toDouble(), a.$3 - _oy, a.$4.toDouble(), a.$5, a.$6, a.$7),
  ];
}();

double _l(double a, double b, double t) => a + (b - a) * t;

/// translate(x, y) · rotate(rad) · scale(k), about the widget's own centre when used with Alignment.center.
Matrix4 _m(double x, double y, [double rad = 0, double k = 1]) {
  final c = math.cos(rad) * k, s = math.sin(rad) * k;
  return Matrix4(c, s, 0, 0, -s, c, 0, 0, 0, 0, 1, 0, x, y, 0, 1);
}

class Onboarding extends StatefulWidget {
  final VoidCallback onAllow; // "사진 접근 허용하고 시작"
  const Onboarding({super.key, required this.onAllow});
  @override
  State<Onboarding> createState() => _OnboardingState();
}

class _OnboardingState extends State<Onboarding> with TickerProviderStateMixin {
  final _pc = PageController();
  // enter: the photos fall into a pile · sort: pile -> date rows · bind: rows -> the book
  late final _c0 = AnimationController(vsync: this, duration: const Duration(milliseconds: 1800));
  late final _c1 = AnimationController(vsync: this, duration: const Duration(milliseconds: 1850), reverseDuration: const Duration(milliseconds: 900));
  late final _c2 = AnimationController(vsync: this, duration: const Duration(milliseconds: 1830), reverseDuration: const Duration(milliseconds: 900));
  int _i = 0;
  bool _still = false, _started = false, _drag = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _still = MediaQuery.disableAnimationsOf(context); // reduced motion: every slide shows its resting frame
    if (_still) {
      _c0.value = 1;
      _play();
    } else if (!_started) {
      _c0.forward();
    }
    _started = true;
  }

  @override
  void dispose() {
    _pc.dispose();
    _c0.dispose();
    _c1.dispose();
    _c2.dispose();
    super.dispose();
  }

  void _go(int i) =>
      _still ? _pc.jumpToPage(i) : _pc.animateToPage(i, duration: const Duration(milliseconds: 500), curve: _settle);

  /// Moves the stage to slide [_i]'s pose. Nothing loops: each controller runs once and stops.
  void _play() {
    if (_still) {
      _c1.value = _i >= 1 ? 1 : 0;
      _c2.value = _i == 2 ? 1 : 0;
    } else if (_i < 2) {
      _c2.reverse();
      _i == 1 ? _c1.forward() : _c1.reverse();
    } else if (_c1.value == 1) {
      _c2.forward();
    } else {
      // skipped from the pile: a quick sort first, then the book
      _c1.animateTo(1, duration: const Duration(milliseconds: 500)).whenComplete(() {
        if (mounted && _i == 2) _c2.forward();
      });
    }
  }

  double _ms(AnimationController c) => c.value * c.duration!.inMilliseconds;

  /// 0..1 progress of the piece of [c]'s timeline that starts at [delay] ms and lasts [dur] ms.
  double _iv(AnimationController c, double delay, double dur, [Curve curve = Curves.linear]) =>
      curve.transform(((_ms(c) - delay) / dur).clamp(0.0, 1.0));

  double get _page => _pc.hasClients && _pc.position.haveDimensions ? _pc.page! : _i.toDouble();

  @override
  Widget build(BuildContext context) {
    final last = _i == 2;
    final dur = Duration(milliseconds: _still ? 0 : 350);
    return Scaffold(
      body: Stack(children: [
        const Positioned.fill(
          child: DecoratedBox(
            decoration: BoxDecoration(gradient: LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, stops: [0, .58], colors: [Color(0xFFECDFCC), C.paper])),
          ),
        ),
        const Positioned.fill(
          child: DecoratedBox(
            decoration: BoxDecoration(gradient: RadialGradient(center: Alignment(0, -.4), radius: .9, stops: [0, .62], colors: [Color(0xD9FFFCF6), Color(0x00FFFCF6)])),
          ),
        ),
        SafeArea(
          child: Stack(children: [
            Center(
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: maxContentW),
                child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                  // the stage is one fixed 360x400 picture, scaled to the room left (small phones, large text)
                  Expanded(
                    child: Padding(
                      padding: const EdgeInsets.only(top: 4, bottom: 10),
                      child: FittedBox(
                        child: SizedBox(width: _stageW, height: _stageH, child: MediaQuery.withNoTextScaling(child: _stage(context))),
                      ),
                    ),
                  ),
                  Padding(
                    padding: const EdgeInsets.only(left: 24),
                    child: Align(
                      alignment: Alignment.centerLeft,
                      child: SizedBox(
                        width: 44,
                        height: 6,
                        child: Row(children: [
                          for (var d = 0; d < 3; d++)
                            AnimatedContainer(
                              duration: dur,
                              curve: _settle,
                              margin: EdgeInsets.only(right: d < 2 ? 6 : 0),
                              width: d == _i ? 20 : 6,
                              height: 6,
                              decoration: BoxDecoration(color: C.ink.withValues(alpha: d == _i ? 1 : .2), borderRadius: BorderRadius.circular(3)),
                            ),
                        ]),
                      ),
                    ),
                  ),
                  const SizedBox(height: 18),
                  // the three texts sit in one box (as tall as the tallest) and slide with the pager
                  ClipRect(
                    child: AnimatedBuilder(
                      animation: _pc,
                      builder: (_, _) => Stack(children: [
                        for (final (k, c) in _copy.indexed)
                          FractionalTranslation(
                            translation: Offset(k - _page, 0),
                            child: ExcludeSemantics(
                              excluding: k != _i,
                              child: Padding(
                                padding: const EdgeInsets.symmetric(horizontal: 24),
                                child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                                  Text(c.$1, style: ui(25, w: FontWeight.w700, h: 1.28).copyWith(letterSpacing: -.5)),
                                  const SizedBox(height: 10),
                                  Text(kw(c.$2), style: ui(14, color: C.body, h: 1.6)),
                                  if (k == 2 && freeBooks == 0) Padding(padding: const EdgeInsets.only(top: 10), child: Text(kw(priceLine), style: ui(13, w: FontWeight.w600, h: 1.5))),
                                ]),
                              ),
                            ),
                          ),
                      ]),
                    ),
                  ),
                  const SizedBox(height: 90),
                ]),
              ),
            ),
            // an empty pager over everything: a swipe anywhere turns the slide
            Positioned.fill(
              child: NotificationListener<ScrollNotification>(
                onNotification: (n) {
                  if (n is ScrollStartNotification) _drag = n.dragDetails != null;
                  if (n is ScrollEndNotification) _drag = false;
                  return false;
                },
                child: PageView(
                  controller: _pc,
                  onPageChanged: (i) {
                    setState(() => _i = i);
                    _play();
                  },
                  children: const [SizedBox.expand(), SizedBox.expand(), SizedBox.expand()],
                ),
              ),
            ),
            if (!last)
              Positioned(
                right: 8,
                top: 0,
                child: GestureDetector(
                  behavior: HitTestBehavior.opaque,
                  onTap: () => _go(2), // skip to the permission slide: it is asked once, there
                  child: Container(
                    constraints: const BoxConstraints(minHeight: 44, minWidth: 64),
                    alignment: Alignment.center,
                    padding: const EdgeInsets.symmetric(horizontal: 14),
                    child: Text('건너뛰기', style: ui(12.5, w: FontWeight.w600)),
                  ),
                ),
              ),
            Positioned(
              left: 20,
              right: 20,
              bottom: 22,
              child: Center(
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: maxContentW - 40),
                  child: Btn(last ? '사진 접근 허용하고 시작' : '다음', onTap: last ? widget.onAllow : () => _go(_i + 1)),
                ),
              ),
            ),
          ]),
        ),
      ]),
    );
  }

  // ---------- stage: static pieces are built once per build(), the AnimatedBuilder only moves them ----------

  Widget _stage(BuildContext context) {
    final frames = [for (final _ in _tiles) const RepaintBoundary(child: _Polaroid())];
    final photos = [for (final t in _tiles) RepaintBoundary(child: _photo(context, t))];
    final rows = [for (final d in _days) _dateRow(d)];
    final block = RepaintBoundary(child: _pageBlock());
    final front = RepaintBoundary(child: _coverFront(context));
    const back = DecoratedBox(
      decoration: BoxDecoration(
        borderRadius: _bookR,
        gradient: LinearGradient(stops: [0, .1], colors: [Color(0xFFCBC2B3), C.tint]),
      ),
    );
    final chip = Container(
      height: 30,
      padding: const EdgeInsets.fromLTRB(11, 0, 13, 0),
      decoration: BoxDecoration(color: C.tint, borderRadius: BorderRadius.circular(15)),
      child: Row(mainAxisSize: MainAxisSize.min, children: [
        const Icon(Icons.lock_outline_rounded, size: 13, color: C.ink),
        const SizedBox(width: 6),
        Text('원본은 이 폰에만', style: ui(12, w: FontWeight.w600)),
      ]),
    );
    const check = DecoratedBox(
      decoration: BoxDecoration(color: C.ink, shape: BoxShape.circle, boxShadow: [BoxShadow(color: Color(0xFFFBF8F2), spreadRadius: 1.5)]),
      child: SizedBox(width: 18, height: 18, child: Icon(Icons.check_rounded, size: 12, color: C.paper)),
    );
    const rowShadow = DecoratedBox(
      decoration: BoxDecoration(
        color: C.paper,
        borderRadius: BorderRadius.all(Radius.circular(6)),
        boxShadow: [
          BoxShadow(color: Color(0x2E3C2814), offset: Offset(0, 1), blurRadius: 2),
          BoxShadow(color: Color(0x423C2814), offset: Offset(0, 6), blurRadius: 12, spreadRadius: -5),
        ],
      ),
    );

    return AnimatedBuilder(
      animation: Listenable.merge([_c0, _c1, _c2, _pc]),
      builder: (context, _) {
        // while a finger drags the pager the photos lean with it (deeper ones more) and come back as the page settles
        final px = _drag ? -57.3 * math.sin(2 * math.pi * _page) : 0.0;
        final out2 = _iv(_c2, 0, 180); // labels and checks leave as the book comes
        final rise = _iv(_c2, 0, 550, _settle);
        final (thudY, thudK) = _thud(_iv(_c2, 1160, 360, Curves.easeOut));
        final bookM = _m(px * .1, 22 * (1 - rise) + thudY, 0, (.94 + .06 * rise) * thudK);
        final coverM = _m(px * .1, thudY, 0, thudK);
        final a = -128 * (1 - _iv(_c2, 560, 600, const Cubic(.6, .04, .9, .5))) * math.pi / 180;
        final shut = math.cos(a) >= 0; // past 90 degrees the inside of the cover shows
        final chipT = _iv(_c2, 1380, 450, _spring);
        final step = _ms(_c2) > 350 ? 2 : _ms(_c1) > 350 ? 1 : 0;
        final count = _c2.value > 0
            ? _l(44, 1, _iv(_c2, 280, 700, Curves.easeOutQuart))
            : _c1.value > 0
                ? _l(2282, 44, _iv(_c1, 280, 1200, Curves.easeOutQuart))
                : _l(0, 2282, _iv(_c0, 150, 1500, Curves.easeOutQuart));
        final fade = Duration(milliseconds: _still ? 0 : 300);
        Widget sw(Widget child) => AnimatedSwitcher(
              duration: fade,
              layoutBuilder: (cur, prev) => Stack(alignment: Alignment.centerLeft, children: [...prev, ?cur]),
              child: child,
            );

        return Stack(clipBehavior: Clip.none, children: [
          for (final (r, row) in rows.indexed)
            Positioned(
              left: 24,
              right: 24,
              top: 130 - _oy + r * 104,
              height: 16,
              child: Transform.translate(
                offset: Offset(-10 * (1 - _iv(_c1, 200 + r * 110, 500, _settle)), 0),
                child: Opacity(opacity: _iv(_c1, 200 + r * 110, 450) * (1 - out2), child: row),
              ),
            ),
          // the book: page block under the photos, cover over them; the whole book leans -4 degrees
          Positioned(
            left: 92,
            top: 146 - _oy,
            width: 176,
            height: 236,
            child: Transform.rotate(
              angle: -4 * math.pi / 180,
              child: Transform(alignment: Alignment.center, transform: bookM, child: Opacity(opacity: _iv(_c2, 0, 300), child: block)),
            ),
          ),
          Positioned(
            left: 0,
            right: 0,
            top: 410 - _oy,
            child: Center(
              child: Transform(
                alignment: Alignment.center,
                transform: _m(0, 8 * (1 - chipT), 0, .9 + .1 * chipT),
                child: Opacity(opacity: _iv(_c2, 1380, 250), child: chip),
              ),
            ),
          ),
          for (final t in _tiles) _tile(t, px, frames[t.i], photos[t.i], rowShadow, check),
          Positioned(
            left: 92,
            top: 146 - _oy,
            width: 176,
            height: 236,
            child: Transform.rotate(
              angle: -4 * math.pi / 180,
              child: Transform(
                alignment: Alignment.center,
                transform: coverM,
                child: Opacity(
                  opacity: _iv(_c2, 300, 200),
                  // swings shut about its left edge; -1/900 = the mockup's perspective(900px), nearer is bigger
                  child: Transform(
                    alignment: Alignment.center,
                    transform: Matrix4.identity()
                      ..setEntry(3, 2, -1 / 900)
                      ..multiply(Matrix4.translationValues(-88, 0, 0))
                      ..rotateY(a)
                      ..multiply(Matrix4.translationValues(88, 0, 0)),
                    child: Stack(fit: StackFit.expand, children: [
                      Opacity(opacity: shut ? 1 : 0, child: front),
                      Opacity(opacity: shut ? 0 : 1, child: back),
                    ]),
                  ),
                ),
              ),
            ),
          ),
          // counter: one number that carries through the three slides (fixed box: its text never relayouts the stage)
          Positioned(
            left: 24,
            top: 12,
            width: 300,
            height: 64,
            child: RepaintBoundary(
              child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                SizedBox(
                  height: 44,
                  child: Row(crossAxisAlignment: CrossAxisAlignment.baseline, textBaseline: TextBaseline.alphabetic, children: [
                    Text(fmtInt(count.round()),
                        style: nm(46, w: FontWeight.w300, h: 44 / 46, ls: -2.07).copyWith(fontFeatures: const [FontFeature.tabularFigures()])),
                    const SizedBox(width: 4),
                    sw(Text(step == 2 ? '권' : '장', key: ValueKey(step == 2), style: ui(15, w: FontWeight.w500))),
                  ]),
                ),
                const SizedBox(height: 4),
                sw(Text(_caps[step], key: ValueKey(step), style: ui(12, w: FontWeight.w500, color: C.ink2, h: 16 / 12))),
              ]),
            ),
          ),
        ]);
      },
    );
  }

  /// The book's landing: down 2.5 and a touch smaller, a small bounce up, rest.
  (double, double) _thud(double p) {
    if (p <= 0 || p >= 1) return (0, 1);
    if (p < .3) return (_l(0, 2.5, p / .3), _l(1, .984, p / .3));
    if (p < .64) return (_l(2.5, -.8, (p - .3) / .34), _l(.984, 1.004, (p - .3) / .34));
    return (_l(-.8, 0, (p - .64) / .36), _l(1.004, 1, (p - .64) / .36));
  }

  Widget _tile(_Tile t, double px, Widget frame, Widget photo, Widget rowShadow, Widget check) {
    final sg = t.sg;
    final e0 = _iv(_c0, t.i * 55, 820, const Cubic(.2, .9, .3, 1.06));
    var x = _l(t.x + sg * 46, t.x, e0), y = _l(t.y - 640, t.y, e0), r = _l(t.r + sg * 26, t.r, e0), k = 1.1, o = 1.0;
    var bare = 0.0, radius = 1.5, gray = 0.0, ckO = 0.0, ckK = .2; // bare = the polaroid frame has let go
    if (t.kept) {
      final d = 240.0 + t.n * 45, n = t.n;
      final e1 = _iv(_c1, d, 760, const Cubic(.3, 1.2, .4, 1));
      final e2 = _iv(_c2, n * 28, 640, const Cubic(.4, 0, .2, 1));
      x = _l(_l(x, 60 + t.col * 80, e1), 180 + (n % 3 - 1) * 3, e2);
      y = _l(_l(y, 186 - _oy + t.row * 104, e1), 264 - _oy + (n % 4 - 1.5) * 2, e2);
      r = _l(_l(r, 0, e1), -4 + (n % 5 - 2) * .8, e2);
      k = _l(_l(1.1, 1, e1), 1.72, e2);
      o = _ms(_c2) >= 1170 ? 0 : 1; // the cover is shut over it
      bare = _iv(_c1, d, 300);
      radius = _l(1.5, 6, _iv(_c1, d, 400));
      ckO = _iv(_c1, d + 680, 160) * (1 - _iv(_c2, 0, 120));
      ckK = _l(.2, 1, _iv(_c1, d + 680, 400, _spring));
    } else {
      final e1 = _iv(_c1, 380 + t.j * 60, 700, const Cubic(.5, 0, .9, .5));
      x += sg * 10 * e1;
      y += 150 * e1;
      r += sg * 22 * e1;
      k = _l(1.1, 1, e1);
      o = 1 - e1;
      gray = _iv(_c1, t.j * 45, 350);
    }
    return Positioned(
      left: -36,
      top: -36,
      width: 72,
      height: 72,
      child: Transform(
        alignment: Alignment.center,
        transform: _m(x + px * (.04 + t.i * .007), y, r * math.pi / 180, k),
        child: Opacity(
          opacity: o,
          child: Stack(clipBehavior: Clip.none, children: [
            Positioned(
              left: -6,
              top: -6,
              right: -6,
              bottom: -20,
              child: Opacity(opacity: 1 - bare, child: Transform.scale(scale: 1 - .1 * bare, child: frame)),
            ),
            if (t.kept) Positioned.fill(child: Opacity(opacity: bare, child: rowShadow)),
            Positioned.fill(
              child: ClipRRect(
                borderRadius: BorderRadius.circular(radius),
                child: t.kept
                    ? photo
                    : Opacity(opacity: 1 - .5 * gray, child: ColorFiltered(colorFilter: ColorFilter.matrix(_grayAt(gray)), child: photo)),
              ),
            ),
            if (t.kept) Positioned(right: 4, bottom: 4, child: Opacity(opacity: ckO, child: Transform.scale(scale: ckK, child: check))),
          ]),
        ),
      ),
    );
  }

  Widget _photo(BuildContext context, _Tile t) {
    if (t.photo == 'shot') return const _Screenshot();
    final img = Image(
      image: sizedImage(context, '$_p${t.photo}.jpg', 72, 72),
      width: 72,
      height: 72,
      fit: BoxFit.cover,
      alignment: Alignment(t.kind == 'burst' ? (t.j - 1) * .4 : 0, 0), // burst copies: the same shot, a step apart
    );
    return t.kind == 'blur' ? ImageFiltered(imageFilter: ImageFilter.blur(sigmaX: 1.3, sigmaY: 1.3), child: img) : img;
  }

  Widget _dateRow((String, String, String) d) => Row(children: [
        Text(d.$1, style: ui(12, w: FontWeight.w700)),
        const SizedBox(width: 6),
        Text(d.$2, style: ui(12, w: FontWeight.w500, color: C.ink2)),
        const SizedBox(width: 6),
        const Expanded(child: SizedBox(height: 1, child: ColoredBox(color: Color(0x212B2621)))),
        const SizedBox(width: 6),
        Text(d.$3, style: nm(11, color: C.ink2)),
      ]);

  // back cover (dark, peeking out right and below) and the paper block with its page edges
  Widget _pageBlock() => Stack(clipBehavior: Clip.none, children: [
        Positioned.fill(
          child: Transform.translate(
            offset: const Offset(6, 7),
            child: const DecoratedBox(
              decoration: BoxDecoration(color: Color(0xFF16303B), borderRadius: _bookR, boxShadow: [
                BoxShadow(color: Color(0x4D3C2814), offset: Offset(0, 1), blurRadius: 1),
                BoxShadow(color: Color(0x573C2814), offset: Offset(0, 10), blurRadius: 16, spreadRadius: -4),
                BoxShadow(color: Color(0x733C2814), offset: Offset(0, 30), blurRadius: 44, spreadRadius: -12),
              ]),
            ),
          ),
        ),
        Positioned(
          left: 2,
          top: 3,
          right: 0,
          bottom: 0,
          child: Transform.translate(
            offset: const Offset(3, 3),
            child: const DecoratedBox(
              decoration: BoxDecoration(
                borderRadius: BorderRadius.horizontal(left: Radius.circular(1), right: Radius.circular(3)),
                gradient: LinearGradient(stops: [0, .09], colors: [Color(0xFFD8D4CD), Color(0xFFFBF7EF)]),
                boxShadow: [
                  BoxShadow(color: Color(0xFFDDD4C3), offset: Offset(3, 3)),
                  BoxShadow(color: Color(0xFFF6F0E4), offset: Offset(2, 2)),
                  BoxShadow(color: Color(0xFFE4DCCD), offset: Offset(1, 1)),
                ],
              ),
            ),
          ),
        ),
      ]);

  Widget _coverFront(BuildContext context) => ClipRRect(
        borderRadius: _bookR,
        child: Stack(fit: StackFit.expand, children: [
          Image(image: sizedImage(context, '${_p}hyeopjae_2.jpg', 176, 236), fit: BoxFit.cover),
          // bottom shade for the title, a diagonal sheen, and the hinge groove by the spine
          const DecoratedBox(
            decoration: BoxDecoration(
              gradient: LinearGradient(begin: Alignment.bottomCenter, end: Alignment.topCenter, stops: [0, .52], colors: [Color(0x9E08141E), Color(0x0008141E)]),
            ),
          ),
          const DecoratedBox(
            decoration: BoxDecoration(
              gradient: LinearGradient(begin: Alignment.topLeft, end: Alignment.bottomRight, stops: [0, .42], colors: [Color(0x33FFFFFF), Color(0x00FFFFFF)]),
            ),
          ),
          const DecoratedBox(
            decoration: BoxDecoration(
              gradient: LinearGradient(
                stops: [0, 7 / 176, 10 / 176, 13 / 176, 20 / 176],
                colors: [Color(0x47000000), Color(0x0D000000), Color(0x38FFFFFF), Color(0x29000000), Color(0x00000000)],
              ),
            ),
          ),
          Positioned(left: 24, top: 20, child: Text('JEJU', style: nm(8.5, color: Colors.white, ls: 1.2))),
          Positioned(
            left: 24,
            right: 12,
            bottom: 38,
            child: Text('여름, 섬',
                maxLines: 1,
                softWrap: false,
                // Pretendard, not the mockup's Gowun Batang: the app bundles that one only as woff2 (for the book
                // WebView) and as a preview subset without these letters
                style: ui(27, w: FontWeight.w700, color: Colors.white, h: 1).copyWith(letterSpacing: -.27, shadows: const [
                  Shadow(color: Color(0x40000000), offset: Offset(0, 1), blurRadius: 8),
                ])),
          ),
          Positioned(left: 25, bottom: 20, child: Text('2026.06.12 — 06.14', style: nm(9, color: Colors.white, ls: .54))),
        ]),
      );
}

const _bookR = BorderRadius.horizontal(left: Radius.circular(3), right: Radius.circular(7));

/// Colour matrix between the photo as it is (0) and its grey (1).
List<double> _grayAt(double t) {
  const g = [.2126, .7152, .0722];
  return [
    for (var row = 0; row < 3; row++) ...[for (var c = 0; c < 3; c++) g[c] * t + (row == c ? 1 - t : 0), 0, 0],
    0, 0, 0, 1, 0, //
  ];
}

/// The white instant-photo frame: 6 dp around the photo, 20 dp below.
class _Polaroid extends StatelessWidget {
  const _Polaroid();
  @override
  Widget build(BuildContext context) => const DecoratedBox(
        decoration: BoxDecoration(
          borderRadius: BorderRadius.all(Radius.circular(2)),
          gradient: LinearGradient(begin: Alignment.topLeft, end: Alignment.bottomRight, colors: [Color(0xFFFFFEFB), Color(0xFFF6F1E8)]),
          boxShadow: [
            BoxShadow(color: Color(0x1A3C2814), spreadRadius: .5),
            BoxShadow(color: Color(0x383C2814), offset: Offset(0, 1), blurRadius: 1.5),
            BoxShadow(color: Color(0x383C2814), offset: Offset(0, 7), blurRadius: 12, spreadRadius: -3),
            BoxShadow(color: Color(0x473C2814), offset: Offset(0, 18), blurRadius: 26, spreadRadius: -12),
          ],
        ),
      );
}

/// A drawn screenshot tile: status strip, an app icon, two lines of text.
class _Screenshot extends StatelessWidget {
  const _Screenshot();
  @override
  Widget build(BuildContext context) => const ColoredBox(
        color: Colors.white,
        child: Stack(children: [
          Positioned(left: 0, top: 0, right: 0, height: 15, child: ColoredBox(color: Color(0xFFE3E7EC))),
          Positioned(left: 8, top: 24, width: 14, height: 14, child: ColoredBox(color: Color(0xFF3A7BD5))),
          Positioned(left: 28, top: 31, width: 36, height: 4, child: ColoredBox(color: Color(0xFFE9EDF1))),
          Positioned(left: 28, top: 51, width: 36, height: 4, child: ColoredBox(color: Color(0xFFE9EDF1))),
        ]),
      );
}
