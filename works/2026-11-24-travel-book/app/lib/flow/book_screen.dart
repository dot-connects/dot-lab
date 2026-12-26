// D5 host: a saved book in the WebView runtime, failure banners with [다시 시도], and the page long-press sheet.
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../book/web_view.dart';
import '../core/book.dart';
import '../core/library.dart' show freeBooks;
import '../core/models.dart';
import '../device/making_channel.dart';
import '../pipeline.dart';
import '../ui/book_view.dart';
import '../ui/failures.dart';
import '../ui/making/swap_sheet.dart';
import '../ui/new_book/draft.dart' show PhotoRef;
import '../ui/tokens.dart';
import '../ui/widgets.dart';
import 'app.dart';
import 'edit_flow.dart';
import 'export_flow.dart';
import 'gift_flow.dart';
import 'refund_flow.dart';

String whenOf(DateTime t) => '${t.month}.${t.day} ${weekdays[t.weekday - 1]} ${two(t.hour)}:${two(t.minute)}';

class BookScreen extends StatefulWidget {
  final App app;
  final Book book;
  final AiState? failed; // the AI did not write this book (off = month limit, failed = offline/error)
  final String? tip;
  final List<NoteInput> notes;
  final bool fresh; // just made: [완료] in the top bar
  const BookScreen({super.key, required this.app, required this.book, this.failed, this.tip, this.notes = const [], this.fresh = false});
  @override
  State<BookScreen> createState() => _BookScreenState();
}

class _BookScreenState extends State<BookScreen> {
  late Book _current = widget.book;
  late AiState? _failed = widget.failed;
  bool _chrome = true, _turned = false; // the reader's bars; hidden once after the first turn
  String? _page; // "3 / 24"
  bool _last = false, _cardOff = false; // the last page is on screen; its card was tapped away
  late String? _tip = widget.tip;
  int _version = 0;
  Book get b => _current;
  App get app => widget.app;

  @override
  void initState() {
    super.initState();
    app.shelfChanged.addListener(_refresh);
    if (app.prefs.refundLimited.remove(widget.book.id)) {
      app.prefs.save();
      WidgetsBinding.instance.addPostFrameCallback((_) { if (mounted) toast(context, '이번 달 환불을 다 썼어요. 환불되지 않았고 책은 그대로 있어요'); });
    }
  }

  Future<void> _refresh() async {
    final latest = await app.store.load(b.id);
    if (mounted && latest != null) setState(() { _current = latest; _version++; });
  }

  Future<void> _retry() async {
    // shared with a job resumed at start-up for this book: one write, not two (each one is a paid AI call)
    Future<AiState> write() => app.writes[b.id] ??= app.pipe.write(b, notes: widget.notes).whenComplete(() => app.writes.remove(b.id));
    final r = await busy(context, write, label: 'AI 편집자가 글을 다시 쓰는 중이에요 · 2~3분 걸려요');
    if (!mounted) return;
    setState(() {
      _failed = r == AiState.ok ? null : r;
      _version++;
    });
  }

