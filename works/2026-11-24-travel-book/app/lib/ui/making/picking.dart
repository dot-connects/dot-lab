// D4 1/2 사진을 고르고 있어요 — mockup r33 2A "거꾸로 세기" (operator 11-29). The big number counts DOWN the funnel: the trip's
// photos -> what the phone kept -> the AI's candidates -> the picks, on a funnel line with the current stage marked. The
// trip's own photos fill a mosaic as the phone looks at them; the candidates gather into a grid and, during the long
// AI wait, fade one by one while a ring hops between them. The count during that wait is time-based and says so (어림).
import 'dart:async';
import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';

import '../tokens.dart';
import '../widgets.dart';

/// About how long the picking takes for [photos]: 45 s + 0.33 s for each one the AI looks at, as "a~b분".
(int, int) pickMinutes(int photos) {
  final s = 45 + .33 * math.min(photos, 560), // pipeline.dart: the AI sees at most maxScout + maxScoutVideos
      a = math.max(1, s ~/ 60);
  return (a, math.max(a + 1, (s * 1.3 / 60).ceil()));
}

/// The time line under the title; past the upper bound it says so, and that leaving is fine.
String pickTimeLine(int photos, Duration e) {
  final (a, b) = pickMinutes(photos);
  final t = '${e.inMinutes}:${two(e.inSeconds % 60)}';
  return pickOverdue(photos, e) ? '예상보다 길어지고 있어요 · $t · 나가 있어도 계속 골라요' : '사진 ${fmtInt(photos)}장 · $a~$b분쯤 걸려요 · $t';
}

bool pickOverdue(int photos, Duration e) => e.inSeconds > pickMinutes(photos).$2 * 60;

/// What the final look weighs, shown in turn while it runs.
const _looksAt = ['같은 자리에서 찍은 것 중 가장 좋은 한 장', '여행한 날들이 고르게 담기도록', '표지로 쓸 만한 한 장', '사람이 잘 나온 사진 먼저', '먹은 것만 너무 많지 않게'];

class PickingScreen extends StatefulWidget {
  final List<String> sample; // photo paths spread over the trip, time order (the mosaic)
  final int inRange, albums, albumPhotos;
  final int measured, toMeasure; // the phone's own pass
  final int scoutTotal, scouted; // the AI's first, wide look
  final List<String> found; // what the picking found so far, newest last
  final ({int blurDark, int similar, int capture}) filtered;
  final List<String> sent; // paths sent to the AI, time order; empty until the phone has filtered
  final Set<String>? picked; // null while the AI has not answered
  final int must;
  final int target; // about how many photos the book takes (selection.dart lengthTarget)
  final VoidCallback onClose;
  final VoidCallback? onLeave; // back to the shelf, the picking goes on
  final DateTime? started; // when the picking began: the time line under the title (operator 11-29)
  const PickingScreen({
    this.started,
    this.onLeave,
    super.key,
    required this.sample,
    required this.inRange,
    required this.albums,
    required this.albumPhotos,
    this.measured = 0,
    this.toMeasure = 0,
    this.scoutTotal = 0,
    this.scouted = 0,
    this.found = const [],
    required this.filtered,
    this.sent = const [],
    this.picked,
    this.must = 0,
    this.target = 32,
    required this.onClose,
  });
  @override
  State<PickingScreen> createState() => _PickingScreenState();
}

enum _Phase { looking, scouting, choosing, done }

class _PickingScreenState extends State<PickingScreen> with SingleTickerProviderStateMixin {
  late final _sweep = AnimationController(vsync: this, duration: const Duration(milliseconds: 1600));
  // the final look: a ring moving from finalist to finalist (where the AI's eye is, roughly), never standing still
  Timer? _hop;
  int _at = 0;
  final _rnd = math.Random(7);
  Timer? _tick; // the elapsed time, once a second
  final _opened = DateTime.now();
  DateTime? _choosing; // when this screen saw the final look begin
  List<int> _dimOrder = const []; // the order the candidates fade in, over the sent list

  @override
  void initState() {
    super.initState();
    _tick = Timer.periodic(const Duration(seconds: 1), (_) {
      if (mounted && widget.picked == null) setState(() {});
    });
  }

  Duration get _elapsed => DateTime.now().difference(widget.started ?? _opened);

