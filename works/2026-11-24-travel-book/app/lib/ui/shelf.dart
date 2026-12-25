// D2 shelf home (mockups/r24-home, picked 11-28): three views of the same books -- 진열 (face-out, two per shelf),
// 연도 (years on one line), 한 권씩 (one book on a stage) -- the empty shelf, and the long-press menu with an inline
// delete confirm.
import 'dart:math' as math;
import 'dart:ui' show ImageFilter;

import 'package:material_ui/material_ui.dart';

import '../core/library.dart';
import 'gift_arrival.dart';
import 'tokens.dart';

/// The mode button walks these in order: 진열 -> 연도 -> 한 권씩 -> 진열.
enum ShelfView {
  display('진열'),
  year('연도'),
  one('한 권씩');

  final String label;
  const ShelfView(this.label);
  ShelfView get next => values[(index + 1) % values.length];
}

const _wall2 = Color(0xFFE6DCCB);
const _ease = Cubic(.2, .8, .2, 1);

class Shelf extends StatefulWidget {
  final List<ShelfBook> books;
  final ShelfView view;
  final ValueChanged<ShelfView> onViewChanged; // the caller remembers the choice (settings)
  final ValueChanged<ShelfBook> onOpen, onExport, onRename, onDelete;
  final VoidCallback onNew, onSettings;
  final VoidCallback? onGiftIn; // 선물 받기: the pill at the bottom left, empty shelf or not (null = not offered)
  final bool newBlocked; // the month's AI ceiling is reached: 새 책 is off with a line saying so
  final DateTime? now;
  const Shelf({
    super.key,
    required this.books,
    required this.view,
    required this.onViewChanged,
    required this.onOpen,
    required this.onExport,
    required this.onRename,
    required this.onDelete,
    required this.onNew,
    required this.onSettings,
    this.onGiftIn,
    this.newBlocked = false,
    this.now,
  });
  @override
  State<Shelf> createState() => _ShelfState();
}

class _ShelfState extends State<Shelf> {
  final _stackKey = GlobalKey();
  (ShelfBook, Rect)? _menu;
  bool _confirm = false;
  int _page = 0; // 한 권씩: the book in front (index into [_ordered])
  String? _front; // ...and its id: a book coming or going ("사진 고르는 중") must not swap the one in front

  void _longPress(ShelfBook b, BuildContext bookCtx) {
    if (b.busy != null) return; // nothing to rename, export or delete yet
    final box = bookCtx.findRenderObject() as RenderBox;
    final stack = _stackKey.currentContext!.findRenderObject() as RenderBox;
    final tl = stack.globalToLocal(box.localToGlobal(Offset.zero));
    setState(() {
      _menu = (b, tl & box.size);
      _confirm = false;
    });
  }

  void _close() => setState(() => _menu = null);

  /// Newest year first, newest trip first: the order of 연도 and 한 권씩.
  List<ShelfBook> get _ordered => [for (final (_, bs) in groupByYear(widget.books)) ...bs];

