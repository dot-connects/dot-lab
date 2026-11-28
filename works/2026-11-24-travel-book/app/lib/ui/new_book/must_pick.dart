// D3 꼭 넣을 사진: the chosen albums' photos by day; up to 10 are kept no matter what the picker decides.
import 'package:material_ui/material_ui.dart';

import '../tokens.dart';
import '../widgets.dart';
import 'draft.dart';

class MustPickScreen extends StatefulWidget {
  final List<(DateTime, List<PhotoRef>)> days;
  final NewBookDraft draft; // mustInclude is edited in place
  final VoidCallback onDone;
  const MustPickScreen({super.key, required this.days, required this.draft, required this.onDone});
  @override
  State<MustPickScreen> createState() => _MustPickScreenState();
}

class _MustPickScreenState extends State<MustPickScreen> {
  final _scroll = ScrollController();
  int _cur = 0;
  double _cell = 0; // grid tile side, from the last layout
  bool _jumping = false; // a chip tap scrolls: the chip it set stays (a short last day cannot reach the top)

  static const _cols = 4, _gap = 4.0, _headH = 22.0, _headGap = 10.0;

  @override
  void initState() {
    super.initState();
    _scroll.addListener(_follow);
  }

  @override
  void dispose() {
    _scroll.dispose();
    super.dispose();
  }

  /// Where day [i]'s header starts in the scroll view. Laid out lazily (a 2,000-photo trip built every tile at once),
  /// so the offsets are computed rather than read from the headers.
  double _top(int i) {
    var y = 0.0;
    for (var k = 0; k < i; k++) {
      final rows = (widget.days[k].$2.length + _cols - 1) ~/ _cols;
      y += (k == 0 ? 0 : _headGap) + _headH + (rows == 0 ? 0 : rows * _cell + (rows - 1) * _gap);
    }
    return y + (i == 0 ? 0 : _headGap);
  }

  /// The chip follows the day being scrolled through.
  void _follow() {
    if (_jumping) return;
    var i = 0;
    while (i + 1 < widget.days.length && _top(i + 1) <= _scroll.offset + 1) {
      i++;
    }
    if (i != _cur) setState(() => _cur = i);
  }

  Set<String> get _sel => widget.draft.mustInclude;
  int _picked(List<PhotoRef> ps) => ps.where((p) => _sel.contains(p.id)).length;

  void _toggle(String id) {
    if (!widget.draft.toggleMust(id)) {
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(const SnackBar(content: Text('꼭 넣을 사진은 10장까지')));
    }
    setState(() {});
  }

  void _jump(int i) {
    setState(() => _cur = i);
    final to = _top(i).clamp(0.0, _scroll.position.maxScrollExtent);
    _jumping = true;
    _scroll.animateTo(to, duration: const Duration(milliseconds: 250), curve: Curves.easeOutCubic).whenComplete(() => _jumping = false);
  }

  @override
  Widget build(BuildContext context) {
    final n = _sel.length;
    return NbScaffold(
      onBack: widget.onDone,
      right: n > 0 ? topLabel('$n장 고름', bold: true) : null,
      title: '꼭 넣을 사진',
      lead: '고른 사진은 빠지지 않아요. 나머지는 알아서 골라요.',
      fade: true,
      scroll: false, // the photos scroll under pinned day chips, built only as they come into view
      body: Expanded(
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          _chips(),
          const SizedBox(height: 12),
          Expanded(
            child: LayoutBuilder(builder: (context, c) {
              _cell = (c.maxWidth - _gap * (_cols - 1)) / _cols;
              return CustomScrollView(controller: _scroll, slivers: [
                for (final (i, (day, ps)) in widget.days.indexed) ...[
                  SliverToBoxAdapter(
                    child: Container(
                      height: _headH,
                      margin: EdgeInsets.only(top: i == 0 ? 0 : _headGap),
                      child: Row(crossAxisAlignment: CrossAxisAlignment.baseline, textBaseline: TextBaseline.alphabetic, children: [
                        Text('${day.month}월 ${day.day}일 ${weekdays[day.weekday - 1]}', style: ui(12.5, w: FontWeight.w600)),
                        const Spacer(),
                        Text('${ps.length}장 · ${_picked(ps)}장 고름', style: nm(11, color: C.ink2)),
                      ]),
                    ),
                  ),
                  SliverGrid.builder(
                    gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(crossAxisCount: _cols, mainAxisSpacing: _gap, crossAxisSpacing: _gap),
                    itemCount: ps.length,
                    itemBuilder: (_, k) => _tile(ps[k]),
                  ),
                ],
                const SliverToBoxAdapter(child: SizedBox(height: 40)),
              ]);
            }),
          ),
        ]),
      ),
      foot: [Btn(n > 0 ? '$n장 꼭 넣기' : '돌아가기', onTap: widget.onDone)],
    );
  }

  Widget _chips() {
    Widget chip(int i) {
      final (day, ps) = widget.days[i];
      final on = i == _cur, dot = _picked(ps) > 0;
      return GestureDetector(
        onTap: () => _jump(i),
        child: Container(
          height: 30,
          padding: const EdgeInsets.symmetric(horizontal: 10),
          decoration: cardDeco(color: on ? C.ink : C.card, r: 15),
          child: Row(mainAxisAlignment: MainAxisAlignment.center, mainAxisSize: MainAxisSize.min, children: [
            Text('${day.day} ${weekdays[day.weekday - 1]} ', style: nm(12, w: FontWeight.w600, color: on ? C.paper : C.ink2)),
            Text('${ps.length}', style: nm(10.5, color: (on ? C.paper : C.ink2).withValues(alpha: .8))),
            if (dot) ...[
              const SizedBox(width: 5),
              Container(width: 5, height: 5, decoration: BoxDecoration(color: on ? C.oak1 : C.oak2, shape: BoxShape.circle)),
            ],
          ]),
        ),
      );
    }

    final n = widget.days.length;
    if (n <= 4) {
      return Row(children: [
        for (var i = 0; i < n; i++) ...[if (i > 0) const SizedBox(width: 6), Expanded(child: chip(i))],
      ]);
    }
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      child: Row(children: [for (var i = 0; i < n; i++) Padding(padding: const EdgeInsets.only(right: 6), child: chip(i))]),
    );
  }

  Widget _tile(PhotoRef p) {
    final on = _sel.contains(p.id);
    return GestureDetector(
      onTap: () => _toggle(p.id),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(6),
        child: Container(
          color: on ? C.pickedBg : C.gridBg,
          child: Stack(fit: StackFit.expand, children: [
            AnimatedScale(
              scale: on ? .86 : 1,
              duration: const Duration(milliseconds: 120),
              child: Photo(p.path, r: on ? 4 : 0),
            ),
            Positioned(
              right: 4,
              top: 4,
              child: Container(
                width: 20,
                height: 20,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  color: on ? C.ink : const Color(0x24000000),
                  border: Border.all(color: Colors.white, width: 1.5),
                ),
                child: on ? const Icon(Icons.check_rounded, size: 13, color: C.paper) : null,
              ),
            ),
          ]),
        ),
      ),
    );
  }
}