  /// The photos the AI looks at (the time estimate and the time line count them); the trip's count before that is known.
  int get _aiPhotos => widget.scoutTotal > 0 ? math.max(widget.scoutTotal, widget.sent.length) : widget.inRange;

  _Phase get _phase => widget.picked != null
      ? _Phase.done
      : widget.sent.isNotEmpty
          ? _Phase.choosing
          : (widget.scoutTotal > 0 ? _Phase.scouting : _Phase.looking);

  /// The final look's share of its expected time, 0..1: from when it began to the middle of the estimate (at least 20 s).
  double get _chooseShare {
    final from = _choosing ??= DateTime.now();
    final (a, b) = pickMinutes(_aiPhotos);
    final end = (widget.started ?? _opened).add(Duration(seconds: (a + b) * 30));
    final span = math.max(20000, end.difference(from).inMilliseconds);
    return (DateTime.now().difference(from).inMilliseconds / span).clamp(0.0, 1.0);
  }

  static double _ease(double x) => 1 - math.pow(1 - x, 2.2).toDouble();

  @override
  void didUpdateWidget(PickingScreen old) {
    super.didUpdateWidget(old);
    _syncSweep();
  }

  void _syncSweep() {
    final still = MediaQuery.disableAnimationsOf(context);
    final on = (_phase == _Phase.choosing || _phase == _Phase.scouting) && !still;
    if (on && !_sweep.isAnimating) _sweep.repeat();
    if (!on && _sweep.isAnimating) _sweep.stop();
    final hop = _phase == _Phase.choosing && !still;
    if (hop && _hop == null) {
      _hop = Timer.periodic(const Duration(milliseconds: 650), (_) {
        if (mounted && widget.sent.isNotEmpty) setState(() => _at = _rnd.nextInt(widget.sent.length));
      });
    } else if (!hop) {
      _hop?.cancel();
      _hop = null;
    }
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _syncSweep();
  }

  @override
  void dispose() {
    _hop?.cancel();
    _tick?.cancel();
    _sweep.dispose();
    super.dispose();
  }

  int? _least; // the smallest count shown so far

  /// The big number: it only ever goes down. While the phone looks it stays at the whole trip (how many will be left is
  /// not known yet: a guess here fell to 63 and jumped back to 113, operator 12-25); then real numbers, moving toward the
  /// next stage's with the stage's progress (the AI wait has none: there with the time).
  int get _count {
    final n = _raw;
    return _least = _phase == _Phase.done ? n : math.min(_least ?? n, n);
  }

  int get _raw {
    final w = widget;
    switch (_phase) {
      case _Phase.looking:
        return w.albumPhotos;
      case _Phase.scouting:
        final guess = math.min(w.scoutTotal, (w.target * 2.6).round()); // pipeline: finalists = target x 2.6
        return w.scoutTotal - ((w.scoutTotal - guess) * (w.scouted / w.scoutTotal).clamp(0.0, 1.0)).round();
      case _Phase.choosing:
        return w.sent.length - _dimmed;
      case _Phase.done:
        return w.picked!.length;
    }
  }

  /// Candidates faded so far in the AI wait: toward a little over the target, so the answer does not bring some back.
  int get _dimmed => _phase != _Phase.choosing ? 0 : (math.max(0, widget.sent.length - widget.target * 1.15) * .92 * _ease(_chooseShare)).round();

  /// How far along the funnel line, 0..1 (the stages sit at 0, 1/3, 2/3, 1).
  double get _funnel {
    final w = widget;
    return switch (_phase) {
      _Phase.looking => (w.toMeasure == 0 ? 0.0 : (w.measured / w.toMeasure).clamp(0.0, 1.0)) / 3,
      _Phase.scouting => 1 / 3 + (w.scouted / w.scoutTotal).clamp(0.0, 1.0) / 3,
      _Phase.choosing => 2 / 3 + .3 * _ease(_chooseShare),
      _Phase.done => 1,
    };
  }