  @override
  Widget build(BuildContext context) {
    final books = widget.books;
    final real = books.where((b) => b.id != pickingId).length;
    final photos = books.fold(0, (s, b) => s + b.photos);
    final view = widget.view;
    final ordered = _ordered;
    final at = _front == null ? -1 : ordered.indexWhere((b) => b.id == _front);
    if (at >= 0) _page = at;
    if (_page >= ordered.length) _page = math.max(0, ordered.length - 1);
    final ink2 = view == ShelfView.one && books.isNotEmpty ? const Color(0xFF48423A) : C.ink2; // grey on the tinted glow
    return Scaffold(
      body: Stack(children: [
        // the wall: light from above (진열, and under the 한 권씩 glow); 연도 sits on plain paper
        Positioned.fill(
          child: AnimatedOpacity(
            opacity: view == ShelfView.year ? 0 : 1,
            duration: const Duration(milliseconds: 400),
            // r28: a warm plaster wall -- light from above and a fine grain
            child: const DecoratedBox(
              decoration: BoxDecoration(
                gradient: LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, colors: [Color(0xFFF2EBE0), _wall2]),
              ),
              child: DecoratedBox(
                decoration: BoxDecoration(
                  gradient: RadialGradient(
                    center: Alignment.topCenter,
                    radius: 1.2,
                    colors: [Color(0xFFF7F2EA), Color(0x00F7F2EA)],
                    stops: [0, .7],
                  ),
                ),
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    image: DecorationImage(image: AssetImage('assets/ui/plaster.png'), repeat: ImageRepeat.repeat, scale: 2),
                  ),
                ),
              ),
            ),
          ),
        ),
        Positioned.fill(
          child: AnimatedSwitcher(
            duration: const Duration(milliseconds: 500),
            child: view == ShelfView.one && ordered.isNotEmpty ? RepaintBoundary(child: _Glow(ordered[_page], key: const ValueKey('glow'))) : const SizedBox.expand(),
          ),
        ),
        SafeArea(
          child: Stack(key: _stackKey, children: [
            Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Padding(
                padding: const EdgeInsets.fromLTRB(24, 10, 14, 0),
                child: Row(children: [
                  Expanded(
                    child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                      Text('내 책장', style: ui(25, w: FontWeight.w800, h: 1.2).copyWith(letterSpacing: -.7)),
                      const SizedBox(height: 3),
                      Text(books.isEmpty ? '아직 비어 있어요' : real == 0 ? '첫 책을 만드는 중' : '$real권 · 사진 ${fmtInt(photos)}장',
                          style: nm(13, color: ink2, ls: -.1)),
                    ]),
                  ),
                  Semantics(
                    button: true,
                    label: '설정',
                    child: GestureDetector(
                      behavior: HitTestBehavior.opaque,
                      onTap: widget.onSettings,
                      child: SizedBox(width: 44, height: 44, child: Icon(Icons.settings_outlined, size: 21, color: ink2)),
                    ),
                  ),
                  const SizedBox(width: 2),
                  _mode(),
                ]),
              ),
              Expanded(
                child: AnimatedSwitcher(
                  duration: const Duration(milliseconds: 240),
                  switchInCurve: Curves.easeOut,
                  switchOutCurve: Curves.easeIn,
                  transitionBuilder: (child, a) => _roll(child, a, ValueKey(view), 6 / 700),
                  layoutBuilder: (cur, prev) => Stack(fit: StackFit.expand, children: [...prev, ?cur]), // fill: 한 권씩 starts at the top
                  child: KeyedSubtree(key: ValueKey(view), child: _body(view, ordered)),
                ),
              ),
            ]),
            if (widget.onGiftIn != null) Positioned(left: 20, bottom: 24, child: _giftIn()),
            Positioned(right: 20, bottom: 24, child: _fab(books.isEmpty ? '첫 책 만들기' : '새 책')),
            if (_menu != null) ..._overlay(),
          ]),
        ),
      ]),
    );
  }

  /// 선물 받기 (r48 r2a/r2b): the quiet button at the left foot of the shelf.
  Widget _giftIn() => Semantics(
        button: true,
        label: '선물 받기',
        child: GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTap: widget.onGiftIn,
          child: Container(
            height: 50,
            padding: const EdgeInsets.symmetric(horizontal: 20),
            decoration: BoxDecoration(color: C.card, borderRadius: BorderRadius.circular(25), border: Border.all(color: C.dash, width: 1.2)),
            child: Row(mainAxisSize: MainAxisSize.min, children: [
              const Icon(Icons.card_giftcard_outlined, size: 20, color: C.ink),
              const SizedBox(width: 8),
              Text('선물 받기', style: ui(14.5, w: FontWeight.w700)),
            ]),
          ),
        ),
      );

  Widget _body(ShelfView v, List<ShelfBook> ordered) => switch (v) {
        _ when widget.books.isEmpty => switch (v) { ShelfView.year => _emptyTimeline(), ShelfView.one => _emptyOne(), _ => _empty() },
        ShelfView.display => _display(),
        ShelfView.year => _year(),
        ShelfView.one => _OneView(
            key: ValueKey(ordered.map((b) => b.id).join('|')), // a new list starts again at [_page]
            books: ordered,
            initial: _page,
            onPage: (i) => setState(() {
              _page = i;
              _front = ordered[i].id;
            }),
            book: (b, w, h) => _book(b, w: w, h: h),
          ),
      };

  /// The incoming child rises in from below, the outgoing one leaves upwards (mockup: the view lifts 6px and fades;
  /// the mode glyph rolls up to the next one). [dy] is in child heights.
  static Widget _roll(Widget child, Animation<double> a, Key current, double dy) {
    final incoming = child.key == current;
    return FadeTransition(
      opacity: a,
      child: SlideTransition(
        position: Tween(begin: Offset(0, incoming ? dy : -dy), end: Offset.zero).animate(a),
        child: child,
      ),
    );
  }

  // operator 11-28: only the current view's icon, no words, no dots; a tap moves to the next view
  Widget _mode() {
    final v = widget.view;
    return Semantics(
      button: true,
      label: '보기: ${v.label}. 누르면 ${v.next.label}',
      excludeSemantics: true,
      child: GestureDetector(
        key: const ValueKey('shelf-mode'),
        behavior: HitTestBehavior.opaque,
        onTap: () => widget.onViewChanged(v.next),
        child: SizedBox(
          width: 44,
          height: 44,
          child: Center(
            child: Container(
              width: 36,
              height: 36,
              alignment: Alignment.center,
              decoration: const BoxDecoration(
                color: Color(0xC7FFFFFF),
                shape: BoxShape.circle,
                boxShadow: [
                  BoxShadow(color: Color(0x1A2B2621), spreadRadius: 1),
                  BoxShadow(color: Color(0x2E281A0C), blurRadius: 6, spreadRadius: -2, offset: Offset(0, 2)),
                ],
              ),
              child: ClipRect(
                child: SizedBox(
                  width: 18,
                  height: 18,
                  child: AnimatedSwitcher(
                    duration: const Duration(milliseconds: 340),
                    switchInCurve: _ease,
                    switchOutCurve: _ease,
                    transitionBuilder: (child, a) => _roll(child, a, ValueKey(v), 1.1),
                    child: CustomPaint(key: ValueKey(v), size: const Size(18, 18), painter: _ModeIcon(v)),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }

  Widget _fab(String label) {
    final off = widget.newBlocked;
    final button = GestureDetector(
        onTap: off ? null : widget.onNew,
        child: Container(
          height: 54,
          padding: const EdgeInsets.fromLTRB(18, 0, 22, 0),
          decoration: BoxDecoration(
            color: off ? C.ink.withValues(alpha: .35) : C.ink,
            borderRadius: BorderRadius.circular(27),
            boxShadow: const [BoxShadow(color: Color(0x5928190A), blurRadius: 24, spreadRadius: -10, offset: Offset(0, 12))],
          ),
          child: Row(mainAxisSize: MainAxisSize.min, children: [
            Text('+', style: ui(22, color: C.paper, h: 1)),
            const SizedBox(width: 7),
            Text(label, style: ui(15, w: FontWeight.w700, color: C.paper).copyWith(letterSpacing: -.2)),
          ]),
        ),
      );
    if (!off) return button;
    return Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.end, children: [
      button,
      const SizedBox(height: 6),
      Text('서비스 점검 중입니다', key: const ValueKey('cap-notice'), style: ui(12, w: FontWeight.w600, color: C.ink2)),
    ]);
  }

  String _short(DateTime d) {
    final now = widget.now ?? DateTime.now();
    final md = '${two(d.month)}.${two(d.day)}';
    return d.year == now.year ? md : '${two(d.year % 100)}.$md';
  }

  Widget _book(ShelfBook b, {double w = 112, double h = 150}) => Builder(
        builder: (ctx) => GestureDetector(
          onTap: () => widget.onOpen(b),
          onLongPress: () => _longPress(b, ctx),
          child: _Edged(b, child: _Cover(b, w: w, h: h)),
        ),
      );

  // ----- 진열 -----
  /// The book's width in a niche (mockups/r32-niche: 130 on a 412 screen, two to a row, 38 apart).
  static double _nicheBook(double width) => math.max(0.0, math.min(140.0, (width - 152) / 2)).roundToDouble();

  /// One niche per row of two (mockups/r32-niche B, palette 1 warm plaster, operator 11-29): an arched recess cut into
  /// the wall, lit from behind its top lip, books standing straight on a stone floor, a stone sill below, then the
  /// date · pages under each book.
  Widget _niche(double w, List<Widget?> cells, List<String?> caps) {
    final h = (w * 4 / 3).roundToDouble();
    const r = BorderRadius.vertical(top: Radius.circular(40), bottom: Radius.circular(3));
    Widget row(List<Widget?> xs) => Row(mainAxisAlignment: MainAxisAlignment.center, crossAxisAlignment: CrossAxisAlignment.end, children: [
          for (final (j, x) in xs.indexed) ...[
            if (j > 0) const SizedBox(width: 38),
            SizedBox(width: w, child: x),
          ],
        ]);
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Container(
        margin: const EdgeInsets.fromLTRB(18, 22, 18, 0),
        decoration: const BoxDecoration(
          borderRadius: r,
          gradient: LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, colors: [_n1, _n2]),
          boxShadow: [BoxShadow(color: Color(0x54FFFFFF), spreadRadius: 1)], // the cut edge catching the room light
        ),
        child: ClipRRect(
          borderRadius: r,
          child: Stack(children: [
            const Positioned.fill(child: IgnorePointer(child: CustomPaint(painter: _NicheLight()))),
            const Positioned(left: 0, right: 0, bottom: 0, height: 20, child: IgnorePointer(child: CustomPaint(painter: _Floor()))),
            Padding(
              padding: const EdgeInsets.only(top: 46, bottom: 10),
              child: row([
                for (final x in cells)
                  x == null
                      ? null
                      : Stack(clipBehavior: Clip.none, children: [
                          Positioned(
                            left: -w * .03,
                            right: -w * .05,
                            bottom: -4,
                            height: 8,
                            child: const IgnorePointer(child: CustomPaint(painter: _Contact())),
                          ),
                          SizedBox(height: h, child: x),
                        ]),
              ]),
            ),
          ]),
        ),
      ),
      Container(
        height: 10,
        margin: const EdgeInsets.symmetric(horizontal: 29),
        decoration: const BoxDecoration(
          borderRadius: BorderRadius.vertical(bottom: Radius.circular(2)),
          gradient: LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, colors: [_st1, _st2, _st3], stops: [0, .55, 1]),
          boxShadow: [
            BoxShadow(color: Color(0x59341E0C), offset: Offset(0, 1)),
            // a spread below -h/2 inverts the rect and paints a solid block, so the soft shadows stay shallow
            BoxShadow(color: Color(0x66341E0C), blurRadius: 10, spreadRadius: -4, offset: Offset(0, 7)),
            BoxShadow(color: Color(0x4D341E0C), blurRadius: 22, spreadRadius: -4, offset: Offset(0, 16)),
          ],
        ),
        alignment: Alignment.topCenter,
        child: const ColoredBox(color: Color(0x99FFFFFF), child: SizedBox(height: .75, width: double.infinity)), // lit front edge
      ),
      const SizedBox(height: 20),
      row([
        for (final c in caps)
          c == null ? null : Text(c, textAlign: TextAlign.center, maxLines: 2, overflow: TextOverflow.ellipsis, style: nm(12.5, color: _cap, ls: .25)),
      ]),
    ]);
  }

  Widget _display() => LayoutBuilder(builder: (context, c) {
        final w = _nicheBook(c.maxWidth), h = (w * 4 / 3).roundToDouble();
        final b = widget.books;
        return ListView(padding: const EdgeInsets.only(bottom: 130), children: [
          for (var i = 0; i < b.length; i += 2)
            _niche(
              w,
              [for (var j = i; j < i + 2; j++) j < b.length ? _book(b[j], w: w, h: h) : null],
              // date · pages only: the title is on the cover, the rendered first page (operator 11-29)
              [for (var j = i; j < i + 2; j++) j >= b.length ? null : b[j].busy ?? '${_short(b[j].start)} · ${b[j].pages}쪽${b[j].gifted ? '\n${giftShelfLine(b[j].giftFrom)}' : ''}'],
            ),
        ]);
      });

  /// The dashed place of the first book; a tap starts it.
  Widget _placeholder(double w, double h, {double fs = 13}) => Semantics(
        button: true,
        label: '첫 책 만들기',
        child: GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTap: widget.onNew,
          child: SizedBox(
            width: w,
            height: h,
            child: CustomPaint(
              painter: _Dashed(),
              child: Center(
                child: Text('첫 책이\n여기 놓여요', textAlign: TextAlign.center, style: ui(fs, color: C.ink.withValues(alpha: .8), h: 1.5)),
              ),
            ),
          ),
        ),
      );

  static Widget _hint({TextAlign align = TextAlign.start}) =>
      Text(freeBooks > 0 ? '최근 여행을 먼저 찾아 보여 드려요.\n날짜를 직접 골라도 돼요.\n처음 $freeBooks권은 무료예요.' : '최근 여행을 먼저 찾아 보여 드려요.\n날짜를 직접 골라도 돼요.', textAlign: align, style: ui(13.5, color: C.body, h: 1.6));

  Widget _empty() => LayoutBuilder(builder: (context, c) {
        final w = _nicheBook(c.maxWidth);
        return ListView(padding: const EdgeInsets.only(bottom: 130), children: [
          _niche(w, [_placeholder(w, (w * 4 / 3).roundToDouble()), null], const []),
          Padding(padding: const EdgeInsets.fromLTRB(30, 26, 30, 0), child: _hint()),
        ]);
      });

  /// 한 권씩 with no books: the front book's place, dashed, where the first cover will stand.
  Widget _emptyOne() => LayoutBuilder(builder: (context, c) {
        final w = math.min(210.0, (c.maxWidth * .54).roundToDouble()), h = (w * 4 / 3).roundToDouble();
        return ListView(padding: const EdgeInsets.only(top: 30, bottom: 130), children: [
          Center(child: _placeholder(w, h, fs: 15)),
          const SizedBox(height: 40),
          Center(child: _hint(align: TextAlign.center)),
        ]);
      });

  // ----- 연도 -----
  Widget _yearHead(int year, String sub, {Color color = C.ink}) => Container(
        padding: const EdgeInsets.fromLTRB(22, 20, 22, 12),
        decoration: const BoxDecoration(
          gradient: LinearGradient(
            begin: Alignment.topCenter,
            end: Alignment.bottomCenter,
            colors: [C.paper, C.paper, Color(0x00F4EFE7)],
            stops: [0, .78, 1],
          ),
        ),
        child: Row(crossAxisAlignment: CrossAxisAlignment.baseline, textBaseline: TextBaseline.alphabetic, children: [
          Expanded(child: Text('$year', style: nm(46, w: FontWeight.w300, h: 1, ls: -2.4, color: color))),
          Text(sub, style: nm(12.5, color: C.ink2)),
        ]),
      );

  /// The line down the left with a dot per trip; [children] sit 26px right of it.
  Widget _line(List<Widget> children) => Padding(
        padding: const EdgeInsets.symmetric(horizontal: 22),
        child: Stack(children: [
          Positioned(left: 4, top: 0, bottom: 0, width: 1, child: Container(color: C.line)),
          Padding(padding: const EdgeInsets.fromLTRB(26, 6, 0, 8), child: Column(children: children)),
        ]),
      );

  Widget _dot({bool hollow = false}) => Container(
        width: 9,
        height: 9,
        decoration: BoxDecoration(
          color: hollow ? C.paper : C.ink,
          shape: BoxShape.circle,
          border: hollow
              ? Border.all(color: C.ink2, width: 1.2)
              : Border.all(color: C.paper, width: 3, strokeAlign: BorderSide.strokeAlignOutside),
        ),
      );

  /// The empty 연도: this year's heading and a dashed place on the line where the first trip will sit.
  Widget _emptyTimeline() => ListView(padding: const EdgeInsets.only(bottom: 130), children: [
        _yearHead((widget.now ?? DateTime.now()).year, '0권', color: C.ink2),
        _line([
          Stack(clipBehavior: Clip.none, children: [
            Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
              SizedBox(width: 78, height: 104, child: CustomPaint(painter: _Dashed())),
              const SizedBox(width: 16),
              Expanded(
                child: Padding(
                  padding: const EdgeInsets.only(top: 2),
                  child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    Text('여행 날짜 · 몇 박', style: nm(12.5, color: C.ink2)),
                    const SizedBox(height: 4),
                    Text('첫 여행이 여기 놓여요', style: ui(17, w: FontWeight.w800, color: C.ink2)),
                  ]),
                ),
              ),
            ]),
            Positioned(left: -26, top: 7, child: _dot(hollow: true)),
          ]),
        ]),
        Padding(
          padding: const EdgeInsets.fromLTRB(22, 26, 22, 0),
          child: Text(freeBooks > 0 ? '다녀온 순서대로 해마다 쌓여요.\n처음 $freeBooks권은 무료예요.' : '다녀온 순서대로 해마다 쌓여요.', style: ui(13.5, color: C.body, h: 1.6)),
        ),
      ]);

  /// Each year's number sticks to the top while its trips scroll under it, then the next year pushes it away.
  Widget _year() => CustomScrollView(slivers: [
        for (final (year, books) in groupByYear(widget.books))
          SliverMainAxisGroup(slivers: [
            PinnedHeaderSliver(
              child: Builder(builder: (_) {
                final t = yearTotals([for (final b in books) if (b.id != pickingId) b]);
                return _yearHead(year, '${t.books}권 · ${t.places}곳 · ${t.days}일');
              }),
            ),
            SliverToBoxAdapter(child: _line([for (final b in books) _trip(b)])),
          ]),
        const SliverToBoxAdapter(child: SizedBox(height: 130)),
      ]);

  Widget _trip(ShelfBook b) {
    Widget n(int v, String u) => Text.rich(TextSpan(children: [
          TextSpan(text: '$v', style: nm(12.5, w: FontWeight.w700)),
          TextSpan(text: u),
        ]), style: nm(12.5, color: C.ink2));
    // the whole row opens the book (operator 11-27: tapping the title did nothing); long press = the book menu
    return Builder(
      builder: (ctx) => GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: () => widget.onOpen(b),
        onLongPress: () => _longPress(b, ctx),
        child: Padding(
          padding: const EdgeInsets.only(bottom: 22),
          child: Stack(clipBehavior: Clip.none, children: [
            Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
              _book(b, w: 78, h: 104),
              const SizedBox(width: 16),
              Expanded(
                child: SizedBox(
                  height: 104,
                  child: Padding(
                    padding: const EdgeInsets.symmetric(vertical: 2),
                    child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                      Text(_dates(b), style: nm(12.5, color: C.ink2)),
                      if (b.gifted) Text(giftShelfLine(b.giftFrom), style: ui(11.5, w: FontWeight.w600, color: C.oak2)),
                      const SizedBox(height: 4),
                      Text(b.title,
                          style: ui(17, w: FontWeight.w800, h: 1.3).copyWith(letterSpacing: -.4), maxLines: 2, overflow: TextOverflow.ellipsis),
                      const Spacer(),
                      if (b.busy != null) Text(b.busy!, style: ui(12.5, w: FontWeight.w700)) else Row(children: [
                        n(b.places, '곳'),
                        const SizedBox(width: 12),
                        n(b.photos, '장'),
                        if (b.km != null) ...[const SizedBox(width: 12), n(b.km!, 'km')],
                      ]),
                    ]),
                  ),
                ),
              ),
            ]),
            Positioned(left: -26, top: 7, child: _dot()),
          ]),
        ),
      ),
    );
  }

  // ----- long-press menu -----
  List<Widget> _overlay() {
    final (b, r) = _menu!;
    final size = (_stackKey.currentContext!.findRenderObject() as RenderBox).size;
    final small = r.width < 100; // timeline cover
    final left = math.min(r.left + (small ? 60 : 88), size.width - 168 - 12).clamp(12.0, size.width);
    final top = math.min(r.top + (small ? 30 : 70), size.height - 300).clamp(0.0, size.height);
    Widget row(IconData ic, String t, VoidCallback f) => GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTap: f,
          child: SizedBox(
            height: 42,
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 10),
              child: Row(children: [Icon(ic, size: 18, color: C.ink), const SizedBox(width: 10), Text(t, style: ui(13.5, w: FontWeight.w600))]),
            ),
          ),
        );
    void act(ValueChanged<ShelfBook> f) {
      _close();
      f(b);
    }

    Widget pill(String t, bool go, VoidCallback f) => Expanded(
          child: GestureDetector(
            onTap: f,
            child: Container(
              height: 34,
              alignment: Alignment.center,
              decoration: BoxDecoration(
                color: go ? C.ink : null,
                borderRadius: BorderRadius.circular(17),
                border: go ? null : Border.all(color: C.ink, width: 1.5),
              ),
              child: Text(t, style: ui(12.5, w: FontWeight.w600, color: go ? C.paper : C.ink)),
            ),
          ),
        );

    return [
      Positioned.fill(child: GestureDetector(onTap: _close, child: Container(color: const Color(0x6B1E160E)))),
      Positioned.fromRect(
        rect: r,
        child: IgnorePointer(
          child: Transform.translate(
            offset: const Offset(0, -6),
            child: Transform.scale(scale: 1.04, child: _Edged(b, child: _Cover(b, w: r.width, h: r.height, lifted: true))),
          ),
        ),
      ),
      Positioned(
        left: left,
        top: top,
        width: 168,
        child: Container(
          padding: const EdgeInsets.all(6),
          decoration: BoxDecoration(
            color: C.paper,
            borderRadius: BorderRadius.circular(16),
            boxShadow: const [BoxShadow(color: Color(0x5928190A), blurRadius: 30, offset: Offset(0, 12))],
          ),
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            row(Icons.menu_book_outlined, '펼치기', () => act(widget.onOpen)),
            row(Icons.ios_share, '내보내기', () => act(widget.onExport)),
            row(Icons.edit_outlined, '이름 바꾸기', () => act(widget.onRename)),
            if (!_confirm)
              row(Icons.delete_outline, '지우기', () => setState(() => _confirm = true))
            else
              Container(
                margin: const EdgeInsets.only(top: 2),
                padding: const EdgeInsets.all(10),
                decoration: BoxDecoration(color: C.warn, borderRadius: BorderRadius.circular(10)),
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text('이 책을 지울까요?', style: ui(13.5, w: FontWeight.w700)),
                  Padding(
                    padding: const EdgeInsets.only(top: 2, bottom: 9),
                    child: Text(kw('책만 지워요. 사진은 폰에 그대로 있어요. 되돌릴 수 없어요.'), style: ui(11, color: C.body, h: 1.4)),
                  ),
                  Row(children: [pill('취소', false, _close), const SizedBox(width: 6), pill('지우기', true, () => act(widget.onDelete))]),
                ]),
              ),
          ]),
        ),
      ),
    ];
  }
}


