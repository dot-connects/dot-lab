// D4 host: /pick with live numbers -> pairs -> review -> book shape (theme, length) -> /write -> the book.
// Also resumes a "picked" book, and one still being made (leaving the making screen does not stop it).
import 'dart:async';

import 'package:material_ui/material_ui.dart';
import 'package:path_provider/path_provider.dart';
import 'package:photo_manager/photo_manager.dart' show PhotoManager;

import '../book/font_store.dart';
import '../book/theme_preview.dart' show renderMakingCover, themeRenderer;
import '../core/book.dart';
import '../core/library.dart' show freeBooks;
import '../core/models.dart';
import '../core/selection.dart' show lengthTarget;
import '../core/timeline.dart';
import '../device/making_channel.dart';
import '../device/media_channel.dart' as mc;
import '../pipeline.dart';
import '../ui/making/pairs.dart';
import '../ui/making/picking.dart';
import '../ui/making/choose_theme.dart';
import '../ui/making/picks_review.dart';
import '../ui/making/swap_sheet.dart';
import '../ui/making/video_sheet.dart';
import '../ui/making/writing.dart';
import '../ui/new_book/book_shape.dart';
import '../ui/new_book/dates.dart' show rangeShort;
import '../ui/new_book/draft.dart';
import '../ui/tokens.dart';
import '../ui/widgets.dart';
import 'app.dart';
import 'book_screen.dart';


class MakingFlow extends StatefulWidget {
  final App app;
  final NewBookDraft? draft; // null when resuming [book]
  final Book? book;
  final List<Shot> shots;
  final int inRange, albumPhotos;
  final Timeline? timeline;
  final bool paid;
  final String? bookId, purchaseToken;
  final int freeLeftBefore;
  const MakingFlow({
    super.key,
    required this.app,
    this.draft,
    this.book,
    this.shots = const [],
    this.inRange = 0,
    this.albumPhotos = 0,
    this.timeline,
    this.paid = false,
    this.bookId,
    this.purchaseToken,
    this.freeLeftBefore = freeBooks,
  });
  @override
  State<MakingFlow> createState() => _MakingFlowState();
}

enum _Phase { picking, review, writing }

class _MakingFlowState extends State<MakingFlow> {
  late var _phase = widget.book == null ? _Phase.picking : _Phase.review;
  PickProgress? _p;
  DateTime? _started; // when the picking began (coming back from the shelf shows the real elapsed time)
  late Book? _book = widget.book;
  List<(String, String)> _ask = [];
  String? _notice; // the picker did not answer: the review says so

  App get app => widget.app;
  List<NoteInput> get _notes => [for (final n in widget.draft?.notes ?? const <NoteItem>[]) if (!n.bad && n.input != null) n.input!];

  @override
  void initState() {
    super.initState();
    app.shelfChanged.addListener(_refreshPick);
    unawaited(fontStore?.prefetchAll()); // every pickable font, quietly, one file at a time: 다듬기 then applies them at once
    final b = widget.book;
    if (b == null) {
      _pick();
    } else if (app.writes.containsKey(b.id) || (b.job != null && !app.making.contains(b.id))) {
      // still being made after the person left this screen (same future), or the app was closed while the AI
      // editor worked (wait for that same job, no new charge)
      WidgetsBinding.instance.addPostFrameCallback((_) => _write());
    }
  }

  @override
  void dispose() {
    app.shelfChanged.removeListener(_refreshPick);
    mc.keepScreenOn(false).catchError((_) {});
    _watch?.progress.removeListener(_onProgress);
    super.dispose();
  }

  Future<void> _refreshPick() async {
    final b = _book;
    if (b == null || _phase != _Phase.review || !b.aiPickPending) return;
    final latest = await app.store.load(b.id);
    if (mounted && latest != null && !latest.aiPickPending && latest.pages.isEmpty) setState(() => _book = latest);
  }