  String get _line {
    final w = widget, f = w.filtered;
    return switch (_phase) {
      _Phase.looking when w.measured == 0 => '고른 앨범 ${w.albums}개 · ${fmtInt(w.albumPhotos)}장을 처음부터 살펴볼게요',
      _Phase.looking => '흔들리거나 어두운 사진, 비슷한 사진을 폰에서 먼저 빼는 중',
      _Phase.scouting => '남은 사진을 AI가 훑어보며 후보를 추리는 중${f.blurDark + f.similar == 0 ? '' : '\n흔들림·어두움 ${fmtInt(f.blurDark)} · 비슷한 사진 ${fmtInt(f.similar)} 뺐어요'}',
      _Phase.choosing => '${fmtInt(w.sent.length)}장에서 좋은 후보 ${fmtInt(w.target)}장쯤을 고르는 중',
      _Phase.done => '후보 ${fmtInt(w.picked!.length)}장을 골랐어요${w.must > 0 ? ' · 꼭 넣을 사진 ${w.must}장 포함' : ''}'
          '\n책에는 AI가 고른 만큼 들어가요',
    };
  }

  /// 전체 -> 폰이 추림 -> AI 후보 -> 책에: the dots up to where it is are filled, the current stage's label is dark.
  Widget _funnelLine(Duration Function(int) d) {
    final w = widget, p = _phase.index, f = _funnel;
    final stages = [
      ('전체', fmtInt(w.albumPhotos)),
      ('폰이 추림', w.scoutTotal > 0 ? fmtInt(w.scoutTotal) : '–'),
      ('AI가 봄', w.sent.isNotEmpty ? fmtInt(w.sent.length) : '–'),
      ('후보', w.picked != null ? fmtInt(w.picked!.length) : '~${fmtInt(w.target)}'),
    ];
    return LayoutBuilder(builder: (_, box) {
      final width = box.maxWidth;
      return SizedBox(
        height: 46,
        child: Stack(clipBehavior: Clip.none, children: [
          Positioned(
            left: 4,
            right: 4,
            top: 6,
            height: 3,
            child: DecoratedBox(
              decoration: BoxDecoration(color: const Color(0x1F2B2621), borderRadius: BorderRadius.circular(2)),
              child: Align(
                alignment: Alignment.centerLeft,
                child: AnimatedFractionallySizedBox(
                  duration: d(400),
                  widthFactor: f,
                  heightFactor: 1,
                  child: DecoratedBox(decoration: BoxDecoration(color: C.ink, borderRadius: BorderRadius.circular(2))),
                ),
              ),
            ),
          ),
          for (final (i, (label, n)) in stages.indexed) ...[
            Positioned(
              left: 4 + (width - 8) * i / 3 - 7.5,
              top: 0,
              child: AnimatedContainer(
                duration: d(300),
                width: 15,
                height: 15,
                decoration: BoxDecoration(
                  color: f >= i / 3 - .001 ? C.ink : C.paper,
                  shape: BoxShape.circle,
                  border: Border.all(color: f >= i / 3 - .001 ? C.ink : const Color(0xFFB9AE9E), width: 2),
                ),
              ),
            ),
            Positioned(
              left: i == 0 ? 0 : (i == 3 ? null : width * i / 3 - 40),
              right: i == 3 ? 0 : null,
              width: i == 0 || i == 3 ? null : 80,
              top: 21,
              child: Text.rich(
                TextSpan(children: [TextSpan(text: '$n\n', style: nm(12, w: FontWeight.w600, color: C.ink)), TextSpan(text: label)]),
                textAlign: i == 0 ? TextAlign.left : (i == 3 ? TextAlign.right : TextAlign.center),
                style: ui(10.5, h: 1.25, color: i == p ? C.ink : C.ink2, w: i == p ? FontWeight.w700 : FontWeight.w400),
              ),
            ),
          ],
        ]),
      );
    });
  }

