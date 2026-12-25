// D3 1/4 날짜: the latest trips the phone found as cards (r56: one tap and on), then a month calendar (swipe or ‹ › for the month, tap the year for a year list), two taps for the range,
// days darker the more photos they have (trips show as dark runs), counts per day.
import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';

import '../tokens.dart';
import '../widgets.dart';

DateTime _d(DateTime t) => DateTime(t.year, t.month, t.day);

/// "6월 12일 – 14일", "6월 30일 – 7월 2일", "6월 12일".
String rangeLabel(DateTime s, DateTime e) {
  if (_d(s) == _d(e)) return '${s.month}월 ${s.day}일';
  return s.month == e.month ? '${s.month}월 ${s.day}일 – ${e.day}일' : '${s.month}월 ${s.day}일 – ${e.month}월 ${e.day}일';
}

/// Compact form used in fine print: "6월 12–14일".
String rangeShort(DateTime s, DateTime e) {
  if (_d(s) == _d(e)) return '${s.month}월 ${s.day}일';
  return s.month == e.month ? '${s.month}월 ${s.day}–${e.day}일' : '${s.month}월 ${s.day}일–${e.month}월 ${e.day}일';
}

/// A run of days with many photos, offered as a trip (core/trips.dart).
class TripCard {
  final DateTime start, end;
  final int photos;
  final String? thumb, place;
  const TripCard(this.start, this.end, this.photos, {this.thumb, this.place});
}

class DatesScreen extends StatefulWidget {
  final List<TripCard> trips; // latest first; may arrive after the screen is up
  final bool searching; // still looking for trips: the cards' room is kept, so nothing moves under a finger
  final DateTime month;
  final Map<DateTime, int> photos, videos; // keyed by local date (midnight)
  final DateTime? start, end;
  final VoidCallback onClose;
  final void Function(DateTime start, DateTime end) onNext;
  final int? partial; // photos visible under "일부만 허용"; null = full access
  final VoidCallback? onOpenSettings;
  final ValueChanged<DateTime>? onMonth; // the shown month changed: load its counts into [photos]/[videos]
  const DatesScreen({
    super.key,
    this.trips = const [],
    this.searching = false,
    required this.month,
    required this.photos,
    this.videos = const {},
    this.start,
    this.end,
    required this.onClose,
    required this.onNext,
    this.partial,
    this.onOpenSettings,
    this.onMonth,
  });
  @override
  State<DatesScreen> createState() => _DatesScreenState();
}

class _DatesScreenState extends State<DatesScreen> {
  late DateTime _m = DateTime(widget.month.year, widget.month.month);
  late DateTime? _s = widget.start, _e = widget.end;
  bool _goOn = false; // "N장으로 계속" under partial access
  int _dir = 1; // the last month change: 1 = later (slides in from the right), -1 = earlier
  bool _touched = false; // the person moved the calendar or chose a day: a trip found later does not choose for them

  @override
  void didUpdateWidget(DatesScreen old) {
    super.didUpdateWidget(old);
    if (_touched || _s != null) return;
    if (old.trips.isEmpty && widget.trips.isNotEmpty) return _take(widget.trips.first);
    // no trip was found: the calendar goes to the last month that has photos
    if (old.month != widget.month) {
      _dir = widget.month.isAfter(_m) ? 1 : -1;
      _m = widget.month;
    }
  }

  @override
  void initState() {
    super.initState();
    if (_s == null && widget.trips.isNotEmpty) _take(widget.trips.first);
  }

  void _take(TripCard t) {
    _s = t.start;
    _e = t.end;
    final m = DateTime(t.end.year, t.end.month);
    if (m == _m) return;
    _dir = m.isAfter(_m) ? 1 : -1;
    _m = m;
    WidgetsBinding.instance.addPostFrameCallback((_) { if (mounted) widget.onMonth?.call(m); });
  }