/// The cover face as a hardcover photobook (mockups/r31-shelf, no tilt): slightly rounded board corners, a hinge
/// groove by the spine, spine-side shade, a faint linen grain, light from above, and layered soft shadows. All
/// lengths scale with the width (u = w / 190), so a 78 px year-list book and a 190 px one read the same.
class _Cover extends StatelessWidget {
  final ShelfBook b;
  final double w, h;
  final bool lifted;
  const _Cover(this.b, {required this.w, required this.h, this.lifted = false});

  static const _sh = Color(0xFF281A0C); // shadow ink (rgb 40,26,12)

  @override
  Widget build(BuildContext context) {
    final u = w / 190;
    final radius = BorderRadius.horizontal(
      left: Radius.circular(math.max(1, 1.5 * u)),
      right: Radius.circular(math.max(1.5, 3.5 * u)),
    );
    final shadows = lifted
        ? const [BoxShadow(color: Color(0x8028190A), blurRadius: 26, offset: Offset(10, 16))]
        : [
                BoxShadow(color: _sh.withValues(alpha: .16), spreadRadius: .5),
                BoxShadow(color: const Color(0xFF231910).withValues(alpha: .42), offset: Offset(.8 * u, 1.2 * u)), // board edge
                BoxShadow(color: _sh.withValues(alpha: .20), blurRadius: 3 * u, offset: Offset(0, 2 * u)),
                BoxShadow(color: _sh.withValues(alpha: .30), blurRadius: 14 * u, spreadRadius: -3 * u, offset: Offset(3 * u, 8 * u)),
                BoxShadow(color: _sh.withValues(alpha: .36), blurRadius: 36 * u, spreadRadius: -14 * u, offset: Offset(8 * u, 22 * u)),
              ];
    return Container(
      width: w,
      height: h,
      decoration: BoxDecoration(color: C.gridBg, borderRadius: radius, boxShadow: shadows),
      child: ClipRRect(
        borderRadius: radius,
        child: Stack(fit: StackFit.expand, children: [
          if (b.cover != null)
            Image(image: sizedImage(context, b.cover!, w, h), fit: BoxFit.cover)
          else
            Padding(
              padding: const EdgeInsets.all(8),
              child: Text(b.title, maxLines: 4, overflow: TextOverflow.ellipsis, style: ui(w > 100 ? 13 : 9, w: FontWeight.w700)),
            ),
          IgnorePointer(child: CustomPaint(painter: _Finish(u))),
          if (b.gifted && w >= 60) Positioned(top: 10 * u, right: 0, child: GiftRibbon(scale: math.max(.55, math.min(1, w / 190)))),
          if (b.busy != null) Positioned(left: 0, right: 0, bottom: 0, child: _Busy(b.busy!, small: w < 100)),
          if (w >= 60)
            IgnorePointer(
              child: Opacity(
                opacity: .30,
                child: Image.asset('assets/ui/linen.png', repeat: ImageRepeat.repeat, scale: 2, fit: BoxFit.none, alignment: Alignment.topLeft),
              ),
            ),
        ]),
      ),
    );
  }
}