  @override
  Widget build(BuildContext context) {
    final still = MediaQuery.disableAnimationsOf(context);
    Duration d(int ms) => still ? Duration.zero : Duration(milliseconds: ms);
    final w = widget, p = _phase, choosing = p == _Phase.choosing;
    if (!choosing) _choosing = null;
    final share = w.toMeasure == 0 ? 0.0 : (w.measured / w.toMeasure).clamp(0.0, 1.0);
    final over = p != _Phase.done && pickOverdue(_aiPhotos, _elapsed);
    final look = choosing ? _looksAt[DateTime.now().difference(_choosing ?? DateTime.now()).inSeconds ~/ 4 % _looksAt.length] : '';
    return NbScaffold(
      back: '✕',
      onBack: w.onClose,
      right: topLabel('1 / 2'),
      title: '사진을 고르고 있어요',
      foot: [
        if (w.onLeave != null && p != _Phase.done) Btn('나가 있기 · 다 고르면 알려 드릴게요', ghost: !over, onTap: w.onLeave),
      ],
      body: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        if (p != _Phase.done)
          Padding(
            padding: const EdgeInsets.only(bottom: 10),
            child: Text(pickTimeLine(_aiPhotos, _elapsed), style: nm(12.5, color: over ? C.oak2 : C.ink2, w: over ? FontWeight.w600 : FontWeight.w500)),
          ),
        Row(crossAxisAlignment: CrossAxisAlignment.end, children: [
          TweenAnimationBuilder<double>(
            tween: Tween(end: _count.toDouble()),
            duration: d(p == _Phase.looking ? 450 : 900),
            curve: Curves.easeOutCubic,
            builder: (_, v, _) => Text(fmtInt(v.round()), style: nm(64, w: FontWeight.w300, h: 1, ls: -2.5)),
          ),
          Padding(padding: const EdgeInsets.fromLTRB(6, 0, 0, 7), child: Text('장', style: ui(14, color: C.ink2))),
        ]),
        const SizedBox(height: 6),
        SizedBox(
          height: 38, // two lines: the AI step names what the phone already took out
          child: AnimatedSwitcher(
            duration: d(300),
            layoutBuilder: (c, prev) => Stack(alignment: Alignment.topLeft, children: [...prev, ?c]),
            child: Text(_line,
                key: ValueKey(_line),
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: ui(13, color: p == _Phase.done ? C.ink : C.body, w: p == _Phase.done ? FontWeight.w700 : FontWeight.w400)),
          ),
        ),
        const SizedBox(height: 12),
        _funnelLine(d),
        const SizedBox(height: 12),
        LayoutBuilder(builder: (c, box) => _mosaic(box.maxWidth, share, d)),
        AnimatedOpacity(
          opacity: choosing ? 1 : 0,
          duration: d(400),
          child: Padding(
            padding: const EdgeInsets.only(top: 12),
            child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Padding(padding: const EdgeInsets.only(top: 1.5, right: 8), child: Text('이런 걸 보고 골라요', style: ui(11, w: FontWeight.w600, color: C.ink2))),
              Expanded(
                child: AnimatedSwitcher(
                  duration: d(500),
                  layoutBuilder: (c, prev) => Stack(alignment: Alignment.topLeft, children: [...prev, ?c]),
                  child: Text(look, key: ValueKey(look), style: ui(12.5, h: 1.5)),
                ),
              ),
            ]),
          ),
        ),
        // what the picking found, as it finds it (real numbers only)
        for (final (i, line) in w.found.indexed)
          TweenAnimationBuilder<double>(
            key: ValueKey(line),
            tween: Tween(begin: 0, end: 1),
            duration: d(500),
            builder: (_, v, child) => Opacity(opacity: v, child: Transform.translate(offset: Offset(0, 6 * (1 - v)), child: child)),
            child: Padding(
              padding: EdgeInsets.only(top: i == 0 ? 12 : 4),
              child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
                Padding(padding: const EdgeInsets.only(top: 6, right: 8), child: Container(width: 5, height: 5, decoration: const BoxDecoration(color: C.oak2, shape: BoxShape.circle))),
                Expanded(child: Text(line, style: ui(13, color: C.ink, w: FontWeight.w600, h: 1.45))),
              ]),
            ),
          ),
        Priv(w.sent.isNotEmpty || w.scoutTotal > 0
            ? '작게 줄인 미리보기 ${fmtInt(math.max(w.scoutTotal, w.sent.length))}장만 AI로 보내요. 원본은 폰에 그대로 있고, 보낸 미리보기는 작업이 끝나면 지워요.'
            : '작게 줄인 미리보기만 AI로 보내요. 원본은 폰에 그대로 있고, 보낸 미리보기는 작업이 끝나면 지워요.'),
      ]),
    );
  }

  /// One tile per photo path: the sample fills the mosaic as it is looked at; then the sent ones form a 9-wide grid
  /// (the rest fade); then the picked ones a 6-wide grid, outlined.
  Widget _mosaic(double width, double share, Duration Function(int) d) {
    final w = widget, p = _phase, sentAt = {for (final (i, s) in w.sent.indexed) s: i};
    final pickedList = [for (final s in w.sent) if (w.picked?.contains(s) ?? false) s];
    final pickedAt = {for (final (i, s) in pickedList.indexed) s: i};
    final all = [...w.sample, for (final s in w.sent) if (!w.sample.contains(s)) s];
    const mc = 16;
    // the finalists' and the picks' grids get denser as they grow, so a whole book still fits
    final sc = w.sent.length <= 54 ? 9 : 12, pc = pickedList.length <= 30 ? 6 : 8;
    final ms = width / mc, shown = (w.sample.length * share).ceil();
    // the AI wait: candidates fade one by one in a fixed shuffled order, as many as the count has come down
    if (_dimOrder.length != w.sent.length) _dimOrder = List.generate(w.sent.length, (i) => i)..shuffle(math.Random(11));
    final dim = _dimOrder.take(_dimmed).toSet();
    final tiles = <Widget>[];
    for (final (i, path) in all.indexed) {
      final inSample = i < w.sample.length;
      double x = 0, y = 0, s = ms - 1, o = 0;
      var ring = false;
      if (p == _Phase.looking || p == _Phase.scouting) {
        if (!inSample) continue;
        x = (i % mc) * ms;
        y = (i ~/ mc) * ms;
        o = p == _Phase.scouting || i < shown ? 1 : .22; // the whole trip is there from the start, faint until looked at
      } else {
        final cols = p == _Phase.done && pickedAt.containsKey(path) ? pc : sc, k = p == _Phase.done ? pickedAt[path] : sentAt[path];
        if (k != null) {
          final g = width / cols;
          x = (k % cols) * g;
          y = (k ~/ cols) * g;
          s = g - 3;
          o = p == _Phase.choosing && dim.contains(k) ? .28 : 1;
          ring = p == _Phase.done;
        } else if (sentAt.containsKey(path)) {
          final g = width / sc, j = sentAt[path]!; // sent but not picked: fades where it stood
          x = (j % sc) * g;
          y = (j ~/ sc) * g;
          s = g - 3;
        } else if (inSample) {
          x = (i % mc) * ms;
          y = (i ~/ mc) * ms;
        }
      }
      tiles.add(AnimatedPositioned(
        key: ValueKey(path),
        duration: d(900),
        curve: Curves.easeOutCubic,
        left: x,
        top: y,
        width: s,
        height: s,
        child: AnimatedOpacity(
          opacity: o,
          duration: d(p == _Phase.looking ? 250 : 600),
          child: Container(
            foregroundDecoration: ring ? BoxDecoration(border: Border.all(color: C.ink, width: 2), borderRadius: BorderRadius.circular(3)) : null,
            child: Photo(path, w: s, h: s, r: p == _Phase.looking ? 1.5 : 3),
          ),
        ),
      ));
    }
    final rows = math.max((w.sample.length / mc).ceil() * ms, p == _Phase.done ? (pickedList.length / pc).ceil() * width / pc : (w.sent.length / sc).ceil() * width / sc);
    return SizedBox(
      height: math.min(rows, width * 1.15),
      child: ClipRect(
        child: Stack(children: [
          // own layers: the sweep repaints every frame, the tile grid must not
          Positioned.fill(child: RepaintBoundary(child: Stack(children: tiles))),
          if (p == _Phase.choosing && w.sent.isNotEmpty && !MediaQuery.disableAnimationsOf(context))
            AnimatedPositioned(
              duration: const Duration(milliseconds: 420),
              curve: Curves.easeInOutCubic,
              left: (_at % sc) * width / sc, // inside the grid: a ring round the tile was cut at the first row and column
              top: (_at ~/ sc) * width / sc,
              width: width / sc - 3,
              height: width / sc - 3,
              child: IgnorePointer(
                child: Container(
                  decoration: BoxDecoration(
                    border: Border.all(color: C.ink, width: 2.5),
                    borderRadius: BorderRadius.circular(5),
                    boxShadow: const [BoxShadow(color: Color(0x40281A0A), blurRadius: 8)],
                  ),
                ),
              ),
            ),
          if (p == _Phase.choosing || p == _Phase.scouting)
            Positioned.fill(
              child: IgnorePointer(
                child: RepaintBoundary(
                  child: AnimatedBuilder(
                  animation: _sweep,
                  builder: (_, _) => DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment(-3 + 5 * _sweep.value, -.3),
                        end: Alignment(-1 + 5 * _sweep.value, .3),
                        colors: const [Color(0x00FFFAF0), Color(0xA6FFFAF0), Color(0x00FFFAF0)],
                      ),
                    ),
                  ),
                  ),
                ),
              ),
            ),
        ]),
      ),
    );
  }
}