  /// Leaving the picking: back to the shelf; the pick goes on (a foreground notification keeps the app alive), the
  /// shelf shows "사진 고르는 중" (a tap comes back here), and "사진을 다 골랐어요" opens the review.
  void _leavePick() {
    app.picking?.left = true;
    Navigator.of(context).popUntil((r) => r.isFirst);
  }

  /// The pick runs once in [App.picking]; this screen (first time, or again from the shelf) only watches it.
  PickRun _startPick() {
    final d = widget.draft!;
    final run = PickRun(widget, from: d.start!, to: d.end!);
    final tag = 'pick:${run.started.microsecondsSinceEpoch}';
    final (a, z) = pickMinutes(widget.shots.length);
    unawaited(makingStart(tag, '사진 고르는 중 · 보통 $a~$z분', '다 고르면 알려 드릴게요'));
    run.result = () async {
      try {
        final r = await app.pipe.pick(
          bookId: widget.bookId,
          purchaseToken: widget.purchaseToken,
          from: d.start!,
          to: d.end!,
          shots: widget.shots,
          inRange: widget.inRange,
          albums: d.albums.length,
          opts: d.opts,
          must: d.mustInclude,
          notes: _notes,
          timeline: widget.timeline,
          onProgress: (p) => run.progress.value = p,
          lab: kLab ? await labDir(await getTemporaryDirectory()) : null,
        );
        if (widget.bookId != null) app.clearCharge(widget.bookId!);
        if (widget.paid && !r.book.paid) { // before the screen's own save: it may be gone by now
          r.book.paid = true;
          await app.store.save(r.book);
        }
        if (run.left && r.ai == AiState.off) { // no room left while they were away: the same end as on the screen
          await app.capStop(r.book);
          unawaited(makingDone(tag, '지금은 책을 만들 수 없어요. 결제한 금액은 돌려 드려요', null, head: '사진 고르기가 멈췄어요'));
          return r;
        }
        // away = left for the shelf (and not back), or out of the app; closing with ✕ does not ask to be told
        if (run.left || WidgetsBinding.instance.lifecycleState != AppLifecycleState.resumed) {
          final line = r.ai == AiState.ok ? '후보 ${r.book.picks.length}장을 골랐어요. 눌러서 확인해요' : 'AI 대신 폰이 후보 ${r.book.picks.length}장을 골랐어요. 눌러서 확인해요';
          unawaited(makingDone(tag, line, r.book.id, head: '사진을 다 골랐어요'));
        } else {
          unawaited(makingStop(tag));
        }
        return r;
      } catch (_) {
        if (widget.bookId != null && widget.purchaseToken != null) {
          if (await app.store.load(widget.bookId!) == null) await app.refundCharge(widget.bookId!, widget.purchaseToken!);
          app.clearCharge(widget.bookId!);
        }
        // told "다 고르면 알려 드릴게요" and gone: say it stopped (on the screen, the screen says so)
        unawaited(run.left ? makingDone(tag, '다시 한 번 해 주세요', null, head: '사진 고르기가 멈췄어요') : makingStop(tag));
        rethrow;
      } finally {
        if (identical(app.picking, run)) app.picking = null;
        app.shelfChanged.value++; // "사진 고르는 중" becomes the picked book (or goes)
      }
    }();
    return run;
  }

  /// The trip's photos for the mosaic before the pick has said its own (the screen was blank for its first seconds).
  late final List<String> _spread = () {
    final ids = [for (final s in widget.shots) if (!s.isVideo) s.id];
    final n = ids.length < 160 ? ids.length : 160;
    return [for (var k = 0; k < n; k++) ids[k * ids.length ~/ n]];
  }();

  PickRun? _watch; // the pick this screen watches

  void _onProgress() {
    if (mounted) setState(() => _p = _watch?.progress.value ?? _p);
  }

  static final _picked = Expando<bool>('picked'); // screens whose pick has started (a re-push only watches)