  Widget _tripCards() => Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Text(widget.trips.isEmpty ? '여행을 찾고 있어요' : '여행 같아요', style: ui(13, w: FontWeight.w700)),
        const SizedBox(height: 8),
        Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          for (final (i, t) in widget.trips.take(2).indexed) ...[
            if (i > 0) const SizedBox(width: 8),
            Expanded(child: _tripCard(t)),
          ],
          for (var i = widget.trips.length; i < 2; i++) ...[
            if (i > 0) const SizedBox(width: 8),
            Expanded(
              child: widget.searching
                  ? Container(height: 144, decoration: BoxDecoration(color: C.card, borderRadius: BorderRadius.circular(14), border: Border.all(color: C.cardEdge, width: .8)))
                  : const SizedBox(),
            ),
          ],
        ]),
        const SizedBox(height: 14),
      ]);

  Widget _tripCard(TripCard t) {
    final on = _s == t.start && (_e ?? _s) == t.end;
    return Semantics(
      button: true,
      selected: on,
      child: GestureDetector(
        onTap: () => setState(() {
          _touched = true;
          _take(t);
        }),
        child: Container(
          clipBehavior: Clip.antiAlias,
          decoration: BoxDecoration(color: C.card, borderRadius: BorderRadius.circular(14)),
          foregroundDecoration: BoxDecoration(borderRadius: BorderRadius.circular(14), border: Border.all(color: on ? C.ink : C.cardEdge, width: on ? 2 : .8)),
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            SizedBox(height: 86, child: t.thumb == null ? const ColoredBox(color: C.gridBg) : Photo(t.thumb!)),
            Padding(
              padding: const EdgeInsets.fromLTRB(10, 8, 8, 9),
              child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                Text(rangeLabel(t.start, t.end), maxLines: 1, overflow: TextOverflow.ellipsis, style: ui(13.5, w: FontWeight.w700)),
                Text([if (t.place != null) t.place!, '${fmtInt(t.photos)}장'].join(' · '), maxLines: 1, overflow: TextOverflow.ellipsis, style: ui(12, color: C.ink2)),
              ]),
            ),
          ]),
        ),
      ),
    );
  }

  void _show(DateTime m) {
    final now = DateTime.now(), last = DateTime(now.year, now.month);
    if (m.isAfter(last)) m = last; // no trips in the future
    if (m == _m) return;
    setState(() {
      _touched = true;
      _dir = m.isAfter(_m) ? 1 : -1;
      _m = m;
    });
    widget.onMonth?.call(_m);
  }

  /// The years to offer: back to the oldest photo on the phone (at least 16 years, operator 12-03: it stopped at 2011).
  List<int> get _years {
    final now = DateTime.now().year;
    final oldest = [for (final d in widget.photos.keys) d.year].fold(now - 15, math.min);
    return [for (var y = now; y >= oldest; y--) y];
  }

  /// 월 works like 년: a sheet of the twelve months, those with photos marked (operator 12-03).
  Future<void> _pickMonth() async {
    final have = {for (final e in widget.photos.entries) if (e.value > 0 && e.key.year == _m.year) e.key.month};
    final mo = await showSheet<int>(
      context,
      (c) => Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Text('${_m.year}년 몇 월이에요?', style: ui(17, w: FontWeight.w700)),
        const SizedBox(height: 14),
        GridView.count(
          shrinkWrap: true,
          crossAxisCount: 4,
          mainAxisSpacing: 8,
          crossAxisSpacing: 8,
          childAspectRatio: 1.9,
          children: [
            for (var m = 1; m <= 12; m++)
              GestureDetector(
                onTap: () => Navigator.of(c).pop(m),
                child: Container(
                  alignment: Alignment.center,
                  decoration: cardDeco(color: m == _m.month ? C.ink : C.card, r: 12),
                  child: Row(mainAxisSize: MainAxisSize.min, children: [
                    Text('$m월', style: nm(14, w: FontWeight.w600, color: m == _m.month ? C.paper : C.ink)),
                    if (have.contains(m)) ...[
                      const SizedBox(width: 4),
                      Container(width: 5, height: 5, decoration: const BoxDecoration(color: C.oak1, shape: BoxShape.circle)),
                    ],
                  ]),
                ),
              ),
          ],
        ),
      ]),
    );
    if (mo != null) _show(DateTime(_m.year, mo));
  }

  Future<void> _pickYear() async {
    final y = await showSheet<int>(
      context,
      (c) => Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Text('몇 년도 여행이에요?', style: ui(17, w: FontWeight.w700)),
        const SizedBox(height: 14),
        GridView.count(
          shrinkWrap: true,
          crossAxisCount: 4,
          mainAxisSpacing: 8,
          crossAxisSpacing: 8,
          childAspectRatio: 1.9,
          children: [
            for (final y in _years)
              GestureDetector(
                onTap: () => Navigator.of(c).pop(y),
                child: Container(
                  alignment: Alignment.center,
                  decoration: cardDeco(color: y == _m.year ? C.ink : C.card, r: 12),
                  child: Text('$y', style: nm(14, w: FontWeight.w600, color: y == _m.year ? C.paper : C.ink)),
                ),
              ),
          ],
        ),
      ]),
    );
    if (y != null) _show(DateTime(y, _m.month));
  }

  void _tap(DateTime d) => setState(() {
        _touched = true;
        if (_s == null || _e != null || d.isBefore(_s!)) {
          _s = d;
          _e = null;
        } else {
          _e = d;
        }
      });

  List<DateTime> get _days {
    if (_s == null) return [];
    final e = _e ?? _s!;
    return [for (var d = _s!; !d.isAfter(e); d = DateTime(d.year, d.month, d.day + 1)) d];
  }

  @override
  Widget build(BuildContext context) {
    final days = _days;
    final photos = days.fold(0, (s, d) => s + (widget.photos[d] ?? 0));
    final videos = days.fold(0, (s, d) => s + (widget.videos[d] ?? 0));
    return NbScaffold(
      back: '✕',
      onBack: widget.onClose,
      right: topLabel('1 / 4'),
      title: '언제 다녀왔어요?',
      body: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        if (widget.partial != null)
          Padding(
            padding: const EdgeInsets.only(bottom: 12),
            child: Warn('사진을 일부만 볼 수 있어요.',
                '허용한 ${widget.partial}장에서만 찾아요. 모두 허용해야 날짜만으로 여행 사진을 다 찾고, 사진에 든 위치도 읽어요.'),
          ),
        AnimatedSize(
          duration: Duration(milliseconds: MediaQuery.disableAnimationsOf(context) ? 0 : 300),
          alignment: Alignment.topCenter,
          child: widget.trips.isNotEmpty || widget.searching ? _tripCards() : const SizedBox(width: double.infinity),
        ),
        Row(crossAxisAlignment: CrossAxisAlignment.center, children: [
          GestureDetector(
            onTap: _pickYear,
            child: Container(
              padding: const EdgeInsets.fromLTRB(10, 5, 4, 5),
              decoration: cardDeco(color: C.card, r: 999),
              child: Row(mainAxisSize: MainAxisSize.min, children: [
                Text('${_m.year}년', style: nm(14, w: FontWeight.w600)),
                const Icon(Icons.arrow_drop_down_rounded, size: 20, color: C.ink2),
              ]),
            ),
          ),
          const SizedBox(width: 6),
          GestureDetector(
            onTap: _pickMonth,
            child: Container(
              padding: const EdgeInsets.fromLTRB(10, 5, 4, 5),
              decoration: cardDeco(color: C.card, r: 999),
              child: Row(mainAxisSize: MainAxisSize.min, children: [
                Text('${_m.month}월', style: nm(14, w: FontWeight.w600)),
                const Icon(Icons.arrow_drop_down_rounded, size: 20, color: C.ink2),
              ]),
            ),
          ),
          const Spacer(),
          for (final (g, dm, l) in [(Icons.chevron_left_rounded, -1, '이전 달'), (Icons.chevron_right_rounded, 1, '다음 달')])
            Semantics(
              button: true,
              label: l,
              child: GestureDetector(
                behavior: HitTestBehavior.opaque,
                onTap: () => _show(DateTime(_m.year, _m.month + dm)),
                child: SizedBox(width: 40, height: 40, child: Center(child: Icon(g, size: 24, color: C.ink))),
              ),
            ),
        ]),
        const SizedBox(height: 6),
        GestureDetector(
          // swipe left = next month, right = earlier; taps still reach the day cells
          onHorizontalDragEnd: (d) {
            final v = d.primaryVelocity ?? 0;
            if (v.abs() > 150) _show(DateTime(_m.year, _m.month + (v < 0 ? 1 : -1)));
          },
          child: ClipRect(
            child: AnimatedSwitcher(
              duration: const Duration(milliseconds: 220),
              transitionBuilder: (child, a) {
                final inc = child.key == ValueKey(_m);
                final from = Offset((inc ? 1 : -1) * _dir * .35, 0);
                return FadeTransition(
                  opacity: a,
                  child: SlideTransition(position: Tween(begin: from, end: Offset.zero).animate(a), child: child),
                );
              },
              layoutBuilder: (cur, prev) => Stack(alignment: Alignment.topCenter, children: [...prev, if (cur != null) cur]),
              child: KeyedSubtree(key: ValueKey(_m), child: _grid()),
            ),
          ),
        ),
        Padding(
          padding: const EdgeInsets.only(top: 6),
          child: Row(children: [
            Container(width: 14, height: 14, decoration: BoxDecoration(color: C.oak1.withValues(alpha: .5), borderRadius: BorderRadius.circular(4))),
            const SizedBox(width: 6),
            Expanded(child: Text('사진이 있는 날이에요. 많을수록 진해요', style: ui(12, color: C.ink2))),
          ]),
        ),
        Container(
          margin: const EdgeInsets.only(top: 10),
          padding: const EdgeInsets.only(top: 10),
          decoration: const BoxDecoration(border: Border(top: BorderSide(color: C.line))),
          child: Row(crossAxisAlignment: CrossAxisAlignment.baseline, textBaseline: TextBaseline.alphabetic, children: [
            Text(_s == null ? '처음 날과 끝 날을 눌러요' : rangeLabel(_s!, _e ?? _s!), style: nm(15, w: FontWeight.w600)),
            const Spacer(),
            if (_s != null) Text('사진 ${fmtInt(photos)} · 영상 ${fmtInt(videos)}', style: nm(11.5, color: C.ink2)),
          ]),
        ),
        const SizedBox(height: 12),
        LayoutBuilder(
          builder: (_, c) => Wrap(spacing: 6, runSpacing: 6, children: [
            for (final d in days)
              Container(
                width: (c.maxWidth - 12) / 3,
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
                decoration: cardDeco(color: C.card, r: 12),
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text('${d.day} ${weekdays[d.weekday - 1]}', style: nm(11, color: C.ink2)),
                  const SizedBox(height: 2),
                  Text(fmtInt(widget.photos[d] ?? 0), style: nm(16, w: FontWeight.w600)),
                ]),
              ),
          ]),
        ),
      ]),
      fade: widget.partial != null && !_goOn,
      foot: widget.partial != null && !_goOn
          ? [
              Btn('설정에서 모두 허용', onTap: widget.onOpenSettings),
              Btn('${widget.partial}장으로 계속', ghost: true, onTap: () => setState(() => _goOn = true)),
            ]
          : [Btn('다음', onTap: _s == null ? null : () => widget.onNext(_s!, _e ?? _s!))],
    );
  }

  Widget _grid() {
    final first = DateTime(_m.year, _m.month);
    final offset = first.weekday % 7; // Sunday first
    final n = DateTime(_m.year, _m.month + 1, 0).day;
    final e = _e ?? _s;
    final cells = <Widget>[
      for (final w in const ['일', '월', '화', '수', '목', '금', '토'])
        Padding(padding: const EdgeInsets.only(bottom: 4), child: Center(child: Text(w, style: ui(10, color: C.ink2)))),
      for (var i = 0; i < offset; i++) const SizedBox(),
      for (var day = 1; day <= n; day++) _cell(DateTime(_m.year, _m.month, day), e),
    ];
    return LayoutBuilder(builder: (_, c) {
      final w = c.maxWidth / 7;
      return Wrap(runSpacing: 2, children: [
        for (final (i, x) in cells.indexed) SizedBox(width: w, height: i < 7 ? 18 : 32, child: x),
      ]);
    });
  }

  Widget _cell(DateTime d, DateTime? e) {
    final isS = _s != null && d == _s, isE = e != null && d == e && _e != null;
    final inR = _s != null && e != null && !d.isBefore(_s!) && !d.isAfter(e) && _e != null;
    final n = widget.photos[d] ?? 0;
    // operator 11-27: the more photos a day has, the darker its cell - trips show up as dark runs (1 light .. 200+ full)
    final heat = n == 0 ? 0.0 : math.min(1.0, math.log(1 + n) / math.log(201));
    final cap = isS || isE || (_s != null && _e == null && d == _s);
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTap: () => _tap(d),
      child: Container(
        decoration: inR
            ? BoxDecoration(
                color: C.tint,
                borderRadius: BorderRadius.horizontal(
                  left: Radius.circular(isS ? 16 : 0),
                  right: Radius.circular(isE ? 16 : 0),
                ),
              )
            : null,
        child: Stack(alignment: Alignment.center, children: [
          if (heat > 0 && !cap)
            Container(
              width: 32,
              height: 32,
              decoration: BoxDecoration(color: C.oak1.withValues(alpha: .14 + .56 * heat), borderRadius: BorderRadius.circular(9)),
            ),
          if (cap) Container(width: 32, height: 32, decoration: const BoxDecoration(color: C.ink, shape: BoxShape.circle)),
          Text('${d.day}', style: nm(12.5, color: cap ? C.paper : C.ink, w: cap ? FontWeight.w700 : FontWeight.w500)),
        ]),
      ),
    );
  }
}
