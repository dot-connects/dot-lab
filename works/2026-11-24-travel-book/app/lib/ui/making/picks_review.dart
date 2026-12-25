// D4 고른 사진 보기: the picked photos by day, big enough to judge (4 across, r56). Tap = the photo's sheet (꼭 넣기, 빼기, 표지,
// swap); [직접 더하기] per day opens that day's other photos to choose from.
// [이대로 책 만들기] goes on to 어떤 책으로 만들까요? (choose_theme.dart), where theme and length are picked.
import 'package:material_ui/material_ui.dart';

import '../../core/plan_check.dart' show maxBookImages;
import '../new_book/draft.dart';
import '../tokens.dart';
import '../widgets.dart';
import 'video_sheet.dart';

const maxInBook = maxBookImages; // photos + videos, so /layout never gets more

class PicksReviewScreen extends StatelessWidget {
  final List<(DateTime, List<PhotoRef>)> days;
  final Set<String> must;
  final String? coverId;
  final int from; // photos the picker chose from
  final int videos;
  final String? notice; // why the phone picked these on its own (the AI did not answer)
  final int pairs; // look-alike pairs the AI left to the person
  final VoidCallback? onPairs;
  final ValueChanged<PhotoRef> onTapPhoto;
  final ValueChanged<PhotoRef>? onCover; // [표지 바꾸기]
  final ValueChanged<DateTime> onAdd;
  final VoidCallback onBack, onMake; // onMake: on to the book-shape screen
  const PicksReviewScreen({
    super.key,
    required this.days,
    required this.must,
    this.coverId,
    required this.from,
    this.videos = 0,
    this.notice,
    this.pairs = 0,
    this.onPairs,
    required this.onTapPhoto,
    this.onCover,
    required this.onAdd,
    required this.onBack,
    required this.onMake,
  });

  @override
  Widget build(BuildContext context) {
    // the days hold the picked videos too (▶ tiles); the title counts photos
    final n = days.fold(0, (s, d) => s + d.$2.where((p) => p.videoMs == null).length);
    final full = n + videos >= maxInBook;
    void add(DateTime d) {
      if (full) {
        ScaffoldMessenger.of(context)
          ..hideCurrentSnackBar()
          ..showSnackBar(const SnackBar(content: Text('후보는 $maxInBook장까지')));
      } else {
        onAdd(d);
      }
    }

    return NbScaffold(
      onBack: onBack,
      right: topLabel(videos > 0 ? '사진 $n · 영상 $videos' : '사진 $n'),
      title: '후보 $n장을 골랐어요',
      // about how many the editor places (6 of 10 candidates in the books made on 12-25 and 12-26)
      lead: n < 12
          ? '대부분 책에 들어가요. 꼭 넣을 사진은 눌러서 표시해요.'
          : '이 중 ${fmtInt((n * .6 / 5).round() * 5)}장쯤이 책에 들어가요. 꼭 넣을 사진은 눌러서 표시해요.',
      fade: true,
      body: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        if (notice != null)
          Container(
            margin: const EdgeInsets.only(bottom: 14),
            padding: const EdgeInsets.fromLTRB(14, 12, 14, 12),
            decoration: cardDeco(color: C.card, r: 14),
            child: Text(notice!, style: ui(12.5, color: C.ink, h: 1.5)),
          ),
        Padding(
          padding: const EdgeInsets.only(bottom: 14),
          child: Wrap(spacing: 8, runSpacing: 8, children: [
            _coverPill(),
            if (pairs > 0 && onPairs != null) _pill('비슷한 $pairs쌍 고르기', onPairs!),
          ]),
        ),
        for (final (i, (day, ps)) in days.indexed) ...[
          Container(
            height: 22,
            margin: EdgeInsets.only(top: i == 0 ? 0 : 14),
            child: Row(crossAxisAlignment: CrossAxisAlignment.baseline, textBaseline: TextBaseline.alphabetic, children: [
              Text('${day.month}월 ${day.day}일 ${weekdays[day.weekday - 1]}', style: ui(13, w: FontWeight.w700)),
              const Spacer(),
              Text(_count(ps), style: nm(11, color: C.ink2)),
            ]),
          ),
          GridView.count(
            crossAxisCount: 4,
            mainAxisSpacing: 5,
            crossAxisSpacing: 5,
            shrinkWrap: true,
            physics: const NeverScrollableScrollPhysics(),
            children: [
              for (final p in ps) _tile(p),
              GestureDetector(
                onTap: () => add(day),
                child: Opacity(
                  opacity: full ? .4 : 1,
                  child: Container(
                    alignment: Alignment.center,
                    decoration: BoxDecoration(borderRadius: BorderRadius.circular(6), border: Border.all(color: C.dash, width: 1.5)),
                    child: Text('직접\n더하기', textAlign: TextAlign.center, style: ui(12, w: FontWeight.w600, color: C.ink2, h: 1.35)),
                  ),
                ),
              ),
            ],
          ),
        ],
      ]),
      foot: [
        Btn('이대로 책 만들기', onTap: onMake),
      ],
    );
  }

  Widget _pill(String t, VoidCallback? f, {Widget? lead}) => Semantics(
        button: f != null,
        child: GestureDetector(
          onTap: f,
          child: Container(
            height: 44,
            padding: EdgeInsets.only(left: lead == null ? 16 : 6, right: 14),
            decoration: cardDeco(r: 22),
            child: Row(mainAxisSize: MainAxisSize.min, children: [
              if (lead != null) ...[lead, const SizedBox(width: 9)],
              Text(t, style: ui(13, w: FontWeight.w600)),
              if (f != null) const Padding(padding: EdgeInsets.only(left: 2), child: Icon(Icons.chevron_right, size: 17, color: C.ink)),
            ]),
          ),
        ),
      );

  /// Operator 11-30: the cover tile was hard to find in the grid -- say on top which photo is the cover and how to change it.
  Widget _coverPill() {
    final all = [for (final (_, ps) in days) for (final p in ps) if (p.videoMs == null) p];
    final c = all.where((p) => p.id == coverId).firstOrNull;
    return Builder(
      builder: (context) => _pill(
        c == null ? '표지 고르기' : '표지 바꾸기',
        all.isEmpty || onCover == null
            ? null
            : () => showSheet<void>(
                  context,
                  (sc) => PhotoGridSheet(
                    title: '어떤 사진을 표지로 할까요?',
                    photos: all,
                    marked: coverId,
                    onTap: (p) {
                      Navigator.of(sc).pop();
                      onCover!(p);
                    },
                  ),
                ),
        lead: c == null ? null : ClipOval(child: Photo(c.path, w: 32, h: 32)),
      ),
    );
  }

  static String _count(List<PhotoRef> ps) {
    final v = ps.where((p) => p.videoMs != null).length;
    return v == 0 ? '${ps.length}장' : '${ps.length - v}장 · 영상 $v';
  }

  Widget _tile(PhotoRef p) {
    Widget badge(String t) => Container(
          padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3.5),
          decoration: BoxDecoration(color: C.ink, borderRadius: BorderRadius.circular(10), border: Border.all(color: C.paper, width: 1)),
          child: Text(t, style: ui(10.5, w: FontWeight.w700, color: C.paper, h: 1)),
        );
    return GestureDetector(
      onTap: () => onTapPhoto(p),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(6),
        child: Stack(fit: StackFit.expand, children: [
          Container(color: C.gridBg, child: p.videoMs != null ? VideoTile(p) : Photo(p.path)),
          if (must.contains(p.id)) Positioned(right: 4, top: 4, child: badge('꼭')),
          // operator 11-29: the cover mark was easy to miss -- a frame round the tile and a full-width label
          if (p.id == coverId) ...[
            const Positioned.fill(child: IgnorePointer(child: DecoratedBox(decoration: BoxDecoration(border: Border.fromBorderSide(BorderSide(color: C.ink, width: 3)))))),
            Positioned(
              left: 0,
              right: 0,
              bottom: 0,
              child: Container(
                color: C.ink,
                padding: const EdgeInsets.symmetric(vertical: 3),
                alignment: Alignment.center,
                child: Text('표지', style: ui(11, w: FontWeight.w700, color: C.paper, h: 1.1)),
              ),
            ),
          ],
        ]),
      ),
    );
  }
}