  Future<void> _pick() async {
    unawaited(mc.keepScreenOn(true).catchError((_) {}));
    final attach = app.picking != null && identical(app.picking!.screen, widget);
    if (!attach && _picked[widget] == true) {
      // pushed again from the shelf just as its pick ended: never pick (and pay) twice; the shelf has the book now
      WidgetsBinding.instance.addPostFrameCallback((_) => mounted ? Navigator.of(context).pop() : null);
      return;
    }
    _picked[widget] = true;
    final run = _watch = attach ? app.picking! : (app.picking = _startPick());
    if (attach) run.left = false; // watching again
    _started = run.started;
    _p = run.progress.value;
    run.progress.addListener(_onProgress);
    if (!attach) app.shelfChanged.value++; // the shelf shows "사진 고르는 중" from now on
    final PickResult r;
    try {
      r = await run.result;
    } catch (_) {
      // nothing was saved: the screen goes, and the person starts the picking again
      unawaited(mc.keepScreenOn(false).catchError((_) {}));
      if (mounted) {
        toast(context, '사진을 고르다 멈췄어요. 다시 한 번 해 주세요.');
        Navigator.of(context).pop();
      }
      return;
    } finally {
      run.progress.removeListener(_onProgress);
    }
    if (!mounted) return;
    _book = r.book;
    r.book.paid = widget.paid; // charged at the start: the preview's wording and the refund follow it
    await app.store.save(r.book);
    if (r.ai == AiState.off) {
      await _capGone(); // the month's ceiling was reached while this book was being made
      return;
    }
    if (r.ai != AiState.ok) {
      // the picker did not answer: the phone's own choice goes on to the same review, theme and making steps
      // (operator 11-27: offline skipped all of them); the write tries the AI again
      unawaited(mc.keepScreenOn(false).catchError((_) {}));
      setState(() {
        _notice = r.ai == AiState.off
            ? '이번 달 AI 사용량을 다 써서 폰이 직접 골랐어요. 글은 다음 달에 넣을 수 있어요.'
            : '우선 폰이 사진을 골랐어요. AI가 고른 사진이 오면 자동으로 바꿔 드릴게요.';
        _phase = _Phase.review;
      });
      return;
    }
    await Future<void>.delayed(const Duration(milliseconds: 2200)); // let the picked ones gather into their grid and be seen
    if (!mounted) return;
    // the picker is done; the review screen waits on the person, so the screen may sleep again (battery)
    unawaited(mc.keepScreenOn(false).catchError((_) {}));
    setState(() {
      _ask = r.ask;
      _phase = _Phase.review; // "둘 중 하나" is a card on the review now (operator 11-27), not a screen in the way
    });
  }

  /// The AI stopped on the month's ceiling: the unconfirmed book is taken back (payment refunded) and the person is told
  /// plainly; nothing phone-made is kept as a book.
  Future<void> _capGone() async {
    final b = _book;
    if (b != null) await app.capStop(b);
    unawaited(mc.keepScreenOn(false).catchError((_) {}));
    if (!mounted) return;
    await showDialog<void>(
      context: context,
      builder: (c) => AlertDialog(
        backgroundColor: C.paper,
        title: Text('서비스 점검 중이에요', style: ui(17, w: FontWeight.w800)),
        content: Text('지금은 책을 만들 수 없어요. 결제했다면 환불돼요. 잠시 뒤에 다시 해 주세요.', style: ui(13.5, color: C.body, h: 1.45)),
        actions: [TextButton(onPressed: () => Navigator.of(c).pop(), child: const Text('확인'))],
      ),
    );
    if (mounted) Navigator.of(context).popUntil((r) => r.isFirst);
  }

  String? _coverShot; // the cover the book will have, drawn by the book runtime
  bool _coverFailed = false;