  /// [확정하고 끝까지 보기]: the payment is confirmed (the unlock hook, which also counts a free book) and the closed pages
  /// open from where the person was. 다듬기 waits in the bar and on a card at the last page (operator 12-25: it used to open
  /// here at once, before anyone had seen the rest of their book).
  Future<void> _confirm() async {
    if (!await app.unlockBook(b)) return;
    if (!mounted) return;
    setState(() {
      _version++;
      _chrome = true; // [다듬기] and [완료] appear now: seen once before the bars hide again
      _turned = false;
    });
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(
        duration: const Duration(seconds: 4),
        behavior: SnackBarBehavior.floating,
        backgroundColor: C.ink,
        content: Text('확정했어요. 이제 끝까지 볼 수 있어요', style: ui(12.5, color: C.paper))));
  }

  Future<void> _edit() async {
    if (b.written && !b.unlocked) return;
    final saved = await Navigator.of(context).push<bool>(MaterialPageRoute(builder: (_) => EditFlow(app: app, book: b)));
    if (saved == true) {
      // the shelf may have reloaded this book meanwhile (another one finished): show what was saved, not the older object
      _current = await app.store.load(b.id) ?? b;
      if (b.aiLayoutPending) { b.provisionalEdited = true; await app.store.save(b); }
      if (mounted) setState(() => _version++);
    }
  }

  Candidate? _cand(String id) => b.pool.where((c) => c.id == id).firstOrNull;

  void _longPress(int page) {
    if (b.written && !b.unlocked) return;
    if (page >= b.pages.length) return;
    final spec = b.pages[page];
    final c = spec.ids.isEmpty ? null : _cand(spec.ids.first);
    if (c == null) return;
    final alts = app.pipe.alternatives(b, c.id);
    showSheet<void>(
      context,
      (sc) => PageSheet(
        limitedWhy: b.editLimited ? '선물받은 책은 사진을 바꿀 수 없어요.' : null,
        rewriteClosed: b.rewriteClosed,
        heading: '${page + 1}쪽${c.place == null ? '' : ' · ${c.place}'}',
        when: whenOf(c.local),
        samePlace: alts.length,
        rewrites: b.rewrites,
        onSwapPhoto: () {
          Navigator.of(sc).pop();
          _swap(page, c, alts);
        },
        onRewrite: () async {
          Navigator.of(sc).pop();
          final r = await busy(context, () => app.pipe.rewritePage(b, page, max: maxRewrites, notes: widget.notes));
          if (!mounted) return;
          if (r == AiState.ok) {
            setState(() => _version++);
          } else {
            toast(context, '글을 못 썼어요');
          }
        },
      ),
    );
  }

  void _swap(int page, Candidate c, List<Candidate> alts) {
    if (alts.isEmpty) return;
    showSheet<void>(
      context,
      (sc) => SwapSheet(
        photo: PhotoRef(c.id, 'gallery:${c.id}'),
        place: c.place ?? '',
        when: whenOf(c.local),
        alts: [for (final a in alts) SwapAlt(PhotoRef(a.id, 'gallery:${a.id}'), '같은 곳', '${two(a.local.hour)}:${two(a.local.minute)}')],
        samePlace: alts.length,
        onSwap: (a) async {
          Navigator.of(sc).pop();
          await busy(context, () => app.pipe.swapOnPage(b, page, a.photo.id));
          if (mounted) setState(() => _version++);
        },
        // no 빼기 / 표지로 here: a laid-out book changes those in 다듬기 (they did nothing visible on this sheet)
      ),
    );
  }

  bool? _two; // the person's [두 쪽으로] / [한 쪽으로]; null = follow the screen's shape

  /// Two pages side by side: the person's choice, else wide screens (landscape, unfolded foldables, tablets).
  bool _spread(BuildContext context) {
    final size = MediaQuery.sizeOf(context);
    return _two ?? size.width > size.height * 0.9;
  }

  /// [두 쪽으로] / [한 쪽으로]: the choice is kept, so it also works where nothing can turn (near-square foldables,
  /// split screen). A phone turns as well: two pages on an upright phone were a third of the screen (operator 11-29).
  void _toggleSpread() {
    final two = !_spread(context);
    setState(() => _two = two);
    if (MediaQuery.sizeOf(context).shortestSide < 600) {
      SystemChrome.setPreferredOrientations(
          two ? const [DeviceOrientation.landscapeLeft, DeviceOrientation.landscapeRight] : const [DeviceOrientation.portraitUp]);
    }
  }

  @override
  void dispose() {
    app.shelfChanged.removeListener(_refresh);
    restOrientation();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final locked = !b.unlocked && b.written;
    final refunding = app.refundPending(b.id);
    final canUnlock = locked && !b.aiLayoutPending && !refunding;
    final exportLocked = b.aiLayoutPending || b.aiPickPending || b.aiPicksReady != null || b.aiPagesReady != null || b.written && !b.unlocked;
    return BookView(
      title: b.title,
      onBack: Navigator.of(context).pop,
      onDone: widget.fresh
          ? () {
              toast(context, '책장에 꽂았어요');
              Navigator.of(context).pop();
            }
          : null,
      onEdit: _edit,
      onExport: () { if (!exportLocked) Navigator.of(context).push(MaterialPageRoute<void>(builder: (_) => ExportFlow(app: app, book: b))); },
      exportLocked: exportLocked,
      statusLine: refunding ? '환불을 기다리는 중이에요. 인터넷에 연결되면 환불되고 이 책은 지워져요.' : b.gifted ? (b.giftFrom == null ? '선물받은 책' : '선물받은 책 · from ${b.giftFrom}')
          : b.aiLayoutPending ? 'AI가 책을 마무리하는 중이에요. 끝나면 알려 드릴게요.'
          : b.aiPickPending ? 'AI가 사진을 계속 고르고 있어요. 끝나면 알려 드릴게요.'
          : b.aiPagesReady != null ? 'AI가 만든 책으로 바꿀까요?' : b.aiPicksReady != null ? 'AI가 다시 고른 사진을 적용할 수 있어요.' : null,
      statusAction: b.aiPagesReady != null ? 'AI가 만든 책으로 바꾸기' : b.aiPicksReady != null ? 'AI가 다시 고른 사진으로 바꾸기' : null,
      onStatusAction: b.aiPagesReady != null ? () async {
        final yes = await showDialog<bool>(context: context, builder: (c) => AlertDialog(
          title: const Text('AI가 만든 책으로 바꿀까요?'),
          actions: [
            TextButton(onPressed: () => Navigator.of(c).pop(false), child: const Text('지금 책 유지')),
            TextButton(onPressed: () => Navigator.of(c).pop(true), child: const Text('바꾸기')),
          ],
        ));
        if (yes == null) return;
        await app.pipe.chooseAiPages(b, replace: yes);
        if (mounted) setState(() => _version++);
      } : b.aiPicksReady != null ? () async {
        final yes = await showDialog<bool>(context: context, builder: (c) => AlertDialog(
          title: const Text('AI가 다시 고른 사진으로 바꿀까요?'),
          content: const Text('바꾸면 책을 다시 만들어요.'),
          actions: [
            TextButton(onPressed: () => Navigator.of(c).pop(false), child: const Text('지금 사진 유지')),
            TextButton(onPressed: () => Navigator.of(c).pop(true), child: const Text('바꾸기')),
          ],
        ));
        if (yes == null) return;
        if (!yes) {
          b.aiPicksReady = null;
          await app.store.save(b);
          if (mounted) setState(() => _version++);
          return;
        }
        // one write at a time per book: the resume timer skips books held in app.writes
        final run = app.writes[b.id] ??= (() async {
          await app.pipe.acceptAiPicks(b);
          if (mounted) setState(() => _version++);
          final r = await app.pipe.write(b);
          if (r != AiState.ok) { await app.pipe.finishProvisional(b); if (r == AiState.off) { await app.capStop(b); } else { await app.pipe.deferLayout(b); } }
          else await makingDone('write:${b.id}', b.title, b.id);
          return r;
        })().whenComplete(() => app.writes.remove(b.id));
        await run;
        if (mounted) setState(() => _version++);
      } : null,
      onGift: b.gifted ? null : () => giftBook(context, app, b),
      giftLocked: !b.unlocked || !b.written,
      previewTitle: locked ? '마음에 들면 확정해 주세요' : null,
      previewNote: locked ? (b.paid ? '확정하면 끝까지 볼 수 있어요. 확정하기 전에는 전액 환불돼요.' : freeBooks > 0 ? '확정하면 끝까지 볼 수 있어요. 무료 $freeBooks권 중 1권을 써요.' : '확정하면 끝까지 볼 수 있어요.') : null,
      confirmLabel: '확정하고 끝까지 보기',
      refundLabel: b.paid ? '취소하고 환불받기' : '취소하고 지우기',
      onConfirm: canUnlock ? _confirm : null,
      onRefund: canUnlock ? () => refundBook(context, app, b) : null,
      tip: _failed != null
          ? null
          : _tip != null
              ? BookTip(_tip!, onOk: () => setState(() => _tip = null))
              : null,
      banner: switch (_failed) {
        AiState.off => quotaBanner(onRetry: _retry, onClose: () => setState(() => _failed = null)),
        AiState.failed => null,
        _ => null,
      },
      endCard: _last && !_cardOff && b.unlocked && b.editOnce && !b.gifted,
      chrome: _chrome,
      pageLabel: _page,
      spread: _spread(context),
      onSpread: _toggleSpread,
      page: BookWebView(
        book: bookJs(b),
        booksDir: app.booksDir,
        version: _version,
        onLongPress: _longPress,
        spread: _spread(context),
        onTapMiddle: () => setState(() => _last && !_cardOff && b.editOnce && b.unlocked ? _cardOff = true : _chrome = !_chrome),
        onPage: (label, total) {
          if (!mounted) return;
          setState(() {
            // turning off the cover hides the bars once (an e-reader's habit); the middle tap brings them back
            if (_page != null && label != '표지' && !_turned) {
              _turned = true;
              _chrome = false;
            }
            _page = label == '표지' ? '표지 · $total쪽' : '$label / $total';
            _last = label == '$total' || label.endsWith('–$total');
          });
        },
      ),
    );
  }
}