/// Light and board marks over the cover image (r31 recipe: hinge groove, spine shade, top light, hairlines).
/// "사진 고르는 중" / "만드는 중" across the foot of a cover still being made, with a small spinner.
class _Busy extends StatelessWidget {
  final String text;
  final bool small;
  const _Busy(this.text, {this.small = false});
  @override
  Widget build(BuildContext context) => Container(
        padding: EdgeInsets.symmetric(horizontal: small ? 4 : 8, vertical: small ? 4 : 7),
        color: C.ink.withValues(alpha: .82),
        child: Row(mainAxisAlignment: MainAxisAlignment.center, children: [
          SizedBox(
            width: small ? 8 : 11,
            height: small ? 8 : 11,
            child: CircularProgressIndicator(strokeWidth: small ? 1.2 : 1.6, color: C.paper),
          ),
          SizedBox(width: small ? 3 : 6),
          Flexible(child: Text(text, maxLines: 1, overflow: TextOverflow.ellipsis, style: ui(small ? 8.5 : 12, w: FontWeight.w700, color: C.paper))),
        ]),
      );
}

class _Finish extends CustomPainter {
  final double u;
  const _Finish(this.u);
  @override
  void paint(Canvas c, Size s) {
    final r = Offset.zero & s;
    const k = Color(0xFF000000), wh = Color(0xFFFFFFFF), ink = Color(0xFF140C06);
    Shader across(List<Color> cs, List<double> st) => LinearGradient(colors: cs, stops: st).createShader(r);
    // hinge groove a few % in from the spine
    c.drawRect(
        r,
        Paint()
          ..shader = across([
            k.withValues(alpha: .20), k.withValues(alpha: .02), wh.withValues(alpha: .12), wh.withValues(alpha: .03),
            k.withValues(alpha: .30), k.withValues(alpha: .12), wh.withValues(alpha: .20), wh.withValues(alpha: 0),
          ], const [0, .012, .026, .038, .046, .053, .061, .085]));
    // spine-side shade and the right edge
    c.drawRect(
        r,
        Paint()
          ..shader = across([ink.withValues(alpha: .12), ink.withValues(alpha: 0), ink.withValues(alpha: 0), ink.withValues(alpha: .14)],
              const [0, .24, .965, 1]));
    // light from above
    c.drawRect(
        r,
        Paint()
          ..shader = LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, colors: [
            wh.withValues(alpha: .12), wh.withValues(alpha: 0), k.withValues(alpha: 0), k.withValues(alpha: .10),
          ], stops: const [0, .3, .7, 1])
              .createShader(r));
    // hairlines: lit top, shaded bottom, lit right edge
    final hair = Paint()..strokeWidth = .75;
    c.drawLine(Offset(0, .4), Offset(s.width, .4), hair..color = wh.withValues(alpha: .55));
    c.drawLine(Offset(0, s.height - .4), Offset(s.width, s.height - .4), hair..color = k.withValues(alpha: .40));
    c.drawLine(Offset(s.width - .4, 0), Offset(s.width - .4, s.height), hair..color = wh.withValues(alpha: .30));
  }

  @override
  bool shouldRepaint(_Finish old) => old.u != u;
}