  Future<void> _drawCover(Book b) async {
    String? path;
    try {
      path = await renderMakingCover(app.booksDir, b, await app.pipe.layouts(b.theme), _place(_photos), app.src.jpeg);
    } catch (e) {
      debugPrint('making cover failed: $e');
    }
    if (mounted) setState(() => path == null ? _coverFailed = true : _coverShot = path);
  }

  Future<void> _write() async {
    final b = _book!;
    setState(() => _phase = _Phase.writing);
    unawaited(_drawCover(b));
    unawaited(mc.keepScreenOn(true).catchError((_) {}));
    final r = await (app.writes[b.id] ??= _run(b, _notes));
    if (!mounted) return; // left for the shelf: _run reports to it
    // the write filled the Book object it was started with; this screen may hold a newer copy from a shelf reload
    if (r == AiState.off) {
      await _capGone();
      return;
    }
    _book = await app.store.load(b.id) ?? b;
    if (!mounted) return;
    _open(failed: r == AiState.ok ? null : r);
  }

  /// The write itself, held in app.writes so it outlives this screen ([나가 있기] pops to the shelf).
  Future<AiState> _run(Book b, List<NoteInput> notes) async {
    app.making.add(b.id);
    unawaited(makingWriteStart(b.id, b.title)); // leaving the app keeps it going; "다 됐어요" if they are away at the end
    final stage = app.stages.putIfAbsent(b.id, () => ValueNotifier(null));
    app.started[b.id] = DateTime.now();
    var r = AiState.failed;
    try {
      try {
        r = await app.pipe.write(b, notes: notes, onStage: (s, d, t) => stage.value = (s, d, t));
      } catch (e) {
        debugPrint('write failed: $e'); // stays failed: the book gets its pages without text and [다시 시도]
      }
      if (r != AiState.ok) {
        try {
          await app.pipe.finishProvisional(b); // pages without text; [다시 시도] on the book
          if (r != AiState.off) { await app.pipe.deferLayout(b); } else { await app.capStop(b); }
        } catch (e) {
          debugPrint('finish failed: $e'); // still open the book screen below instead of hanging on the writing screen
        }
      }
    } finally {
      // always: an error above must not leave the "책 만드는 중" service and its notification running
      app.making.remove(b.id);
      app.stages.remove(b.id);
      app.started.remove(b.id);
      // away = out of the app, or back on the shelf: either way they were told "다 되면 알려 드릴게요"
      final away = !mounted || WidgetsBinding.instance.lifecycleState != AppLifecycleState.resumed;
      unawaited(r == AiState.ok && away ? makingDone('write:${b.id}', b.title, b.id) : makingStop('write:${b.id}'));
      app.writes.remove(b.id);
      app.shelfChanged.value++;
      // the thumbnails of this pick (Glide re-encodes each size to disk, up to 250 MB) are not needed again
      if (app.making.isEmpty) unawaited(PhotoManager.clearFileCache().catchError((_) {}));
    }
    return r;
  }

  void _open({AiState? failed}) {
    // The new-book steps are done: back from the book goes to the shelf, not to step 3 (emulator run 2026-11-26).
    Navigator.of(context).pushAndRemoveUntil(
      MaterialPageRoute<void>(builder: (_) => BookScreen(app: app, book: _book!, failed: failed == AiState.off ? failed : null, notes: _notes, fresh: true)),
      (r) => r.isFirst,
    );
  }

  Future<void> _writeNew() async {
    await _settlePairs();
    final b = _book!, o = widget.draft!.opts;
    b
      ..opts = o
      ..theme = o.theme ?? b.theme;
    await app.store.save(b);
    if (mounted) _write();
  }

