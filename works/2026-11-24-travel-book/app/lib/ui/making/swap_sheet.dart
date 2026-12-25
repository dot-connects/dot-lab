// D4 사진을 눌렀을 때: swap for a same-place photo (the pair's loser first), remove, or use as the cover.
import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';

import '../new_book/draft.dart';
import '../tokens.dart';
import '../widgets.dart';

class SwapAlt {
  final PhotoRef photo;
  final String label; // "아까 둘 중" | "같은 곳"
  final String time; // "13:24"
  const SwapAlt(this.photo, this.label, this.time);
}

/// Sheet body; show it with showSheet(context, (_) => SwapSheet(...)). [+N 더 보기] opens the rest of [alts] in a
/// grid in place. No [onRemove]/[onCover] = those buttons are not offered (a laid-out book does that in 다듬기).
class SwapSheet extends StatefulWidget {
  final PhotoRef photo;
  final String place, when; // "협재 해변", "6.12 금 13:20"
  final List<SwapAlt> alts; // the first 3 are shown, the rest behind [+N]
  final int samePlace; // "같은 곳 사진 14장"
  final bool isCover, isMust;
  final ValueChanged<SwapAlt> onSwap;
  final VoidCallback? onRemove, onCover, onMust;
  const SwapSheet({
    super.key,
    required this.photo,
    required this.place,
    required this.when,
    required this.alts,
    required this.samePlace,
    this.isCover = false,
    this.isMust = false,
    required this.onSwap,
    this.onRemove,
    this.onCover,
    this.onMust,
  });

  @override
  State<SwapSheet> createState() => _SwapSheetState();
}

class _SwapSheetState extends State<SwapSheet> {
  bool _all = false;

  @override
  Widget build(BuildContext context) {
    final w = widget, photo = w.photo, place = w.place, when = w.when, samePlace = w.samePlace, onSwap = w.onSwap;
    final shown = w.alts.take(3).toList(), rest = w.alts.skip(3).toList();
    final more = rest.isEmpty ? 0 : samePlace - shown.length;
    void onMore() => setState(() => _all = true);
    Widget cell(Widget pic, String b, String t, VoidCallback f) => Expanded(
          child: GestureDetector(
            onTap: f,
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              AspectRatio(aspectRatio: 1, child: pic),
              const SizedBox(height: 4),
              Text(b, style: ui(10.5, w: FontWeight.w600)),
              Text(t, style: nm(10.5, color: C.ink2)),
            ]),
          ),
        );
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, mainAxisSize: MainAxisSize.min, children: [
      // the whole photo, never a strip cut out of it: the person decides about it here
      Container(
        height: math.min(260, MediaQuery.sizeOf(context).height * .34),
        decoration: BoxDecoration(color: C.gridBg, borderRadius: BorderRadius.circular(12)),
        child: Photo(photo.path, r: 12, fit: BoxFit.contain),
      ),
      Padding(
        padding: const EdgeInsets.only(top: 10, bottom: 12),
        child: Row(crossAxisAlignment: CrossAxisAlignment.baseline, textBaseline: TextBaseline.alphabetic, children: [
          Text(place, style: ui(14.5, w: FontWeight.w700)),
          const Spacer(),
          Text(when, style: nm(11, color: C.ink2)),
        ]),
      ),
      if (samePlace > 0) ...[
        Padding(
          padding: const EdgeInsets.only(bottom: 7),
          child: Row(crossAxisAlignment: CrossAxisAlignment.baseline, textBaseline: TextBaseline.alphabetic, children: [
            Text('이 사진 대신', style: ui(12, w: FontWeight.w600)),
            const Spacer(),
            Text('같은 곳 사진 $samePlace장', style: ui(11, color: C.ink2)),
          ]),
        ),
        Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          for (final (i, a) in shown.indexed) ...[
            if (i > 0) const SizedBox(width: 6),
            cell(Photo(a.photo.path, r: 8), a.label, a.time, () => onSwap(a)),
          ],
          for (var i = shown.length; i < 3; i++) ...[const SizedBox(width: 6), const Expanded(child: SizedBox())],
          const SizedBox(width: 6),
          more > 0 && !_all
              ? cell(
                  Container(
                    alignment: Alignment.center,
                    decoration: BoxDecoration(borderRadius: BorderRadius.circular(8), border: Border.all(color: C.dash, width: 1.5)),
                    child: Text('+$more', style: nm(12, w: FontWeight.w600)),
                  ),
                  '',
                  '더 보기',
                  onMore)
              : const Expanded(child: SizedBox()),
        ]),
        if (_all)
          Padding(
            padding: const EdgeInsets.only(top: 8),
            child: ConstrainedBox(
              constraints: BoxConstraints(maxHeight: MediaQuery.sizeOf(context).height * .32),
              child: GridView.count(
                shrinkWrap: true,
                crossAxisCount: 4,
                mainAxisSpacing: 6,
                crossAxisSpacing: 6,
                children: [for (final a in rest) GestureDetector(onTap: () => onSwap(a), child: Photo(a.photo.path, r: 8))],
              ),
            ),
          ),
      ],
      if (w.onRemove != null || w.onCover != null) ...[
        const SizedBox(height: 14),
        Row(children: [
          if (w.onMust != null) ...[
            Expanded(child: SizedBox(height: 46, child: Btn(w.isMust ? '꼭 넣어요 ✓' : '꼭 넣기', ghost: !w.isMust, height: 46, onTap: w.onMust))),
            const SizedBox(width: 8),
          ],
          if (w.onRemove != null) Expanded(child: _btn('빼기', w.onRemove)),
          if (w.onRemove != null && w.onCover != null) const SizedBox(width: 8),
          if (w.onCover != null) Expanded(child: _btn(w.isCover ? '표지예요' : (w.onMust != null ? '표지로' : '표지로 쓰기'), w.isCover ? null : w.onCover)),
        ]),
      ],
    ]);
  }

  Widget _btn(String t, VoidCallback? f) => SizedBox(height: 46, child: Btn(t, ghost: true, onTap: f));
}
