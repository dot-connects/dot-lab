// D4 2/2 책을 만들고 있어요 (operator 11-27 + Fable review: the old four steps were on a timer). Everything here is real:
// the cover the book will have (its cover photo, the place, the dates), the day lines /pick already wrote typed in one
// by one, the step the pipeline is actually on with the time it has taken, and the picked photos passing by.
import 'dart:async';
import 'dart:io';
import 'dart:math' as math;

import 'package:flutter/foundation.dart' show ValueListenable;
import 'package:material_ui/material_ui.dart';

import '../../pipeline.dart' show WriteStage;
import '../tokens.dart';
import '../widgets.dart';
import 'choose_theme.dart';

class WritingScreen extends StatefulWidget {
  final List<String> photos; // picked photo paths, in time order
  final String? cover; // the cover photo path
  final String? coverShot; // the real cover, drawn by the book runtime (theme_preview.dart renderMakingCover)
  final bool coverFailed; // it could not be drawn: the photo with the title over it stands in
  final String period; // "6.12 – 6.14"
  final List<(DateTime, String)> lines; // /pick's line per day
  final ValueListenable<(WriteStage, int, int)?> stage;
  final String theme; // id
  final String title; // the place on the cover page
  final String line; // "여백의 책 · 보통 약 24쪽 · 2~3분"
  final int picked;
  final bool words; // false = 사진만
  final DateTime? started; // when the write began (coming back shows the real elapsed time, not 0:00)
  final VoidCallback onLeave; // back to the shelf; the book keeps being made
  const WritingScreen({
    super.key,
    required this.photos,
    this.cover,
    this.coverShot,
    this.coverFailed = true,
    this.period = '',
    this.lines = const [],
    required this.stage,
    required this.theme,
    required this.title,
    required this.line,
    required this.picked,
    this.words = true,
    this.started,
    required this.onLeave,
  });
  @override
  State<WritingScreen> createState() => _WritingScreenState();
}

class _WritingScreenState extends State<WritingScreen> with SingleTickerProviderStateMixin {
  late final Timer _t;
  late final _breath = AnimationController(vsync: this, duration: const Duration(milliseconds: 2600));

  @override
  void initState() {
    super.initState();
    _t = Timer.periodic(const Duration(seconds: 1), (_) {
      if (!mounted) return;
      setState(() {});   // the elapsed time in the status line
    });
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (MediaQuery.disableAnimationsOf(context)) {
      _breath.stop();
    } else if (!_breath.isAnimating) {
      _breath.repeat(reverse: true);
    }
  }

  @override
  void dispose() {
    _t.cancel();
    _breath.dispose();
    super.dispose();
  }

  late final DateTime _t0 = widget.started ?? DateTime.now();
  Duration get _elapsed => DateTime.now().difference(_t0);
  static const _editorTypical = 150; // s: the editor's usual time; the bar fills toward it, a note after 3 min

  String _status((WriteStage, int, int)? s) {
    final e = _elapsed, mmss = '${e.inMinutes}:${two(e.inSeconds % 60)}';
    return switch (s) {
      null => '후보 ${fmtInt(widget.picked)}장으로 책을 짤 준비 중',
      (WriteStage.previews, final d, final t) => 'AI 편집자에게 보낼 사진 정리 중 · $d / $t',
      (WriteStage.editor, _, _) when e.inSeconds > 180 => '조금 더 걸리고 있어요 · $mmss · 나가 있어도 돼요',
      (WriteStage.editor, _, _) => '${widget.words ? 'AI 편집자가 쪽을 짜고 글을 쓰는 중' : 'AI 편집자가 쪽을 짜는 중'} · $mmss',
      (WriteStage.fixing, _, _) => '어색한 쪽을 한 번 더 다듬는 중 · $mmss',
      (WriteStage.files, _, final t) => '사진 $t장을 책에 붙이는 중',
    };
  }