  /// The look-alike pairs, asked one by one; an answer (or leaving) settles them all.
  void _pairs() {
    final nav = Navigator.of(context);
    String hm(Candidate? c) => c == null ? '' : '${two(c.local.hour)}:${two(c.local.minute)}';
    Future<void> settle(Map<String, String> chosen) async {
      nav.pop();
      await app.pipe.applyPairs(_book!, _ask, chosen);
      if (mounted) setState(() => _ask = []);
    }

    nav.push(MaterialPageRoute<void>(
      builder: (_) => PairsScreen(
        pairs: [
          for (final (a, x) in _ask)
            PairAsk(PhotoRef(a, 'gallery:$a'), PhotoRef(x, 'gallery:$x'),
                aTime: hm(_cand(a)),
                bTime: hm(_cand(x)),
                label: [_cand(a)?.place, if (_cand(a) != null) '${_cand(a)!.local.month}월 ${_cand(a)!.local.day}일'].nonNulls.join(' · ')),
        ],
        onBack: nav.pop,
        onLeaveToApp: () => settle(const {}),
        onDone: (kept) => settle({for (final (i, (a, x)) in _ask.indexed) '$a|$x': kept[i]}),
      ),
    ));
  }

  /// Pairs nobody answered keep the higher score before the book is made.
  Future<void> _settlePairs() async {
    if (_ask.isEmpty) return;
    await app.pipe.applyPairs(_book!, _ask, const {});
    _ask = [];
  }

  void _tapVideo(Book b, Candidate c, PhotoRef p) {
    final clip = b.clips.where((x) => x.id == c.id).firstOrNull;
    final dur = c.shot.durationMs;
    showSheet<void>(
      context,
      (sc) => VideoSheet(
        video: p,
        place: c.place ?? '',
        when: whenOf(c.local),
        durationMs: dur,
        clip: clip == null ? (0, clipEnd(0, 4000, dur)) : (clip.startMs, clip.endMs),
        file: () => app.pipe.videoFile(c.id),
        scenes: () => app.pipe.frames(c.id),
        alts: [for (final a in app.pipe.alternatives(b, c.id)) PhotoRef(a.id, 'gallery:${a.id}', videoMs: a.shot.durationMs)],
        onStart: (ms) async {
          await app.pipe.setClipStart(b, c.id, ms);
          final x = b.clips.firstWhere((x) => x.id == c.id);
          return (x.startMs, x.endMs);
        },
        onSwap: (a) async {
          Navigator.of(sc).pop();
          await app.pipe.swap(b, c.id, a.id);
          if (mounted) setState(() {});
        },
        onRemove: () async {
          Navigator.of(sc).pop();
          await app.pipe.remove(b, c.id);
          if (mounted) setState(() {});
        },
      ),
    );
  }

  Candidate? _cand(String id) => _book!.pool.where((c) => c.id == id).firstOrNull;

  void _tapPhoto(PhotoRef p) {
    final b = _book!, c = _cand(p.id);
    if (c == null) return;
    if (c.shot.isVideo) return _tapVideo(b, c, p);
    final alts = app.pipe.alternatives(b, p.id);
    String hm(DateTime t) => '${two(t.hour)}:${two(t.minute)}';
    showSheet<void>(
      context,
      (sc) => SwapSheet(
        photo: p,
        place: c.place ?? '',
        when: whenOf(c.local),
        alts: [for (final a in alts) SwapAlt(PhotoRef(a.id, 'gallery:${a.id}'), a.place == c.place ? '같은 곳' : '같은 날', hm(a.local))],
        samePlace: alts.length,
        isCover: b.cover == p.id,
        isMust: b.mustInclude.contains(p.id),
        onMust: () async {
          Navigator.of(sc).pop();
          await app.pipe.setMust(b, p.id, !b.mustInclude.contains(p.id));
          setState(() {});
        },
        onSwap: (a) async {
          Navigator.of(sc).pop();
          await app.pipe.swap(b, p.id, a.photo.id);
          setState(() {});
        },
        onRemove: () async {
          Navigator.of(sc).pop();
          await app.pipe.remove(b, p.id);
          setState(() {});
        },
        onCover: () async {
          Navigator.of(sc).pop();
          await app.pipe.setCover(b, p.id);
          setState(() {});
        },
      ),
    );
  }

