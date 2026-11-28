// D5 host: a saved book in the WebView runtime, failure banners with [다시 시도], and the page long-press sheet.
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../book/web_view.dart';
import '../core/book.dart';
import '../core/models.dart';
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
  late AiState? _failed = widget.failed;
  bool _chrome = true, _turned = false; // the reader's bars; hidden once after the first turn
  String? _page; // "3 / 24"
  late String? _tip = widget.tip;
  int _version = 0;
  Book get b => widget.book;
  App get app => widget.app;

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

  Candidate? _cand(String id) => b.pool.where((c) => c.id == id).firstOrNull;

  void _longPress(int page) {
    if (page >= b.pages.length) return;
    final spec = b.pages[page];
    final c = spec.ids.isEmpty ? null : _cand(spec.ids.first);
    if (c == null) return;
    final alts = app.pipe.alternatives(b, c.id);
    showSheet<void>(
      context,
      (sc) => PageSheet(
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

  /// Two pages side by side: the person's choice, else wide screens (landscape, unfolded foldables, tablets).
  /// Two pages side by side on a wide screen only: on a portrait phone they were a third of the screen (operator
  /// 11-29: [두 쪽] turns the phone instead).
  bool _spread(BuildContext context) {
    final size = MediaQuery.sizeOf(context);
    return size.width > size.height * 0.9;
  }

  /// [두 쪽] / [한 쪽]: lock to landscape or portrait; leaving the book lets the phone turn freely again.
  void _turnPhone(bool twoPages) => SystemChrome.setPreferredOrientations(twoPages
      ? const [DeviceOrientation.landscapeLeft, DeviceOrientation.landscapeRight]
      : const [DeviceOrientation.portraitUp]);

  @override
  void dispose() {
    SystemChrome.setPreferredOrientations(const []);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final picked = b.picks.length;
    return BookView(
      title: b.title,
      onBack: Navigator.of(context).pop,
      onDone: widget.fresh
          ? () {
              toast(context, '책장에 꽂았어요');
              Navigator.of(context).pop();
            }
          : null,
      onEdit: () async {
        final saved = await Navigator.of(context).push<bool>(MaterialPageRoute(builder: (_) => EditFlow(app: app, book: b)));
        if (saved == true && mounted) setState(() => _version++);
      },
      onExport: () => Navigator.of(context).push(MaterialPageRoute<void>(builder: (_) => ExportFlow(app: app, book: b))),
      tip: _failed != null
          ? null
          : _tip != null
              ? BookTip(_tip!, onOk: () => setState(() => _tip = null))
              : null,
      banner: switch (_failed) {
        AiState.off => quotaBanner(onRetry: _retry, onClose: () => setState(() => _failed = null)),
        AiState.failed => offlineBanner(picked, onRetry: _retry, onNoText: () => setState(() => _failed = null)),
        _ => null,
      },
      chrome: _chrome,
      pageLabel: _page,
      spread: _spread(context),
      onSpread: () => _turnPhone(!_spread(context)),
      page: BookWebView(
        book: bookJs(b),
        booksDir: app.booksDir,
        version: _version,
        onLongPress: _longPress,
        spread: _spread(context),
        onTapMiddle: () => setState(() => _chrome = !_chrome),
        onPage: (label, total) {
          if (!mounted) return;
          setState(() {
            // turning off the cover hides the bars once (an e-reader's habit); the middle tap brings them back
            if (_page != null && label != '표지' && !_turned) {
              _turned = true;
              _chrome = false;
            }
            _page = label == '표지' ? '표지 · $total쪽' : '$label / $total';
          });
        },
      ),
    );
  }
}
