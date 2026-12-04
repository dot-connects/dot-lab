// 선물받은 책 (mockup r39 e2-e3, r48 r5): the screen a gift code opens on. The sender, the cover, the download and the
// shelving in progress, then the note and [펼쳐 보기]. The same ribbon marks a gift on the shelf.
import 'package:material_ui/material_ui.dart';

import 'tokens.dart';
import 'widgets.dart';

/// 「민지 님이 보낸 책」, or 「선물받은 책」 when the giver gave no name.
String giftFromLine(String? giver) => giver == null ? '선물받은 책' : '$giver 님이 보낸 책';

/// On the shelf: 「민지 님의 선물」.
String giftShelfLine(String? giver) => giver == null ? '선물받은 책' : '$giver 님의 선물';

/// The brown 「선물」 tab with a folded corner, for the top right of a cover.
class GiftRibbon extends StatelessWidget {
  final double scale; // 1 = the arrival screen's size
  const GiftRibbon({super.key, this.scale = 1});
  @override
  Widget build(BuildContext context) => Column(crossAxisAlignment: CrossAxisAlignment.end, mainAxisSize: MainAxisSize.min, children: [
        Container(
          padding: EdgeInsets.symmetric(horizontal: 10 * scale, vertical: 4 * scale),
          decoration: BoxDecoration(color: C.oak2, borderRadius: BorderRadius.horizontal(left: Radius.circular(3 * scale)), boxShadow: const [BoxShadow(color: Color(0x40281A0A), blurRadius: 4, offset: Offset(0, 2))]),
          child: Text('선물', style: ui(12.5 * scale, w: FontWeight.w800, color: Colors.white, h: 1.2)),
        ),
        CustomPaint(size: Size(7 * scale, 5 * scale), painter: _Fold()),
      ]);
}

class _Fold extends CustomPainter {
  @override
  void paint(Canvas c, Size s) => c.drawPath(Path()..lineTo(s.width, 0)..lineTo(s.width, s.height)..close(), Paint()..color = const Color(0xFF6B4A2B));
  @override
  bool shouldRepaint(_Fold o) => false;
}

class GiftArrivalScreen extends StatelessWidget {
  final String? giver;
  final String title;
  final String meta; // "발리 · 24쪽 · 48MB" while it comes, "발리 · 24쪽 · 5.1–5.8" once shelved
  final String? cover; // the cover image once the book is unpacked; until then the title on paper
  final double progress; // 0..1
  final bool done;
  final VoidCallback? onOpen;
  final int? got, total; // bytes while the book downloads (「책을 받는 중이에요 · 18 / 45MB」); null once it is shelving
  const GiftArrivalScreen(
      {super.key, required this.giver, required this.title, required this.meta, this.cover, required this.progress, required this.done, this.onOpen, this.got, this.total});

  @override
  Widget build(BuildContext context) {
    const w = 190.0, h = 253.0;
    return Scaffold(
      backgroundColor: C.paper,
      body: SafeArea(
        child: SizedBox(
          width: double.infinity,
          child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 0, 20, 22),
          child: Column(crossAxisAlignment: CrossAxisAlignment.center, mainAxisSize: MainAxisSize.max, children: [
            const Spacer(flex: 2),
            Text(giftFromLine(giver), style: ui(14, w: FontWeight.w700, color: C.oak2)),
            const SizedBox(height: 4),
            Text(done ? '책장에 꽂았어요' : '책이 도착했어요', key: const ValueKey('gift-head'), style: ui(26, w: FontWeight.w800, h: 1.25).copyWith(letterSpacing: -.5)),
            const SizedBox(height: 26),
            Stack(clipBehavior: Clip.none, children: [
              Container(
                width: w,
                height: h,
                clipBehavior: Clip.antiAlias,
                decoration: BoxDecoration(color: C.gridBg, borderRadius: BorderRadius.circular(6), boxShadow: const [BoxShadow(color: Color(0x59281A0A), blurRadius: 24, offset: Offset(0, 10))]),
                child: Stack(fit: StackFit.expand, children: [
                  if (cover != null) Image(image: sizedImage(context, cover!, w, h), fit: BoxFit.cover),
                  const DecoratedBox(decoration: BoxDecoration(gradient: LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, stops: [.55, 1], colors: [Color(0x00000000), Color(0x80000000)]))),
                  Positioned(left: 14, right: 14, bottom: 14, child: Text(title, maxLines: 2, overflow: TextOverflow.ellipsis, style: ui(26, w: FontWeight.w800, color: Colors.white, h: 1.1))),
                ]),
              ),
              const Positioned(top: 16, right: -8, child: GiftRibbon()),
            ]),
            const SizedBox(height: 18),
            Text(meta, key: const ValueKey('gift-meta'), style: ui(14, color: C.body)),
            const Spacer(),
            if (!done) ...[
              SizedBox(
                width: 200,
                child: ClipRRect(borderRadius: BorderRadius.circular(2), child: LinearProgressIndicator(key: const ValueKey('gift-progress'), value: progress, minHeight: 4, color: C.ink, backgroundColor: C.line)),
              ),
              const SizedBox(height: 10),
              if (got == null)
                Text('책장에 꽂는 중이에요', style: ui(13.5, color: C.body))
              else
                Text.rich(TextSpan(style: ui(13.5, color: C.body), children: [
                  const TextSpan(text: '책을 받는 중이에요 · '),
                  TextSpan(text: '${got! ~/ 1048576}', style: ui(13.5, w: FontWeight.w800)),
                  TextSpan(text: ' / ${((total ?? 0) / 1048576).ceil()}MB'),
                ])),
              const Spacer(flex: 2),
            ] else ...[
              Text('글·색·글자는 내 마음대로 다듬을 수 있어요.\n사진은 받은 그대로예요.', textAlign: TextAlign.center, style: ui(13.5, color: C.body, h: 1.5)),
              const SizedBox(height: 14),
              Btn('펼쳐 보기', onTap: onOpen),
            ],
          ]),
        )),
      ),
    );
  }
}