  List<Candidate> get _photos =>
      [for (final p in _book!.picks) _cand(p.id)].nonNulls.where((c) => !c.shot.isVideo).toList()..sort((a, x) => a.local.compareTo(x.local));

  /// The cover page's title: the book's own, else the place most photos were taken at, else the month.
  String _place(List<Candidate> cs) {
    final b = _book!;
    if (b.title.isNotEmpty) return b.title;
    final n = <String, int>{};
    for (final c in cs) {
      if (c.place != null) n[c.place!] = (n[c.place!] ?? 0) + 1;
    }
    final top = n.entries.fold<MapEntry<String, int>?>(null, (m, e) => m == null || e.value > m.value ? e : m);
    // a city is called without its 시: 제주, not 제주시
    return top?.key.replaceFirstMapped(RegExp(r'^([가-힣]{2,})시$'), (m) => m[1]!) ?? '${b.from.month}월의 여행';
  }

  /// 어떤 책으로 만들까요? for a book picked without one (an older version); else straight on to making.
  Future<void> _choose() async {
    await _settlePairs();
    if (!mounted) return;
    final b = _book!, cs = _photos, nav = Navigator.of(context);
    // chosen before the picking (the person left it and came back from the shelf or the notice): ask once only (operator 11-29)
    if (b.opts.theme != null) {
      b.theme = b.opts.theme!;
      await app.store.save(b);
      if (mounted) _write();
      return;
    }
    final d = NewBookDraft()
      ..start = b.from
      ..end = b.to
      ..opts = b.opts;
    final stats = (
      photos: b.pool.length,
      days: b.to.difference(b.from).inDays + 1,
      notes: _notes.isNotEmpty,
    );
    Future<void> make() async {
      b
        ..opts = d.opts
        ..theme = d.opts.theme ??= b.theme;
      await app.store.save(b);
      nav.pop();
      if (mounted) _write();
    }

    nav.push(MaterialPageRoute<void>(
      builder: (_) => ChooseThemeScreen(
        render: themeRenderer(app.booksDir, from: b.from, to: b.to),
        videos: b.pool.where((c) => c.shot.isVideo).length,
        draft: d,
        recommended: b.theme,
        title: _place(cs),
        stats: stats,
        onBack: nav.pop,
        onMake: make,
        onMore: () => nav.push(MaterialPageRoute<void>(
          builder: (_) => BookShapeScreen(
            moreOnly: true,
            action: '확인',
            draft: d,
            recommended: b.theme,
            reason: '고른 사진에 맞춰',
            photos: cs.length,
            days: stats.days,
            videos: b.pool.where((c) => c.shot.isVideo).length,
            placesHint: cs.map((c) => c.place).nonNulls.toSet().take(3).join(' · '),
            onBack: nav.pop,
            onMake: nav.pop,
          ),
        )),
      ),
    ));
  }

