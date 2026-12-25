// D5 책 보기: top bar [다듬기][내보내기] around the book runtime (a WebView, passed in as [page]),
// a one-time tip at the bottom or a failure banner at the top, and the page long-press sheet.
import 'package:material_ui/material_ui.dart';

import 'tokens.dart';
import 'widgets.dart' show Btn;

const bookBg = Color(0xFFE6DDCF);
const maxRewrites = 20; // [글 다시 쓰기] per book

class BookTip {
  final String text;
  final bool soft; // soft = paper card without a button
  final VoidCallback? onOk; // shows "확인"
  const BookTip(this.text, {this.soft = false, this.onOk});
}

class BookBanner {
  final String title, text, primary, secondary;
  final VoidCallback onPrimary, onSecondary;
  const BookBanner(this.title, this.text,
      {required this.primary, required this.secondary, required this.onPrimary, required this.onSecondary});
}

class BookView extends StatelessWidget {
  final String title;
  final Widget page; // the book runtime
  final VoidCallback onBack, onEdit, onExport;
  final bool exportLocked;
  final BookTip? tip;
  final BookBanner? banner;
  final String? statusLine;
  final String? statusAction;
  final VoidCallback? onStatusAction;
  // the finished book before it is confirmed (cover + a few pages, the rest veiled): a line, a primary and a secondary button
  final String? previewTitle, previewNote, confirmLabel, refundLabel;
  final VoidCallback? onConfirm, onRefund;
  final VoidCallback? onGift; // 책 선물하기; null = not offered (a gifted book)
  final bool giftLocked; // an unpaid preview cannot be gifted
  final bool spread; // two pages per screen
  final VoidCallback? onSpread; // toggles one page / two pages
  final bool endCard; // on the last page of a just confirmed book: an invitation to 다듬기
  final bool chrome; // the bars are showing (a tap in the middle of the book toggles them)
  final String? pageLabel; // "3 / 24", shown with the bars
  // right after making: [다듬기][내보내기][완료] (完료 = it is on the shelf, operator 11-29); opened from the shelf: one
  // ⋯ with both inside
  final VoidCallback? onDone;
  const BookView({
    this.onDone,
    this.endCard = false,
    this.chrome = true,
    this.pageLabel,
    this.spread = false,
    this.onSpread,
    super.key,
    required this.title,
    required this.page,
    required this.onBack,
    required this.onEdit,
    required this.onExport,
    this.exportLocked = false,
    this.tip,
    this.banner,
    this.statusLine,
    this.statusAction,
    this.onStatusAction,
    this.previewTitle,
    this.previewNote,
    this.confirmLabel,
    this.refundLabel,
    this.onConfirm,
    this.onRefund,
    this.onGift,
    this.giftLocked = false,
  });