  @override
  Widget build(BuildContext context) {
    final still = MediaQuery.disableAnimationsOf(context);
    final w = widget;
    return NbScaffold(
      back: '✕',
      onBack: w.onLeave,
      right: topLabel('2 / 2'),
      title: '책을 만들고 있어요',
      lead: w.line,
      body: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Center(child: _coverCard(still)),
        const SizedBox(height: 22),
        if (w.lines.isNotEmpty) ...[
          const OptLabel('날마다 한 줄', top: 0),
          _DayLines(w.lines, still: still),
          const SizedBox(height: 14),
        ],
        ValueListenableBuilder<(WriteStage, int, int)?>(
          valueListenable: w.stage,
          builder: (_, s, _) {
            final known = s != null && s.$3 > 0;
            return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Text(_status(s), style: ui(13, w: FontWeight.w600)),
              const SizedBox(height: 8),
              ClipRRect(
                borderRadius: BorderRadius.circular(2),
                child: LinearProgressIndicator(
                  minHeight: 3,
                  color: C.ink,
                  backgroundColor: C.line,
                  // the editor gives no steps: fill by time toward its usual length, never quite full
                  value: still
                      ? .5
                      : known
                          ? s.$2 / s.$3
                          : s?.$1 == WriteStage.editor
                              ? (_elapsed.inSeconds / _editorTypical * .9).clamp(.03, .9)
                              : null,
                ),
              ),
            ]);
          },
        ),
        const SizedBox(height: 18),
        if (w.photos.isNotEmpty) _Film(photos: w.photos, still: still),
      ]),
      foot: [Btn('나가 있기 · 다 되면 알려 드릴게요', ghost: true, onTap: w.onLeave)],
    );
  }

  /// The cover as it will be: the cover photo, the place and the dates; it breathes a little while the book is made.
  Widget _coverCard(bool still) {
    final w = widget, photo = w.cover ?? (w.photos.isEmpty ? null : w.photos.first);
    const cw = 168.0, ch = 224.0;
    // its own layer: the breathing repaints only this card, not the whole screen and the day lines' fade every frame
    return RepaintBoundary(child: AnimatedBuilder(
      animation: _breath,
      builder: (_, child) => Transform.scale(scale: 1 + .012 * _breath.value, child: child),
      child: Container(
        width: cw,
        height: ch,
        decoration: BoxDecoration(
          color: themePaper[w.theme] ?? C.paper,
          borderRadius: const BorderRadius.horizontal(left: Radius.circular(3), right: Radius.circular(6)),
          boxShadow: const [BoxShadow(color: Color(0x40281A0A), blurRadius: 22, offset: Offset(0, 10))],
        ),
        clipBehavior: Clip.antiAlias,
        child: !w.coverFailed
            ? AnimatedSwitcher(
                duration: Duration(milliseconds: still ? 0 : 500),
                child: w.coverShot == null
                    ? const SizedBox.expand() // the theme's blank paper until it is drawn
                    : Image.file(File(w.coverShot!), key: ValueKey(w.coverShot), width: cw, height: ch, fit: BoxFit.cover, cacheWidth: 560),
              )
            : Stack(fit: StackFit.expand, children: [
          if (photo != null) Photo(photo, w: cw, h: ch),
          const DecoratedBox(
            decoration: BoxDecoration(
              gradient: LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, stops: [.45, 1], colors: [Color(0x00000000), Color(0x8C000000)]),
            ),
          ),
          // the spine's fold
          const Positioned(
            left: 0,
            top: 0,
            bottom: 0,
            width: 10,
            child: DecoratedBox(decoration: BoxDecoration(gradient: LinearGradient(colors: [Color(0x40000000), Color(0x00000000)]))),
          ),
          Positioned(
            left: 16,
            right: 12,
            bottom: 14,
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, mainAxisSize: MainAxisSize.min, children: [
              Text(w.title, maxLines: 2, overflow: TextOverflow.ellipsis, style: ui(19, w: FontWeight.w800, color: Colors.white, h: 1.15)),
              if (w.period.isNotEmpty) Text(w.period, style: nm(11, color: const Color(0xE6FFFFFF))),
            ]),
          ),
        ]),
      ),
    ));
  }
}

/// How long a typed line is given before the next one starts: the typing itself (60 ms a character) and a breath,
/// never under 2 s. Lines that arrive faster than they type wait in the queue (the lines list) for their turn.
Duration revealGap(int typedChars) => Duration(milliseconds: math.max(2000, 60 * typedChars + 500));

/// Rows of the day-line list that stay in view; further lines scroll the list up one row at a time.
const dayLineRows = 5;
const _rowH = 25.0; // one line of 13 pt text + the gap (operator 12-03: 40 was too loose); a two-line row is taller
const _rowGap = 7.0;

/// The day lines: each is typed in one character at a time when its turn comes, the list shows [dayLineRows] rows and
/// slides up by one row (ease-out) when a new line arrives after that, the oldest fading out at the top.
class _DayLines extends StatefulWidget {
  final List<(DateTime, String)> lines;
  final bool still;
  const _DayLines(this.lines, {required this.still});
  @override
  State<_DayLines> createState() => _DayLinesState();
}

class _DayLinesState extends State<_DayLines> {
  final _scroll = ScrollController();
  Timer? _timer;
  int _shown = 0; // lines whose turn has come (the rest wait in widget.lines)
  Duration _idle = Duration.zero; // time since the last line started typing (counted in ticks, so it follows the clock the app runs on)
  static const _tick = Duration(milliseconds: 250);