  // The system back must never land on the step before (its [만들기] would start a second pick or write and pay twice):
  // each phase routes it to the same way out as its own buttons.
  @override
  Widget build(BuildContext context) {
    final nav = Navigator.of(context);
    void Function() out = nav.pop;
    final screen = _screen(nav, (f) => out = f);
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (did, _) {
        if (!did) out();
      },
      child: screen,
    );
  }

  Widget _screen(NavigatorState nav, void Function(void Function()) onBackIs) {
    switch (_phase) {
      case _Phase.picking:
        final p = _p;
        void close() => nav.popUntil((r) => r.isFirst); // the picking goes on (the shelf shows the book when done)
        onBackIs(_leavePick);
        return PickingScreen(
          sample: [for (final id in p?.sample ?? _spread) 'gallery:$id'],
          measured: p?.measured ?? 0,
          toMeasure: p?.toMeasure ?? 0,
          scoutTotal: p?.scoutTotal ?? 0,
          scouted: p?.scouted ?? 0,
          found: p?.found ?? const [],
          inRange: p?.inRange ?? widget.inRange,
          albums: p?.albums ?? widget.draft!.albums.length,
          albumPhotos: p?.albumPhotos ?? widget.albumPhotos,
          filtered: (blurDark: p?.blurDark ?? 0, similar: p?.similar ?? 0, capture: p?.capture ?? 0),
          sent: [for (final id in p?.sentIds ?? const <String>[]) 'gallery:$id'],
          picked: p?.pickedIds == null ? null : {for (final id in p!.pickedIds!) 'gallery:$id'},
          must: p?.must ?? 0,
          target: lengthTarget[(widget.draft?.opts ?? _book?.opts)?.length] ?? 32, // a picking reopened from the shelf has no draft
          onClose: close,
          onLeave: _leavePick,
          started: _started,
        );
      case _Phase.review:
        final b = _book!;
        final days = app.pipe.picksByDay(b);
        Future<void> back() async {
          await _settlePairs(); // the pairs live only here: leaving settles them (higher score stays)
          // to the shelf, not the new-book screens under this one (their [만들기] would pick and pay again);
          // the book stays "picked" on the shelf and resumes here
          if (mounted) nav.popUntil((r) => r.isFirst);
        }
        onBackIs(back);
        return PicksReviewScreen(
          days: [
            for (final (d, cs) in days)
              (d, [for (final c in cs) PhotoRef(c.id, 'gallery:${c.id}', videoMs: c.shot.isVideo ? c.shot.durationMs : null)]),
          ],
          must: b.mustInclude,
          coverId: b.cover,
          from: widget.albumPhotos > 0 ? widget.albumPhotos : b.pool.length,
          videos: [for (final (_, cs) in days) ...cs].where((c) => c.shot.isVideo).length,
          notice: _notice,
          pairs: _ask.length,
          onPairs: _ask.isEmpty ? null : _pairs,
          onTapPhoto: _tapPhoto,
          onCover: (p) async {
            await app.pipe.setCover(b, p.id);
            setState(() {});
          },
          onAdd: (day) => showSheet<void>(
            context,
            (sc) => PhotoGridSheet(
              title: '${day.month}월 ${day.day}일에서 더하기',
              photos: [for (final c in app.pipe.addable(b, day)) PhotoRef(c.id, 'gallery:${c.id}')],
              max: maxInBook - b.picks.length,
              onAdd: (ids) async {
                Navigator.of(sc).pop();
                await app.pipe.add(b, ids);
                if (mounted) setState(() {});
              },
            ),
          ),
          onBack: back,
          // a new book chose its theme and length before the picking (operator 11-27): straight on to making;
          // a book picked by an older version still asks here
          onMake: widget.draft == null ? _choose : _writeNew,
        );
      case _Phase.writing:
        final b = _book!, cs = _photos, o = b.opts;
        void leave() => nav.popUntil((r) => r.isFirst); // the book keeps being made (app.writes)
        onBackIs(leave);
        return WritingScreen(
          photos: [for (final c in cs) 'gallery:${c.id}'],
          cover: b.cover == null ? null : 'gallery:${b.cover}',
          coverShot: _coverShot,
          coverFailed: _coverFailed,
          period: rangeShort(b.from, b.to),
          lines: [for (final e in (b.pickLines.entries.toList()..sort((x, y) => x.key.compareTo(y.key)))) (DateTime.parse(e.key), e.value)],
          stage: app.stages.putIfAbsent(b.id, () => ValueNotifier(null)),
          started: app.started[b.id],
          theme: b.theme,
          title: _place(cs),
          line: '${themeNames[b.theme] ?? ''} · ${lengthNames[o.length] ?? ''} 약 ${lengthPages[o.length] ?? 24}쪽 · 2~3분',
          picked: cs.length,
          words: o.textAmount != 'photos',
          onLeave: leave,
        );
    }
  }
}

String hmOf(DateTime t) => '${two(t.hour)}:${two(t.minute)}';