  void _more(BuildContext context) => showModalBottomSheet<void>(
        context: context,
        backgroundColor: C.paper,
        showDragHandle: true,
        builder: (c) => SafeArea(
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            for (final (icon, t, sub, f) in [
              (Icons.ios_share, '내보내기', '사진첩·PDF·공유', onExport),
              (Icons.edit_outlined, '다듬기', '표지·글자·제목·사진 고치기', onEdit),
              if (onGift != null) (Icons.card_giftcard, '책 선물하기', '선물 코드를 만들어 카카오톡 등으로 보내요', onGift!),
            ])
              ListTile(
                leading: Icon(icon, color: C.ink),
                title: Text(t, style: ui(15, w: FontWeight.w700)),
                subtitle: Text(exportLocked && t == '내보내기' ? 'AI가 책을 마무리하면 사용할 수 있어요' : giftLocked && t == '책 선물하기' ? '받기를 마친 책만 선물할 수 있어요' : sub, style: ui(12.5, color: C.ink2)),
                onTap: exportLocked && t == '내보내기' || giftLocked && t == '책 선물하기' ? null : () {
                  Navigator.of(c).pop();
                  f();
                },
              ),
            const SizedBox(height: 8),
          ]),
        ),
      );

  @override
  Widget build(BuildContext context) {
    // drawn 30 tall, touched over the bar's whole height
    Widget em(String t, bool f, VoidCallback onTap) => Semantics(button: true, child: GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTap: onTap,
          child: SizedBox(height: 44, child: Center(widthFactor: 1, child: Container(
            height: 30,
            padding: const EdgeInsets.symmetric(horizontal: 11),
            alignment: Alignment.center,
            decoration: BoxDecoration(
              color: f ? C.ink : null,
              borderRadius: BorderRadius.circular(15),
              border: f ? null : Border.all(color: C.ink, width: 1.5),
            ),
            child: Text(t, style: ui(12.5, w: FontWeight.w600, color: f ? C.paper : C.ink)),
          ))),
        ));
    final b = banner, t = tip;
    // [다듬기][내보내기] left the title about 36 dp on a 360 dp phone and clipped [완료] at larger text: under ⋯ there
    final tight = MediaQuery.sizeOf(context).width < 480 * MediaQuery.textScalerOf(context).scale(1);
    final more = Semantics(
      button: true,
      label: '다듬기·내보내기',
      child: GestureDetector(
        key: const ValueKey('book-more'),
        behavior: HitTestBehavior.opaque,
        onTap: () => _more(context),
        child: const SizedBox(width: 44, height: 44, child: Icon(Icons.more_horiz, size: 24, color: C.ink)),
      ),
    );
    // clip: the hidden bar slides up by its own height, which would otherwise paint under the status bar
    final book = ClipRect(child: Stack(children: [
          Positioned.fill(child: page),
          // the bar floats over the book (like an e-reader) and slides away while reading
          Positioned(
            left: 0,
            right: 0,
            top: 0,
            child: AnimatedSlide(
            offset: chrome ? Offset.zero : const Offset(0, -1.2),
            duration: const Duration(milliseconds: 220),
            curve: Curves.easeOutCubic,
            child: Container(
            height: 44,
            decoration: const BoxDecoration(color: bookBg, boxShadow: [BoxShadow(color: Color(0x1A3C2814), blurRadius: 8, offset: Offset(0, 2))]),
            child: Padding(
              padding: const EdgeInsets.only(left: 6, right: 12),
              child: Row(children: [
                GestureDetector(
                  onTap: onBack,
                  behavior: HitTestBehavior.opaque,
                  child: const SizedBox(width: 36, height: 44, child: Center(child: Icon(Icons.arrow_back_ios_new_rounded, size: 18, color: C.ink))),
                ),
                Expanded(child: Text(title, style: ui(14.5, w: FontWeight.w700), maxLines: 1, overflow: TextOverflow.ellipsis)),
                if (onSpread != null) ...[
                  Semantics(button: true, label: spread ? '한 쪽으로 보기' : '두 쪽으로 보기', excludeSemantics: true, child: GestureDetector(
                    onTap: onSpread,
                    behavior: HitTestBehavior.opaque,
                    child: SizedBox(
                      height: 44,
                      child: Row(children: [
                        // names what a tap turns it into (operator 11-30), not the current mode
                        Icon(spread ? Icons.crop_portrait : Icons.auto_stories_outlined, size: 18, color: C.ink),
                        const SizedBox(width: 3),
                        if (!tight || onDone == null) Text(spread ? '한 쪽으로' : '두 쪽으로', style: ui(12, w: FontWeight.w600)),
                      ]),
                    ),
                  )),
                  const SizedBox(width: 10),
                ],
                if (onConfirm != null) const SizedBox(width: 44)
                else if (onDone == null)
                  more
                else ...[
                  if (tight) ...[
                    more,
                    em('다듬기', false, onEdit),
                  ] else ...[
                    em('다듬기', false, onEdit),
                    const SizedBox(width: 6),
                    if (!exportLocked) em('내보내기', false, onExport),
                  ],
                  const SizedBox(width: 8),
                  em('완료', true, onDone!),
                ],
              ]),
            ),
          ),
          ),
          ),
          if (pageLabel != null && !endCard)
            Positioned(
              left: 0,
              right: 0,
              bottom: 14,
              child: IgnorePointer(
                child: AnimatedOpacity(
                  opacity: chrome ? 1 : 0,
                  duration: const Duration(milliseconds: 220),
                  child: Center(
                    child: Container(
                      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 6),
                      decoration: BoxDecoration(color: C.ink.withValues(alpha: .78), borderRadius: BorderRadius.circular(14)),
                      child: Text(pageLabel!, style: nm(12.5, color: C.paper, w: FontWeight.w600)),
                    ),
                  ),
                ),
              ),
            ),
              if (b != null)
                Positioned(
                  left: 14,
                  right: 14,
                  top: 52,
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 11),
                    decoration: BoxDecoration(color: C.ink, borderRadius: BorderRadius.circular(14)),
                    child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                      Text(b.title, style: ui(13, w: FontWeight.w700, color: C.paper)),
                      const SizedBox(height: 2),
                      Text(kw(b.text), style: ui(11.5, color: C.paper, h: 1.5)),
                      const SizedBox(height: 9),
                      Row(children: [
                        _pill(b.primary, b.onPrimary, ghost: false),
                        const SizedBox(width: 6),
                        _pill(b.secondary, b.onSecondary, ghost: true),
                      ]),
                    ]),
                  ),
                ),
              if (statusLine != null)
                Positioned(left: 14, right: 14, top: 52,
                  child: Container(padding: const EdgeInsets.all(12),
                    decoration: BoxDecoration(color: C.paper, borderRadius: BorderRadius.circular(12)),
                    child: Column(mainAxisSize: MainAxisSize.min, children: [
                      Text(statusLine!, style: ui(12, color: C.body)),
                      if (statusAction != null) TextButton(onPressed: onStatusAction, child: Text(statusAction!)),
                    ]))),
              if (endCard)
                Positioned(
                  left: 14,
                  right: 14,
                  bottom: 14,
                  child: Center(
                    child: Container(
                      key: const ValueKey('end-card'),
                      constraints: const BoxConstraints(maxWidth: 440),
                      padding: const EdgeInsets.fromLTRB(16, 14, 14, 14),
                      decoration: BoxDecoration(
                          color: C.card, borderRadius: BorderRadius.circular(16), boxShadow: const [BoxShadow(color: Color(0x2E3C2814), blurRadius: 18, offset: Offset(0, 6))]),
                      child: Row(children: [
                        Expanded(
                          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                            Text('고치고 싶은 곳이 있나요?', style: ui(14.5, w: FontWeight.w700)),
                            const SizedBox(height: 3),
                            Text(kw('사진, 글, 색, 표지를 언제든 몇 번이든 고칠 수 있어요.'), style: ui(12, color: C.body, h: 1.45)),
                          ]),
                        ),
                        const SizedBox(width: 12),
                        em('다듬기', true, onEdit),
                      ]),
                    ),
                  ),
                ),
              if (t != null)
                Positioned(
                  left: 18,
                  right: 18,
                  bottom: 20,
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 11),
                    decoration: BoxDecoration(
                      color: t.soft ? C.paper : C.ink,
                      borderRadius: BorderRadius.circular(14),
                      boxShadow: t.soft ? const [BoxShadow(color: Color(0x1F3C2814), blurRadius: 12, offset: Offset(0, 4))] : null,
                    ),
                    child: Row(children: [
                      Expanded(child: Text(kw(t.text), style: ui(12, h: 1.45, color: t.soft ? C.body : C.paper))),
                      if (t.onOk != null) ...[
                        const SizedBox(width: 10),
                        GestureDetector(onTap: t.onOk, child: Text('확인', style: ui(12, w: FontWeight.w600, color: C.oak1))),
                      ],
                    ]),
                  ),
                ),
    ]));
    // before confirming, the sheet takes its own space (a bottom strip, or a right column when wide) so it never covers
    // the page or its number (r39-A)
    final size = MediaQuery.sizeOf(context);
    final wide = size.width > size.height;
    return Scaffold(
      backgroundColor: bookBg,
      body: SafeArea(
        // the book keeps its place in the tree when the sheet goes: confirming must not build a new WebView (it opened at the cover)
        child: Flex(
          direction: wide ? Axis.horizontal : Axis.vertical,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Expanded(child: book),
            if (onConfirm != null) wide ? SizedBox(width: 250, child: _confirmSheet(wide: true)) : _confirmSheet(wide: false),
          ],
        ),
      ),
    );
  }

  Widget _confirmSheet({required bool wide}) {
    final cancel = onRefund == null
        ? null
        : Btn(refundLabel ?? '취소하고 환불받기', key: const ValueKey('refund'), ghost: true, onTap: onRefund, height: 46);
    final ok = Btn(confirmLabel ?? '확정하고 끝까지 보기', key: const ValueKey('confirm'), onTap: onConfirm, height: 46);
    return Container(
      padding: EdgeInsets.fromLTRB(18, wide ? 18 : 14, 18, wide ? 18 : 14),
      decoration: BoxDecoration(
          color: C.paper,
          borderRadius: wide ? const BorderRadius.horizontal(left: Radius.circular(22)) : const BorderRadius.vertical(top: Radius.circular(22)),
          boxShadow: const [BoxShadow(color: Color(0x2E3C2814), blurRadius: 18, offset: Offset(0, -4))]),
      child: Column(mainAxisSize: MainAxisSize.min, mainAxisAlignment: MainAxisAlignment.center, crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Text(previewTitle ?? '', key: const ValueKey('preview-title'), style: ui(14.5, w: FontWeight.w800, h: 1.35)),
        if (previewNote != null) Padding(padding: const EdgeInsets.only(top: 3), child: Text(kw(previewNote!), style: ui(12, color: C.body, h: 1.45))),
        const SizedBox(height: 12),
        if (wide) ...[
          ok,
          if (cancel != null) ...[const SizedBox(height: 8), cancel],
        ] else
          Row(children: [
            if (cancel != null) ...[Expanded(flex: 5, child: cancel), const SizedBox(width: 10)],
            Expanded(flex: 7, child: ok),
          ]),
      ]),
    );
  }

  Widget _pill(String t, VoidCallback f, {required bool ghost}) => GestureDetector(
        onTap: f,
        child: Container(
          height: 32,
          padding: const EdgeInsets.symmetric(horizontal: 14),
          alignment: Alignment.center,
          decoration: BoxDecoration(
            color: ghost ? null : C.paper,
            borderRadius: BorderRadius.circular(16),
            border: ghost ? Border.all(color: C.paper.withValues(alpha: .6), width: 1.5) : null,
          ),
          child: Text(t, style: ui(12, w: FontWeight.w600, color: ghost ? C.paper : C.ink)),
        ),
      );
}