/// The page block behind the cover's fore-edge, straight (the old skewed strip read as a rhombus): a few px of paper
/// set in from the board, the back board's edge beyond it.
class _Edged extends StatelessWidget {
  final ShelfBook b;
  final _Cover child;
  const _Edged(this.b, {required this.child});
  @override
  Widget build(BuildContext context) {
    final u = child.w / 190;
    final t = math.max(2.0, 5 * u), inset = math.max(1.5, 4 * u), board = math.max(1.0, 1.4 * u);
    return Stack(clipBehavior: Clip.none, children: [
      Positioned(
        right: -(t - 3) - board,
        top: 1,
        bottom: 1,
        width: board + 3,
        child: DecoratedBox(
          decoration: BoxDecoration(
            color: const Color(0x9E3E3228),
            borderRadius: BorderRadius.horizontal(right: Radius.circular(math.max(1.0, 2 * u))),
          ),
        ),
      ),
      Positioned(right: -(t - 3), top: inset, bottom: inset, width: t, child: const CustomPaint(painter: _Pages())),
      child,
    ]);
  }
}

class _Pages extends CustomPainter {
  const _Pages();
  @override
  void paint(Canvas c, Size s) {
    final r = Offset.zero & s;
    c.drawRect(r, Paint()..color = const Color(0xFFF6F1E7));
    final p = Paint()..color = const Color(0xFFCFC5B2);
    for (var x = .75; x < s.width; x += 1.5) {
      c.drawRect(Rect.fromLTWH(x, 0, .75, s.height), p);
    }
    // shade where the paper meets the cover, top light, bottom shade, overall dimming
    c.drawRect(r, Paint()..shader = const LinearGradient(colors: [Color(0x61281A0C), Color(0x00281A0C)], stops: [0, .8]).createShader(r));
    c.drawRect(
        r,
        Paint()
          ..shader = const LinearGradient(
              begin: Alignment.topCenter,
              end: Alignment.bottomCenter,
              colors: [Color(0x80FFFFFF), Color(0x00FFFFFF), Color(0x00281A0C), Color(0x29281A0C)],
              stops: [0, .18, .8, 1]).createShader(r));
    c.drawRect(r, Paint()..color = const Color(0x14281A0C));
  }

