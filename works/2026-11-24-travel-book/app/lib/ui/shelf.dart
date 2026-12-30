// D2 shelf home (mockups/r57-warm home B + r58-shape 1, picked 12-26; views from r24-home): three views of the same books -- 진열 (face-out, two per shelf),
// 연도 (years on one line), 한 권씩 (one book on a stage) -- the empty shelf, and the long-press menu with an inline
// delete confirm.
import 'dart:math' as math;
import 'dart:ui' show ImageFilter;

import 'package:material_ui/material_ui.dart';

import '../core/library.dart';
import 'gift_arrival.dart';
import 'price_sheet.dart' show priceHint;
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

// the warm room (r57 B): cream wall, cocoa ink
const _ink = Color(0xFF3B281C), _ink2 = Color(0xFF6E5443), _cocoa = Color(0xFF523626), _cream = Color(0xFFFFF4E2);
const _paper = Color(0xFFF8F0E3); // 연도: the plain wall

const _counts = ['', '한', '두', '세', '네', '다섯', '여섯', '일곱', '여덟', '아홉', '열'];

/// "네 권", "12권".
String _volumes(int n) => n > 0 && n < _counts.length ? '${_counts[n]} 권' : '$n권';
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
    final ink2 = view == ShelfView.one && books.isNotEmpty ? const Color(0xFF4F3B2D) : _ink2; // darker on the tinted glow
    return Scaffold(
      body: Stack(children: [
        // the wall: warm cream, a little deeper towards the floor; 연도 sits on the plain one
        const Positioned.fill(child: ColoredBox(color: _paper)),
        Positioned.fill(
          child: AnimatedOpacity(
            opacity: view == ShelfView.year ? 0 : 1,
            duration: const Duration(milliseconds: 400),
            child: const DecoratedBox(
              decoration: BoxDecoration(
                gradient: LinearGradient(
                    begin: Alignment.topCenter, end: Alignment.bottomCenter, colors: [Color(0xFFF9F1E4), Color(0xFFF3E7D5), Color(0xFFEBDBC4)], stops: [0, .6, 1]),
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
                padding: const EdgeInsets.fromLTRB(26, 10, 12, 0),
                child: Row(children: [
                  Expanded(
                    child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                      Text('내 책장', style: rd(27, w: FontWeight.w700, h: 1.15, ls: -1.1, color: _ink)),
                      const SizedBox(height: 5),
                      Text(books.isEmpty ? '아직 비어 있어요' : real == 0 ? '첫 책을 만드는 중' : '여행 ${_volumes(real)}, 사진 ${fmtInt(photos)}장',
                          style: ui(14, w: FontWeight.w500, color: ink2)),
                    ]),
                  ),
                  Semantics(
                    button: true,
                    label: '설정',
                    child: GestureDetector(
                      behavior: HitTestBehavior.opaque,
                      onTap: widget.onSettings,
                      child: const SizedBox(width: 48, height: 48, child: Icon(Icons.tune_rounded, size: 24, color: _ink)),
                    ),
                  ),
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
            height: 52,
            padding: const EdgeInsets.fromLTRB(18, 0, 20, 0),
            decoration: BoxDecoration(
              color: const Color(0xFFFFFAF0),
              borderRadius: BorderRadius.circular(26),
              boxShadow: const [BoxShadow(color: Color(0x735A3418), blurRadius: 14, spreadRadius: -5, offset: Offset(0, 5))],
            ),
            child: Row(mainAxisSize: MainAxisSize.min, children: [
              const Icon(Icons.card_giftcard_outlined, size: 21, color: _ink),
              const SizedBox(width: 8),
              Text('선물 받기', style: rd(15, w: FontWeight.w700, color: _ink, ls: -.3)),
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
          width: 48,
          height: 48,
          child: Center(
            child: ClipRect(
              child: SizedBox(
                width: 22,
                height: 22,
                child: AnimatedSwitcher(
                  duration: const Duration(milliseconds: 340),
                  switchInCurve: _ease,
                  switchOutCurve: _ease,
                  transitionBuilder: (child, a) => _roll(child, a, ValueKey(v), 1.1),
                  child: CustomPaint(key: ValueKey(v), size: const Size(22, 22), painter: _ModeIcon(v)),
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
            color: off ? _cocoa.withValues(alpha: .35) : _cocoa,
            borderRadius: BorderRadius.circular(27),
            boxShadow: const [BoxShadow(color: Color(0x5928190A), blurRadius: 24, spreadRadius: -10, offset: Offset(0, 12))],
          ),
          child: Row(mainAxisSize: MainAxisSize.min, children: [
            Text('+', style: ui(22, color: _cream, h: 1)),
            const SizedBox(width: 7),
            Text(label, style: rd(15.5, w: FontWeight.w700, color: _cream, ls: -.3)),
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

  /// "5월, 7박 8일"; another year says so: "2025년 12월, 9박 10일".
  String _when(ShelfBook b) {
    final now = widget.now ?? DateTime.now();
    final y = b.start.year == now.year ? '' : '${b.start.year}년 ';
    return '$y${b.start.month}월, ${b.days == 1 ? '당일' : '${b.days - 1}박 ${b.days}일'}';
  }

  Widget _book(ShelfBook b, {double w = 112, double h = 150}) => Builder(
        builder: (ctx) => GestureDetector(
          onTap: () => widget.onOpen(b),
          onLongPress: () => _longPress(b, ctx),
          child: _Edged(b, child: _Cover(b, w: w, h: h)),
        ),
      );

  // ----- 진열 -----
  static const _gap = 28.0; // between the two books of a shelf

  /// The book's width on a shelf: 158 on a 412 screen, two to a row; wider screens stop at 190.
  static double _shelfBook(double width) => ((width - 68 - _gap) / 2).clamp(0.0, 190.0).roundToDouble();

  /// One oak ledge on the wall with two books standing on it, when each trip was under them (r57 B).
  Widget _ledge(double w, List<Widget?> cells, List<Widget?> caps, {bool first = false}) {
    Widget row(List<Widget?> xs, CrossAxisAlignment align) => Row(mainAxisAlignment: MainAxisAlignment.center, crossAxisAlignment: align, children: [
          for (final (j, x) in xs.indexed) ...[
            if (j > 0) const SizedBox(width: _gap),
            SizedBox(width: w, child: x),
          ],
        ]);
    final h = (w * 4 / 3).roundToDouble();
    return Padding(
      padding: EdgeInsets.only(top: first ? 40 : 20),
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        SizedBox(
          height: h + 12, // the books stand 7 px into the 19 px ledge
          child: Stack(clipBehavior: Clip.none, children: [
            const Positioned(left: 14, right: 14, bottom: 0, height: 19, child: IgnorePointer(child: CustomPaint(painter: _Oak()))),
            Positioned(left: 0, right: 0, top: 0, height: h, child: row(cells, CrossAxisAlignment.end)),
          ]),
        ),
        const SizedBox(height: 17),
        row(caps, CrossAxisAlignment.start),
      ]),
    );
  }

  Widget _caption(ShelfBook b) => Padding(
        padding: const EdgeInsets.only(left: 2),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          FittedBox(fit: BoxFit.scaleDown, child: Text(b.busy ?? _when(b), maxLines: 1, style: rd(14, w: FontWeight.w600, h: 1.4, ls: -.3, color: _ink))),
          if (b.gifted) Text(giftShelfLine(b.giftFrom), maxLines: 1, overflow: TextOverflow.ellipsis, style: ui(13, w: FontWeight.w500, h: 1.35, color: _ink2)),
        ]),
      );

  /// The window's light on the wall behind the first ledge; it scrolls away with it.
  Widget _sunlit(Widget child) => Stack(children: [
        const Positioned(left: 0, right: 0, top: 0, child: RepaintBoundary(child: IgnorePointer(child: CustomPaint(size: Size(double.infinity, 290), painter: _Sun())))),
        child,
      ]);

  Widget _display() => LayoutBuilder(builder: (context, c) {
        final w = _shelfBook(c.maxWidth), h = (w * 4 / 3).roundToDouble();
        final b = widget.books;
        Widget at(int i) => _ledge(
              w,
              [for (var j = i; j < i + 2; j++) j < b.length ? _book(b[j], w: w, h: h) : null],
              // when · how long only: the title is on the cover, the rendered first page (operator 11-29)
              [for (var j = i; j < i + 2; j++) j < b.length ? _caption(b[j]) : null],
              first: i == 0,
            );
        return ListView(padding: const EdgeInsets.only(bottom: 130), children: [
          for (var i = 0; i < b.length; i += 2) i == 0 ? _sunlit(at(i)) : at(i),
        ]);
      });

  /// The dashed place of the first book; a tap starts it.
  Widget _placeholder(double w, double h, {double fs = 14}) => Semantics(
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
                child: Text('첫 책이\n여기 놓여요', textAlign: TextAlign.center, style: rd(fs, color: _ink, h: 1.5)),
              ),
            ),
          ),
        ),
      );

  static Widget _hint({TextAlign align = TextAlign.start}) =>
      Text(freeBooks > 0 ? '최근 여행을 먼저 찾아 보여 드려요.\n날짜를 직접 골라도 돼요.\n처음 $freeBooks권은 무료예요.' : '최근 여행을 먼저 찾아 보여 드려요.\n날짜를 직접 골라도 돼요.\n$priceHint', textAlign: align, style: ui(13.5, color: C.body, h: 1.6));

  Widget _empty() => LayoutBuilder(builder: (context, c) {
        final w = _shelfBook(c.maxWidth);
        return ListView(padding: const EdgeInsets.only(bottom: 130), children: [
          _sunlit(_ledge(w, [_placeholder(w, (w * 4 / 3).roundToDouble()), null], const [], first: true)),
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
  Widget _yearHead(int year, String sub, {Color color = _ink}) => Container(
        padding: const EdgeInsets.fromLTRB(22, 20, 22, 12),
        decoration: const BoxDecoration(
          gradient: LinearGradient(
            begin: Alignment.topCenter,
            end: Alignment.bottomCenter,
            colors: [_paper, _paper, Color(0x00F8F0E3)],
            stops: [0, .78, 1],
          ),
        ),
        child: Row(crossAxisAlignment: CrossAxisAlignment.baseline, textBaseline: TextBaseline.alphabetic, children: [
          Expanded(child: Text('$year', style: rd(34, w: FontWeight.w600, h: 1.1, ls: -1.4, color: color))),
          Text(sub, style: nm(12.5, color: C.ink2)),
        ]),
      );

  /// The line down the left with a dot per trip; [children] sit 26px right of it.
  Widget _line(List<Widget> children) => Padding(
        padding: const EdgeInsets.symmetric(horizontal: 22),
        child: Stack(children: [
          Positioned(left: 4, top: 0, bottom: 0, width: 1, child: Container(color: const Color(0xFFCDB99C))),
          Padding(padding: const EdgeInsets.fromLTRB(26, 6, 0, 8), child: Column(children: children)),
        ]),
      );

  Widget _dot({bool hollow = false}) => Container(
        width: 9,
        height: 9,
        decoration: BoxDecoration(
          color: hollow ? _paper : _cocoa,
          shape: BoxShape.circle,
          border: hollow
              ? Border.all(color: C.ink2, width: 1.2)
              : Border.all(color: _paper, width: 3, strokeAlign: BorderSide.strokeAlignOutside),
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
                    Text('첫 여행이 여기 놓여요', style: rd(17, w: FontWeight.w600, color: _ink2)),
                  ]),
                ),
              ),
            ]),
            Positioned(left: -26, top: 7, child: _dot(hollow: true)),
          ]),
        ]),
        Padding(
          padding: const EdgeInsets.fromLTRB(22, 26, 22, 0),
          child: Text(freeBooks > 0 ? '다녀온 순서대로 해마다 쌓여요.\n처음 $freeBooks권은 무료예요.' : '다녀온 순서대로 해마다 쌓여요.\n$priceHint', style: ui(13.5, color: C.body, h: 1.6)),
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
                          style: rd(18, w: FontWeight.w600, h: 1.3, ls: -.5, color: _ink), maxLines: 2, overflow: TextOverflow.ellipsis),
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
                color: go ? _cocoa : null,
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


/// The cover face of a thick hardback (mockups/r58-shape 1, operator 12-26): the cover image untouched, softly rounded
/// fore-edge corners, a gentle press by the spine, a warm shadow. Lengths scale with the width (u = w / 158, the
/// mockup's book), so a 78 px year-list book and a 190 px one read the same.
class _Cover extends StatelessWidget {
  final ShelfBook b;
  final double w, h;
  final bool lifted;
  const _Cover(this.b, {required this.w, required this.h, this.lifted = false});

  @override
  Widget build(BuildContext context) => ClipRRect(
        borderRadius: _corners(w / 158),
        child: SizedBox(
          width: w,
          height: h,
          child: Stack(fit: StackFit.expand, children: [
            const ColoredBox(color: C.gridBg),
            if (b.cover != null)
              Image(image: sizedImage(context, b.cover!, w, h), fit: BoxFit.cover)
            else
              Padding(
                padding: const EdgeInsets.all(8),
                child: Text(b.title, maxLines: 4, overflow: TextOverflow.ellipsis, style: rd(w > 100 ? 14 : 9, w: FontWeight.w600, color: _ink)),
              ),
            IgnorePointer(child: CustomPaint(painter: _Finish(w / 158))),
            if (b.busy != null) Positioned(left: 0, right: 0, bottom: 0, child: _Busy(b.busy!, small: w < 100)),
          ]),
        ),
      );
}

/// Spine corners 3.25, fore-edge corners 7.5 (the roundness the operator set on the slider).
BorderRadius _corners(double u) => BorderRadius.horizontal(left: Radius.circular(3.25 * u), right: Radius.circular(7.5 * u));

/// "사진 고르는 중" / "만드는 중" across the foot of a cover still being made, with a small spinner.
class _Busy extends StatelessWidget {
  final String text;
  final bool small;
  const _Busy(this.text, {this.small = false});
  @override
  Widget build(BuildContext context) => Container(
        padding: EdgeInsets.symmetric(horizontal: small ? 4 : 8, vertical: small ? 4 : 7),
        color: _ink.withValues(alpha: .9),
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

/// Light on the cover: a soft press beside the spine, a lit top edge, the fore-edge and foot turning away.
class _Finish extends CustomPainter {
  final double u;
  const _Finish(this.u);
  @override
  void paint(Canvas c, Size s) {
    final r = Offset.zero & s;
    const dark = Color(0xFF462812), light = Color(0xFFFFFAEE);
    c.drawRect(
        r,
        Paint()
          ..shader = LinearGradient(colors: [
            dark.withValues(alpha: .15), dark.withValues(alpha: 0), dark.withValues(alpha: .20),
            light.withValues(alpha: .20), light.withValues(alpha: 0),
          ], stops: const [0, .03, .05, .064, .08])
              .createShader(r));
    void edge(Rect e, Alignment from, Alignment to, Color col) =>
        c.drawRect(e, Paint()..shader = LinearGradient(begin: from, end: to, colors: [col, col.withValues(alpha: 0)]).createShader(e));
    final t = 2.5 * u;
    edge(Rect.fromLTWH(0, 0, s.width, t), Alignment.topCenter, Alignment.bottomCenter, light.withValues(alpha: .55));
    edge(Rect.fromLTWH(0, s.height - t, s.width, t), Alignment.bottomCenter, Alignment.topCenter, dark.withValues(alpha: .20));
    edge(Rect.fromLTWH(s.width - t, 0, t, s.height), Alignment.centerRight, Alignment.centerLeft, dark.withValues(alpha: .20));
  }

  @override
  bool shouldRepaint(_Finish old) => old.u != u;
}

/// The whole book: the warm shadow, the back board, the thick block of pages, the cover, and a gift's bookmark.
class _Edged extends StatelessWidget {
  final ShelfBook b;
  final _Cover child;
  const _Edged(this.b, {required this.child});
  @override
  Widget build(BuildContext context) {
    final u = child.w / 158;
    return Stack(clipBehavior: Clip.none, children: [
      Positioned(
        left: 3 * u,
        right: -8.5 * u,
        top: 1 * u,
        bottom: -3 * u,
        child: DecoratedBox(
          decoration: BoxDecoration(
            color: const Color(0xFFD0C3AF),
            borderRadius: _corners(u),
            boxShadow: child.lifted
                ? const [BoxShadow(color: Color(0x8028190A), blurRadius: 26, offset: Offset(8, 16))]
                : [BoxShadow(color: const Color(0x6B7A4C28), blurRadius: 18 * u, spreadRadius: -2 * u, offset: Offset(4 * u, 4 * u))],
          ),
        ),
      ),
      Positioned(
        right: -6 * u,
        top: 4 * u,
        bottom: 0,
        width: 30 * u,
        child: ClipRRect(
          borderRadius: BorderRadius.horizontal(right: Radius.circular(6 * u)),
          child: const CustomPaint(painter: _Pages()),
        ),
      ),
      child,
      if (b.gifted && child.w >= 60)
        Positioned(
          right: 14 * u,
          top: -5 * u,
          width: 23 * u,
          height: 35 * u,
          child: Semantics(label: '선물', child: const CustomPaint(painter: _Bookmark())),
        ),
    ]);
  }
}

class _Pages extends CustomPainter {
  const _Pages();
  @override
  void paint(Canvas c, Size s) {
    c.drawRect(Offset.zero & s, Paint()..color = const Color(0xFFFFF9EC));
    final p = Paint()..color = const Color(0xFFE3D2B6);
    for (var x = 1.0; x < s.width; x += 2) {
      c.drawRect(Rect.fromLTWH(x, 0, 1, s.height), p);
    }
  }

  @override
  bool shouldRepaint(_Pages old) => false;
}

/// A gift book's ribbon, hanging over the top edge.
class _Bookmark extends CustomPainter {
  const _Bookmark();
  @override
  void paint(Canvas c, Size s) => c.drawPath(
      Path()
        ..lineTo(s.width, 0)
        ..lineTo(s.width, s.height)
        ..lineTo(s.width / 2, s.height * .8)
        ..lineTo(0, s.height)
        ..close(),
      Paint()..color = const Color(0xFFB0563A));
  @override
  bool shouldRepaint(_Bookmark old) => false;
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
        const ink2 = Color(0xFF4F3B2D);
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
                      style: rd(28, w: FontWeight.w600, h: 1.2, ls: -1, color: _ink)),
                  const SizedBox(height: 6),
                  Text(_dates(b), style: nm(13.5, color: ink2)),
                  const SizedBox(height: 18),
                  Row(mainAxisAlignment: MainAxisAlignment.center, children: [
                    for (final (j, (v, u)) in [(b.pages, '쪽'), (b.photos, '사진'), (b.places, '곳'), if (b.km != null) (b.km!, 'km')].indexed)
                      Container(
                        padding: const EdgeInsets.symmetric(horizontal: 16),
                        decoration: j == 0 ? null : const BoxDecoration(border: Border(left: BorderSide(color: Color(0x242B2621)))),
                        child: Column(children: [
                          Text('$v', style: rd(20, w: FontWeight.w600, ls: -.5, color: _ink)),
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
                            borderRadius: BorderRadius.horizontal(left: Radius.circular(2), right: Radius.circular(4)),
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
              colors: [Color(0x80F9F1E4), Color(0x9EF9F1E4), Color(0xF7F3E7D5)],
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
      ..color = _ink
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1.5
      ..strokeCap = StrokeCap.round
      ..strokeJoin = StrokeJoin.round;
    final fill = Paint()..color = _ink;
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

/// The ledge: a round-ended oak board, lit on top, its shadow on the wall below.
class _Oak extends CustomPainter {
  const _Oak();
  @override
  void paint(Canvas c, Size s) {
    final r = Offset.zero & s;
    c.drawRRect(
        RRect.fromLTRBR(12, s.height - 3, s.width + 6, s.height + 9, const Radius.circular(6)),
        Paint()
          ..color = const Color(0x42704422)
          ..maskFilter = const MaskFilter.blur(BlurStyle.normal, 4));
    c.drawRRect(
        RRect.fromRectAndRadius(r, const Radius.circular(9)),
        Paint()
          ..shader = const LinearGradient(
            begin: Alignment.topCenter,
            end: Alignment.bottomCenter,
            colors: [Color(0xFFDDB385), Color(0xFFD3A676), Color(0xFFEBCBA2), Color(0xFFBE8A5B), Color(0xFFAF7B4F), Color(0xFF9C6A40)],
            stops: [0, .37, .42, .53, .79, 1],
          ).createShader(r));
  }

  @override
  bool shouldRepaint(_Oak old) => false;
}

/// Four panes of window light (the mockup's 412-wide drawing).
class _Sun extends CustomPainter {
  const _Sun();
  static const _panes = [
    [196, 10, 294, 22, 262, 130, 164, 118],
    [303, 23, 401, 35, 369, 143, 271, 131],
    [161, 127, 259, 139, 227, 247, 129, 235],
    [268, 140, 366, 152, 334, 260, 236, 248],
  ];
  @override
  void paint(Canvas c, Size s) {
    final k = s.width / 412;
    final p = Paint()
      ..color = const Color(0xFFFFF8E4)
      ..maskFilter = const MaskFilter.blur(BlurStyle.normal, 2.2);
    for (final a in _panes) {
      c.drawPath(Path()..addPolygon([for (var i = 0; i < 8; i += 2) Offset(a[i] * k, a[i + 1].toDouble())], true), p);
    }
  }

  @override
  bool shouldRepaint(_Sun old) => false;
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