/// A grid of photos in a sheet. [onTap]: one tap chooses and that is all; [onAdd]: several are ticked, up to [max], and a
/// button takes them.
class PhotoGridSheet extends StatefulWidget {
  final String title;
  final String? marked; // the one chosen now
  final List<PhotoRef> photos;
  final ValueChanged<PhotoRef>? onTap;
  final ValueChanged<List<String>>? onAdd;
  final int max;
  const PhotoGridSheet({super.key, required this.title, this.marked, required this.photos, this.onTap, this.onAdd, this.max = 99});
  @override
  State<PhotoGridSheet> createState() => _PhotoGridSheetState();
}

class _PhotoGridSheetState extends State<PhotoGridSheet> {
  final _sel = <String>[];

  void _tap(PhotoRef p) {
    if (widget.onTap != null) return widget.onTap!(p);
    setState(() {
      if (!_sel.remove(p.id) && _sel.length < widget.max) _sel.add(p.id);
    });
  }

  @override
  Widget build(BuildContext context) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, mainAxisSize: MainAxisSize.min, children: [
        Text(widget.title, style: ui(17, w: FontWeight.w700)),
        const SizedBox(height: 12),
        if (widget.photos.isEmpty)
          Padding(padding: const EdgeInsets.only(bottom: 20), child: Text('이 날의 다른 사진은 없어요', style: ui(13, color: C.ink2)))
        else
          ConstrainedBox(
            constraints: BoxConstraints(maxHeight: MediaQuery.sizeOf(context).height * .56),
            child: GridView.builder(
              shrinkWrap: true,
              padding: EdgeInsets.zero,
              gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(crossAxisCount: 4, mainAxisSpacing: 5, crossAxisSpacing: 5),
              itemCount: widget.photos.length,
              itemBuilder: (_, k) {
                final p = widget.photos[k], on = _sel.contains(p.id) || p.id == widget.marked;
                return Semantics(
                  button: true,
                  selected: on,
                  child: GestureDetector(
                    key: ValueKey('grid-${p.id}'),
                    onTap: () => _tap(p),
                    child: Stack(fit: StackFit.expand, children: [
                      Photo(p.path, r: 6),
                      if (on) DecoratedBox(decoration: BoxDecoration(borderRadius: BorderRadius.circular(6), border: Border.all(color: C.ink, width: 3))),
                      if (on) const Positioned(right: 5, top: 5, child: Ck(CkState.on, size: 20)),
                    ]),
                  ),
                );
              },
            ),
          ),
        if (widget.onAdd != null && widget.photos.isNotEmpty) ...[
          const SizedBox(height: 14),
          Btn(_sel.isEmpty ? '더할 사진을 골라 주세요' : '${_sel.length}장 더하기', onTap: _sel.isEmpty ? null : () => widget.onAdd!(_sel)),
        ],
      ]);
}