  @override
  bool shouldRepaint(_Pages old) => false;
}

/// "08.02 – 08.05 · 3박 4일", or "10.19 · 당일".
String _dates(ShelfBook b) {
  String md(DateTime d) => '${two(d.month)}.${two(d.day)}';
  final d = b.days;
  return d == 1 ? '${md(b.start)} · 당일' : '${md(b.start)} – ${md(b.end)} · ${d - 1}박 $d일';
}

/// 한 권씩: one big book in front; a sideways swipe brings the next, the neighbours tilt back and recede.
class _OneView extends StatefulWidget {
  final List<ShelfBook> books; // newest first
  final int initial;
  final ValueChanged<int> onPage;
  final Widget Function(ShelfBook b, double w, double h) book; // the tappable cover (opens, long press = menu)
  const _OneView({super.key, required this.books, required this.initial, required this.onPage, required this.book});
  @override
  State<_OneView> createState() => _OneViewState();
}

class _OneViewState extends State<_OneView> {
  late final _pc = PageController(initialPage: widget.initial, viewportFraction: .6);
  late int _i = widget.initial;

  @override
  void dispose() {
    _pc.dispose();
    super.dispose();
  }

  void _go(int i) => _pc.animateToPage(i, duration: const Duration(milliseconds: 420), curve: _ease);