  @override
  void initState() {
    super.initState();
    if (widget.still) {
      _shown = widget.lines.length;
    } else {
      _shown = widget.lines.isEmpty ? 0 : 1;
      _timer = Timer.periodic(_tick, (_) => _next());
    }
  }

  void _next() {
    if (!mounted || _shown >= widget.lines.length) return;
    _idle += _tick;
    final gap = _shown == 0 ? Duration.zero : revealGap(widget.lines[_shown - 1].$2.length);
    if (_idle < gap) return;
    _idle = Duration.zero;
    setState(() => _shown++);
    // rows differ in height (one or two lines): the list follows the newest line whenever it no longer fits
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && _scroll.hasClients && _scroll.position.maxScrollExtent > _scroll.offset) {
        _scroll.animateTo(_scroll.position.maxScrollExtent, duration: const Duration(milliseconds: 400), curve: Curves.easeOut);
      }
    });
  }

  @override
  void didUpdateWidget(_DayLines old) {
    super.didUpdateWidget(old);
    if (widget.still && _shown != widget.lines.length) _shown = widget.lines.length;
  }

  @override
  void dispose() {
    _timer?.cancel();
    _scroll.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final rows = math.min(widget.lines.length, dayLineRows); // the room is kept from the start: nothing below jumps
    if (widget.still && _scroll.hasClients) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted && _scroll.hasClients) _scroll.jumpTo(_scroll.position.maxScrollExtent);
      });
    }
    final list = SizedBox(
      height: rows * _rowH,
      child: SingleChildScrollView(
        key: const ValueKey('day-lines'),
        controller: _scroll,
        physics: const NeverScrollableScrollPhysics(),
        child: Column(children: [
          for (var i = 0; i < _shown; i++)
            Padding(
              key: ValueKey(i),
              padding: const EdgeInsets.only(bottom: _rowGap),
              child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
                SizedBox(width: 62, child: Text('${widget.lines[i].$1.month}월 ${widget.lines[i].$1.day}일', style: nm(12.5, color: C.ink2))),
                Expanded(child: _Typed(widget.lines[i].$2, still: widget.still)),
              ]),
            ),
        ]),
      ),
    );
    // the row leaving at the top fades out. The mask is always there (clear until the list scrolls): wrapping the list only
    // from the sixth line on rebuilt every row, and every line typed itself out again (operator 12-03).
    final fade = _shown > dayLineRows;
    return ShaderMask(
      shaderCallback: (r) => LinearGradient(
              begin: Alignment.topCenter, end: Alignment.bottomCenter, stops: const [0, .22], colors: [fade ? const Color(0x00FFFFFF) : const Color(0xFFFFFFFF), const Color(0xFFFFFFFF)])
          .createShader(r),
      blendMode: BlendMode.dstIn,
      child: list,
    );
  }
}

/// A day line typing itself out, once, when it first appears (a character at a time, 60 ms each).
class _Typed extends StatelessWidget {
  final String text;
  final bool still;
  const _Typed(this.text, {required this.still});
  @override
  Widget build(BuildContext context) => TweenAnimationBuilder<double>(
        tween: Tween(begin: still ? 1 : 0, end: 1),
        duration: still ? Duration.zero : Duration(milliseconds: 60 * text.length),
        builder: (_, v, _) => Text(text.substring(0, (text.length * v).round()), maxLines: 2, style: ui(13, color: C.ink, h: 1.38)),
      );
}

/// The picked photos passing slowly under the cover: what goes into the book.
class _Film extends StatefulWidget {
  final List<String> photos;
  final bool still;
  const _Film({required this.photos, required this.still});
  @override
  State<_Film> createState() => _FilmState();
}

class _FilmState extends State<_Film> with SingleTickerProviderStateMixin {
  late final _c = AnimationController(vsync: this, duration: Duration(seconds: 4 * widget.photos.length.clamp(6, 40)));
  @override
  void initState() {
    super.initState();
    if (!widget.still) _c.repeat();
  }

  @override
  void dispose() {
    _c.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    const s = 54.0, gap = 6.0;
    final n = widget.photos.length, run = n * (s + gap);
    return SizedBox(
      height: s,
      child: ClipRect(
        // the strip is built once and only slid: rebuilding 2n photos every frame for minutes ran the phone warm
        child: AnimatedBuilder(
          animation: _c,
          builder: (_, strip) => Transform.translate(offset: Offset(-_c.value * run, 0), child: strip),
          child: OverflowBox(
            alignment: Alignment.centerLeft,
            minWidth: 0,
            maxWidth: 2 * run,
            child: RepaintBoundary(
              child: Row(children: [
                for (var k = 0; k < 2; k++)
                  for (final p in widget.photos)
                    Padding(padding: const EdgeInsets.only(right: gap), child: Photo(p, w: s, h: s, r: 4)),
              ]),
            ),
          ),
        ),
      ),
    );
  }
}