/// Long-press on a page: [사진 바꾸기] [글 다시 쓰기]. Show with showSheet(context, (_) => PageSheet(...)).
class PageSheet extends StatelessWidget {
  final String heading; // "2쪽 · 협재 해변"
  final String when; // "6.12 금 13:20"
  final int samePlace; // photos to swap from
  final int rewrites; // used so far in this book
  final VoidCallback onSwapPhoto, onRewrite;
  final String? limitedWhy; // the limited 다듬기 mode (gifted book): why photos cannot be swapped; null = not limited
  final bool rewriteClosed; // the AI rewrite is over for this book; words are still edited by hand
  const PageSheet({
    this.limitedWhy,
    this.rewriteClosed = false,
    super.key,
    required this.heading,
    required this.when,
    required this.samePlace,
    required this.rewrites,
    required this.onSwapPhoto,
    required this.onRewrite,
  });

  @override
  Widget build(BuildContext context) {
    final spent = rewrites >= maxRewrites;
    Widget opt(IconData ic, String t, String s, VoidCallback? f) => Opacity(
          opacity: f == null ? .45 : 1,
          child: GestureDetector(
            onTap: f,
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 11),
              decoration: cardDeco(color: C.card, r: 14),
              child: Row(children: [
                Container(
                  width: 36,
                  height: 36,
                  decoration: BoxDecoration(color: C.paper, borderRadius: BorderRadius.circular(10)),
                  child: Icon(ic, size: 18, color: C.ink),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    Text(t, style: ui(13.5, w: FontWeight.w700)),
                    const SizedBox(height: 1),
                    Text(kw(s), style: ui(11, color: C.ink2, h: 1.38)),
                  ]),
                ),
              ]),
            ),
          ),
        );
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, mainAxisSize: MainAxisSize.min, children: [
      Padding(
        padding: const EdgeInsets.only(bottom: 10),
        child: Row(crossAxisAlignment: CrossAxisAlignment.baseline, textBaseline: TextBaseline.alphabetic, children: [
          Expanded(child: Text(heading, style: ui(16, w: FontWeight.w700, h: 1.35))),
          Text(when, style: nm(11, color: C.ink2)),
        ]),
      ),
      opt(Icons.swap_horiz, '사진 바꾸기', limitedWhy != null ? '$limitedWhy 크기·위치는 [다듬기]에서' : '같은 곳·같은 날 사진 $samePlace장 중에서. 빼기·표지는 [다듬기]에서', limitedWhy != null ? null : onSwapPhoto),
      const SizedBox(height: 8),
      opt(Icons.edit_outlined, '글 다시 쓰기', rewriteClosed ? '이 책은 글을 직접 고칠 수 있어요 · [다듬기]' : spent ? '이 책은 다시 쓰기를 다 썼어요' : '이 쪽 글만 새로 받아요. 5초쯤 · 직접 고치려면 [다듬기]',
          rewriteClosed || spent ? null : onRewrite),
    ]);
  }
}