  @override
  Widget build(BuildContext context) => LayoutBuilder(builder: (context, c) {
        final books = widget.books;
        final w = math.min(210.0, (c.maxWidth * .54).roundToDouble()), h = (w * 4 / 3).roundToDouble();
        final b = books[_i];
        const ink2 = Color(0xFF48423A);
        return SingleChildScrollView(
          padding: const EdgeInsets.only(bottom: 110),
          child: Column(children: [
            SizedBox(
              height: h + 70,
              child: PageView.builder(
                controller: _pc,
                itemCount: books.length,
                onPageChanged: (i) {
                  setState(() => _i = i);
                  widget.onPage(i);
                },
                itemBuilder: (context, i) => AnimatedBuilder(
                  animation: _pc,
                  builder: (context, child) {
                    final p = _pc.position.hasContentDimensions ? _pc.page ?? _i.toDouble() : _i.toDouble();
                    final d = i - p, a = math.min(1.4, d.abs());
                    return Opacity(
                      opacity: 1 - .3 * a,
                      child: Transform(
                        alignment: Alignment.center,
                        transform: Matrix4.identity()
                          ..setEntry(3, 2, 1 / 900)
                          ..rotateY(-d * 24 * math.pi / 180),
                        child: Transform.scale(scale: 1 - .16 * a, child: child),
                      ),
                    );
                  },
                  child: Padding(
                    padding: const EdgeInsets.only(top: 30, bottom: 40),
                    child: Align(
                      alignment: Alignment.topCenter,
                      // the front book opens; a neighbour comes to the front first
                      child: i == _i
                          ? widget.book(books[i], w, h)
                          : GestureDetector(onTap: () => _go(i), child: AbsorbPointer(child: widget.book(books[i], w, h))),
                    ),
                  ),
                ),
              ),
            ),
            AnimatedSwitcher(
              duration: const Duration(milliseconds: 220),
              child: Padding(
                key: ValueKey(b.id),
                padding: const EdgeInsets.symmetric(horizontal: 24),
                child: Column(children: [
                  Text('${b.start.year}', style: nm(12.5, w: FontWeight.w600, color: ink2, ls: .75)),
                  const SizedBox(height: 4),
                  Text(b.title,
                      textAlign: TextAlign.center,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: ui(28, w: FontWeight.w800, h: 1.2).copyWith(letterSpacing: -.9)),
                  const SizedBox(height: 6),
                  Text(_dates(b), style: nm(13.5, color: ink2)),
                  const SizedBox(height: 18),
                  Row(mainAxisAlignment: MainAxisAlignment.center, children: [
                    for (final (j, (v, u)) in [(b.pages, '쪽'), (b.photos, '사진'), (b.places, '곳'), if (b.km != null) (b.km!, 'km')].indexed)
                      Container(
                        padding: const EdgeInsets.symmetric(horizontal: 16),
                        decoration: j == 0 ? null : const BoxDecoration(border: Border(left: BorderSide(color: Color(0x242B2621)))),
                        child: Column(children: [
                          Text('$v', style: nm(20, w: FontWeight.w600, ls: -.5)),
                          Text(u, style: ui(12, color: ink2)),
                        ]),
                      ),
                  ]),
                ]),
              ),
            ),
            const SizedBox(height: 30),
            _index(c.maxWidth),
          ]),
        );
      });

  /// Mini covers to jump straight to a book; a small gap where the year changes.
  Widget _index(double width) {
    final books = widget.books;
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      padding: const EdgeInsets.symmetric(horizontal: 16),
      child: ConstrainedBox(
        constraints: BoxConstraints(minWidth: width - 32),
        child: SizedBox(
          height: 50,
          child: Row(mainAxisAlignment: MainAxisAlignment.center, crossAxisAlignment: CrossAxisAlignment.end, children: [
            for (final (i, x) in books.indexed) ...[
              if (i > 0) SizedBox(width: books[i - 1].start.year != x.start.year ? 16 : 7),
              Semantics(
                button: true,
                label: x.title,
                child: GestureDetector(
                  onTap: () => _go(i),
                  child: AnimatedSlide(
                    offset: Offset(0, i == _i ? -8 / 33 : 0),
                    duration: const Duration(milliseconds: 250),
                    curve: _ease,
                    child: AnimatedScale(
                      scale: i == _i ? 1.14 : 1,
                      duration: const Duration(milliseconds: 250),
                      curve: _ease,
                      child: AnimatedOpacity(
                        opacity: i == _i ? 1 : .5,
                        duration: const Duration(milliseconds: 250),
                        child: Container(
                          width: 25,
                          height: 33,
                          clipBehavior: Clip.antiAlias,
                          decoration: const BoxDecoration(
                            color: C.gridBg,
                            borderRadius: BorderRadius.horizontal(left: Radius.circular(2), right: Radius.circular(3)),
                            boxShadow: [BoxShadow(color: Color(0x80281A0C), blurRadius: 6, spreadRadius: -3, offset: Offset(0, 3))],
                          ),
                          child: x.cover == null ? null : Image(image: sizedImage(context, x.cover!, 25, 33), fit: BoxFit.cover),
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ],
          ]),
        ),
      ),
    );
  }
}

/// 한 권씩 background: the front book's cover, blurred into a faint wash that fades to paper at the bottom.
class _Glow extends StatelessWidget {
  final ShelfBook b;
  const _Glow(this.b, {super.key});
  @override
  Widget build(BuildContext context) => Stack(fit: StackFit.expand, children: [
        ClipRect(
          child: AnimatedSwitcher(
            duration: const Duration(milliseconds: 450),
            child: b.cover == null
                ? const SizedBox.expand()
                : Opacity(
                    key: ValueKey(b.id),
                    opacity: .75,
                    child: Transform.scale(
                      scale: 1.4,
                      child: ImageFiltered(
                        imageFilter: ImageFilter.blur(sigmaX: 44, sigmaY: 44, tileMode: TileMode.decal),
                        child: Image(image: sizedImage(context, b.cover!, 48, 48), fit: BoxFit.cover, width: double.infinity, height: double.infinity),
                      ),
                    ),
                  ),
          ),
        ),
        const DecoratedBox(
          decoration: BoxDecoration(
            gradient: LinearGradient(
              begin: Alignment.topCenter,
              end: Alignment.bottomCenter,
              colors: [Color(0x4DF4EFE7), Color(0x8CF4EFE7), Color(0xF0F4EFE7)],
              stops: [0, .45, .74],
            ),
          ),
        ),
      ]);
}

/// The mode button's glyph, drawn from the mockup's 16x16 SVGs (ico.shelf / ico.year / ico.one).
class _ModeIcon extends CustomPainter {
  final ShelfView v;
  const _ModeIcon(this.v);
  @override
  void paint(Canvas c, Size s) {
    c.scale(s.width / 16);
    final p = Paint()
      ..color = C.ink
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1.5
      ..strokeCap = StrokeCap.round
      ..strokeJoin = StrokeJoin.round;
    final fill = Paint()..color = C.ink;
    switch (v) {
      case ShelfView.display:
        c.drawRRect(RRect.fromLTRBR(2.5, 3, 7, 11, const Radius.circular(.6)), p);
        c.drawRRect(RRect.fromLTRBR(9, 3, 13.5, 11, const Radius.circular(.6)), p);
        c.drawLine(const Offset(1, 13.5), const Offset(15, 13.5), p);
      case ShelfView.year:
        c.drawLine(const Offset(3.5, 2), const Offset(3.5, 14), p);
        c.drawCircle(const Offset(3.5, 4.5), 1.4, fill);
        c.drawCircle(const Offset(3.5, 11), 1.4, fill);
        c.drawLine(const Offset(7, 4.5), const Offset(14, 4.5), p);
        c.drawLine(const Offset(7, 11), const Offset(12, 11), p);
      case ShelfView.one:
        c.drawRRect(RRect.fromLTRBR(4.5, 1.8, 11.5, 11.8, const Radius.circular(.8)), p);
        c.drawLine(const Offset(2, 14.2), const Offset(14, 14.2), p);
    }
  }

  @override
  bool shouldRepaint(_ModeIcon old) => old.v != v;
}

// 진열 niche, palette 1 warm plaster (mockups/r32-niche .p1)
const _n1 = Color(0xFFDDD0BB), _n2 = Color(0xFFBCAB90); // niche interior, top and floor
const _st1 = Color(0xFFF3ECDF), _st2 = Color(0xFFDDD1BD), _st3 = Color(0xFFC0B198); // stone
const _cap = Color(0xFF6A6053);
const _nsh = Color(0xFF341E0C); // shadow tint (52,30,12)

Shader _down(Rect r, List<Color> cs, List<double> st) =>
    LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, colors: cs, stops: st).createShader(r);

/// Inside the niche: a warm light from a strip hidden behind the top lip, the lip's shadow over it, the side walls
/// in shade, and the floor end a little darker (CSS inset shadows drawn as gradients).
class _NicheLight extends CustomPainter {
  const _NicheLight();
  @override
  void paint(Canvas c, Size s) {
    final r = Offset.zero & s;
    c.drawRect(r, Paint()..shader = _down(r, [_nsh.withValues(alpha: 0), _nsh.withValues(alpha: .20)], const [.38, 1]));
    // the glow: an ellipse 70% wide, 62% tall, centred 4% down
    const glow = Color(0xFFFFF0D4);
    c.save();
    c.translate(s.width / 2, s.height * .04);
    c.scale(1, (s.height * .62) / (s.width * .70));
    final g = Rect.fromCircle(center: Offset.zero, radius: s.width * .70);
    c.drawRect(
        g,
        Paint()
          ..shader = RadialGradient(colors: [glow.withValues(alpha: .9), glow.withValues(alpha: .45), glow.withValues(alpha: 0)], stops: const [0, .42, 1])
              .createShader(g));
    c.restore();
    // top lip
    final top = Rect.fromLTWH(0, 0, s.width, 26);
    c.drawRect(top, Paint()..shader = _down(top, [_nsh.withValues(alpha: .62), _nsh.withValues(alpha: .24), _nsh.withValues(alpha: 0)], const [0, .3, 1]));
    c.drawRect(Rect.fromLTWH(0, 0, s.width, 2), Paint()..color = _nsh.withValues(alpha: .40));
    // side walls
    Shader across(Rect r, double a, bool left) => LinearGradient(
          begin: left ? Alignment.centerLeft : Alignment.centerRight,
          end: left ? Alignment.centerRight : Alignment.centerLeft,
          colors: [_nsh.withValues(alpha: a), _nsh.withValues(alpha: a * .35), _nsh.withValues(alpha: 0)],
          stops: const [0, .22, 1],
        ).createShader(r);
    final l = Rect.fromLTWH(0, 0, 20, s.height), rt = Rect.fromLTWH(s.width - 20, 0, 20, s.height);
    c.drawRect(l, Paint()..shader = across(l, .40, true));
    c.drawRect(rt, Paint()..shader = across(rt, .32, false));
  }

  @override
  bool shouldRepaint(_NicheLight old) => false;
}

/// The niche's stone floor: lit at the front, shaded where it meets the back wall and the sides.
class _Floor extends CustomPainter {
  const _Floor();
  @override
  void paint(Canvas c, Size s) {
    final r = Offset.zero & s;
    c.drawRect(r, Paint()..shader = _down(r, const [_st3, _st2, _st1], const [0, .35, 1]));
    c.drawRect(Rect.fromLTWH(0, 0, s.width, 1.5), Paint()..color = _nsh.withValues(alpha: .30));
    for (final left in [true, false]) {
      final e = left ? Rect.fromLTWH(0, 0, 16, s.height) : Rect.fromLTWH(s.width - 16, 0, 16, s.height);
      c.drawRect(
          e,
          Paint()
            ..shader = LinearGradient(
              begin: left ? Alignment.centerLeft : Alignment.centerRight,
              end: left ? Alignment.centerRight : Alignment.centerLeft,
              colors: [_nsh.withValues(alpha: left ? .34 : .28), _nsh.withValues(alpha: 0)],
            ).createShader(e));
    }
  }

  @override
  bool shouldRepaint(_Floor old) => false;
}

/// Where the book stands on the floor: a thin dark soft line.
class _Contact extends CustomPainter {
  const _Contact();
  @override
  void paint(Canvas c, Size s) => c.drawOval(
        Offset.zero & s,
        Paint()
          ..color = _nsh.withValues(alpha: .55)
          ..maskFilter = const MaskFilter.blur(BlurStyle.normal, 3),
      );

  @override
  bool shouldRepaint(_Contact old) => false;
}

class _Dashed extends CustomPainter {
  @override
  void paint(Canvas c, Size s) {
    final p = Paint()
      ..color = C.dash
      ..strokeWidth = 1.5;
    void line(Offset a, Offset b) {
      final len = (b - a).distance;
      final dir = (b - a) / len;
      for (var t = 0.0; t < len; t += 7) {
        c.drawLine(a + dir * t, a + dir * math.min(t + 4, len), p);
      }
    }

    line(Offset.zero, Offset(s.width, 0));
    line(Offset(s.width, 0), Offset(s.width, s.height));
    line(Offset(s.width, s.height), Offset(0, s.height));
    line(Offset(0, s.height), Offset.zero);
  }

  @override
  bool shouldRepaint(_Dashed old) => false;
}
