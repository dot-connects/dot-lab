import 'dart:async';
import 'dart:io';
import 'dart:isolate';

import 'package:flutter/services.dart' show Clipboard, rootBundle;
import 'package:material_ui/material_ui.dart';
import 'package:archive/archive_io.dart';
import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';

import 'ai/client.dart';
import 'book/exporter.dart';
import 'book/phone_source.dart';
import 'book/shelf_of.dart';
import 'book/store.dart';
import 'book/theme_preview.dart' show cleanPreviewCache;
import 'core/book.dart';
import 'core/gift_code.dart';
import 'core/library.dart';
import 'core/prefs.dart';
import 'device/gallery.dart' as g;
import 'device/making_channel.dart';
import 'device/media_channel.dart' show fileTrimClip, fileVideoFrames;
import 'flow/app.dart';
import 'flow/book_screen.dart';
import 'flow/export_flow.dart';
import 'flow/gift_flow.dart';
import 'flow/making_flow.dart';
import 'book/font_store.dart';
import 'flow/new_book_flow.dart';
import 'flow/refund_flow.dart' show deleteFromShelf;
import 'pipeline.dart';
import 'ui/gift_screens.dart' show askClipboardGift;
import 'ui/onboarding.dart';
import 'ui/report_dialog.dart';
import 'ui/settings.dart';
import 'ui/shelf.dart';
import 'ui/tokens.dart';
import 'ui/widgets.dart' show isPhone, restOrientation;

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  final docs = await getApplicationDocumentsDirectory();
  // page images and PDFs from earlier exports (10-40 MB a book): the share sheet has its own copy by now
  final exports = Directory('${(await getTemporaryDirectory()).path}/export');
  try {
    // awaited: an export started right after launch must not lose its fresh folder to this delete
    if (await exports.exists()) await exports.delete(recursive: true);
  } catch (_) {}
  await cleanPreviewCache('${docs.path}/books');
  final store = BookStore(Directory('${docs.path}/books'));
  fontStore = FontStore(Directory('${docs.path}/fonts'), baseUrl: AiClient().url); // the picked fonts that are not bundled
  unawaited(fontStore!.ensure('Yeon Sung')); // the pen fonts of themes album and c: small, wanted by the previews
  unawaited(fontStore!.ensure('Gaegu'));
  final src = PhoneSource();
  galleryThumbs = (id, long) => src.jpeg(id, long);
  final app = App(
    prefs: Prefs.load(docs),
    store: store,
    src: src,
    pipe: Pipeline(
      src: src,
      ai: AiClient(),
      store: store,
      layoutsJson: (t) => rootBundle.loadString('assets/book/themes/$t/layouts.json'),
      fileFrames: fileVideoFrames,
      fileTrim: fileTrimClip,
    ),
  );
  runApp(TripbookApp(app: app));
  unawaited(app.startBilling().catchError((Object e) { debugPrint('billing restore failed: $e'); }));
}

class TripbookApp extends StatelessWidget {
  final App app;
  const TripbookApp({super.key, required this.app});
  @override
  Widget build(BuildContext context) =>
      MaterialApp(title: '여행 한 권', debugShowCheckedModeBanner: false, theme: appTheme(), home: _Root(app));
}

class _Root extends StatefulWidget {
  final App app;
  const _Root(this.app);
  @override
  State<_Root> createState() => _RootState();
}

class _RootState extends State<_Root> with WidgetsBindingObserver {
  List<Book> _books = [];
  Timer? _pendingTimer; // runs only while some book waits for the AI
  final _pendingPicks = <String>{};
  App get app => widget.app;
  // 'timeline' = the year view's name before 11-28
  ShelfView get _view => app.prefs.shelfView == 'timeline' ? ShelfView.year : ShelfView.values.asNameMap()[app.prefs.shelfView] ?? ShelfView.display;
  int get _free => kDevFree ? (freeBooks > 0 ? freeBooks : 1) : freeLeft([for (final b in _books) shelfOf(b, app.booksDir)], made: app.prefs.made);

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    // phones stay upright. Asked again only when the device class changes (a foldable opening or closing), so a book
    // view that turned the phone is left alone
    final phone = MediaQuery.sizeOf(context).shortestSide < 600;
    if (phone != isPhone) {
      isPhone = phone;
      restOrientation();
    }
  }

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _reload().then((_) async {
      _resumeJobs();
      _resumePicks();
      final id = await takeLaunchBook(); // opened from "책이 다 됐어요"
      if (id != null) _openId(id);
      await _checkClipboard(); // a gift message copied before the app was opened (or installed)
    });
    onOpenBook(_openId);
    app.shelfChanged.addListener(_reload);
    app.capHit.addListener(_capChanged);
  }

  void _capChanged() {
    if (mounted) setState(() {});
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) _reload().then((_) { _resumeJobs(); _resumePicks(); _checkClipboard(); });
  }

  @override
  void dispose() {
    _pendingTimer?.cancel();
    WidgetsBinding.instance.removeObserver(this);
    app.shelfChanged.removeListener(_reload);
    app.capHit.removeListener(_capChanged);
    super.dispose();
  }

  /// 선물 받기 (the shelf's pill, settings, the clipboard sheet): the code, the download, then the book opens.
  Future<void> _receiveGift([String? code]) async {
    final b = await receiveGift(context, app, code: code);
    if (b == null || !mounted) return;
    await _reload();
    _openId(b.id);
  }

  bool _clipBusy = false;
  int? _clipSeen; // the clipboard's change time last looked at: an unchanged clipboard is not read again

  /// A copied gift message (or a bare code) on the clipboard: asked once per code, only over the shelf. The text is read
  /// only when the clipboard changed since the last look (Android 12+ tells the person each time an app reads it).
  Future<void> _checkClipboard() async {
    if (_clipBusy || !app.prefs.onboarded || !mounted || !(ModalRoute.of(context)?.isCurrent ?? false)) return;
    _clipBusy = true;
    try {
      // Android 10+ hands the clipboard only to the focused window: give the resumed window a moment to take focus
      await Future<void>.delayed(const Duration(milliseconds: 400));
      if (!mounted) return;
      final stamp = await clipStamp();
      if (stamp != null && stamp == _clipSeen) return;
      _clipSeen = stamp;
      if (!await Clipboard.hasStrings()) return;
      final code = giftCodeIn((await Clipboard.getData(Clipboard.kTextPlain))?.text ?? '');
      if (code == null || app.prefs.giftCodes.contains(code) || !mounted) return;
      app.prefs
        ..giftCodes.add(code) // 나중에 = never again for this code
        ..save();
      if (await askClipboardGift(context, code) == true && mounted) await _receiveGift(code);
    } catch (_) {
    } finally {
      _clipBusy = false;
    }
  }

  void _openId(String id) {
    final s = _books.where((x) => x.id == id).firstOrNull;
    if (s != null && mounted) _open(shelfOf(s, app.booksDir)); // a picked book (from "사진을 다 골랐어요") opens at its review
  }

  /// Books whose AI layout job was running when the app closed: wait for the same job in the background (the server
  /// kept working), then refresh the shelf; "다 됐어요" if the person is away by then.
  void _resumeJobs() {
    for (final b in _books.where((b) => (b.aiLayoutPending || b.job != null && !b.written) && !app.refundPending(b.id) &&
        (b.nextPendingAt == null || !b.nextPendingAt!.isAfter(DateTime.now())) && !app.making.contains(b.id) && !app.writes.containsKey(b.id))) {
      final wasPending = b.aiLayoutPending;
      app.making.add(b.id);
      // held in app.writes: opening this book now shows the making screen waiting on this same job, not the review
      app.writes[b.id] = () async {
        var r = AiState.failed;
        try {
          await makingWriteStart(b.id, b.title);
          final stage = app.stages.putIfAbsent(b.id, () => ValueNotifier(null));
          app.started[b.id] = DateTime.now();
          r = await app.pipe.write(b, onStage: (s, d, t) => stage.value = (s, d, t));
        } catch (e) {
          debugPrint('resumed write failed: $e');
        } finally {
          if (r != AiState.ok) {
            try {
              await app.pipe.finishProvisional(b); // pages without text and [다시 시도]; never wipes edits on a provisional book
              if (r != AiState.off) { await app.pipe.deferLayout(b); } else { await app.capStop(b); }
            } catch (e) {
              debugPrint('finish failed: $e');
            }
          }
          app.making.remove(b.id);
          app.stages.remove(b.id);
          app.started.remove(b.id);
          app.writes.remove(b.id);
          final away = WidgetsBinding.instance.lifecycleState != AppLifecycleState.resumed;
          await (r == AiState.ok && (away || wasPending) ? makingDone('write:${b.id}', b.title, b.id) : makingStop('write:${b.id}')).catchError((_) {});
          await _reload();
          app.shelfChanged.value++;
        }
        return r;
      }();
    }
  }

  void _resumePicks() {
    for (final b in _books.where((b) => b.aiPickPending && !app.refundPending(b.id) &&
        (b.nextPendingAt == null || !b.nextPendingAt!.isAfter(DateTime.now())) && !_pendingPicks.contains(b.id))) {
      _pendingPicks.add(b.id);
      () async {
        try {
          final done = await app.pipe.resumePick(b);
          if (done) {
            if (b.pages.isNotEmpty) await makingDone('pick:${b.id}', 'AI가 다시 고른 사진을 확인해요', b.id, head: 'AI가 사진을 골랐어요');
          } else {
            await app.pipe.deferPick(b);
          }
        } catch (e) {
          debugPrint('pending pick failed: $e');
          await app.pipe.deferPick(b);
        } finally {
          _pendingPicks.remove(b.id);
          await _reload();
          app.shelfChanged.value++;
        }
      }();
    }
  }

  Future<void> _reload() async {
    if (app.prefs.onboarded) app.limited = await app.src.isLimited().catchError((_) => false);
    if (app.prefs.onboarded) unawaited(app.checkCap());
    final bs = await app.store.all();
    if (mounted) setState(() => _books = bs);
    final waiting = bs.any((b) => b.aiLayoutPending || b.aiPickPending || b.job != null && !b.written);
    if (waiting && _pendingTimer == null) {
      _pendingTimer = Timer.periodic(const Duration(minutes: 1), (_) { _resumeJobs(); _resumePicks(); });
    } else if (!waiting) {
      _pendingTimer?.cancel();
      _pendingTimer = null;
    }
    unawaited(_syncMade(bs));
    unawaited(_snapCovers(bs));
  }

  bool _snapping = false;

  /// Books whose cover page changed since its snapshot (made, edited, renamed, or from before snapshots): render the
  /// cover again, one book at a time in the background, then show the shelf again.
  Future<void> _snapCovers(List<Book> bs) async {
    if (_snapping) return;
    _snapping = true;
    var any = false;
    try {
      for (final b in bs) {
        if (b.pages.isEmpty || app.writes.containsKey(b.id)) continue;
        final dir = '${app.booksDir}/${b.id}', json = File('$dir/book.json');
        final shot = coverShots(dir).firstOrNull;
        if (shot != null && json.existsSync() && !shot.lastModifiedSync().isBefore(json.lastModifiedSync())) continue;
        try {
          if (await BookExporter(app.booksDir).renderCover(b.id, bookJs(b)) != null) any = true;
        } catch (e) {
          debugPrint('cover snapshot failed: $e'); // the shelf keeps the photo
        }
      }
    } finally {
      _snapping = false;
    }
    if (any && mounted) {
      final fresh = await app.store.all();
      if (mounted) setState(() => _books = fresh);
    }
  }

  /// Free books are counted per phone on the server: send the written books, keep the larger count (never goes down).
  Future<void> _syncMade(List<Book> bs) async {
    final written = [for (final b in bs) if (b.written && b.unlocked && !b.gifted && !b.aiLayoutPending) b.id];
    var n = written.length;
    final id = kDevFree ? null : (await deviceId())?.toLowerCase(); // the developer build is never counted on the server
    if (id != null) n = (await app.pipe.ai.made(id, written)) ?? n;
    if (n <= app.prefs.made) return;
    app.prefs
      ..made = n
      ..save();
    if (mounted) setState(() {});
  }

  Future<void> _allow() async {
    final a = await g.requestAccess();
    if (a == g.Access.denied) {
      await g.openSettings();
      return;
    }
    app.limited = a == g.Access.limited;
    app.prefs
      ..onboarded = true
      ..save();
    setState(() {});
    WidgetsBinding.instance.addPostFrameCallback((_) => _checkClipboard());
  }

  void _setView(ShelfView v) => setState(() => app.prefs
    ..shelfView = v.name
    ..save());

  Future<void> _go(Widget w) async {
    await Navigator.of(context).push(MaterialPageRoute<void>(builder: (_) => w));
    await _reload();
  }

  Book _book(ShelfBook s) => _books.firstWhere((b) => b.id == s.id);

  void _open(ShelfBook s) {
    if (s.id == pickingId) {
      // back to the picking still running (the same run: no second pick); it may have just ended
      final run = app.picking;
      run == null ? _reload() : _go(run.screen);
      return;
    }
    final b = _book(s);
    // a book still at "picked" with no pages resumes at the photo review; one with pages opens (text or not)
    // a write still running (resumed at start-up) shows the making screen waiting on it, not a failed book
    _go(b.pages.isEmpty || app.writes.containsKey(b.id) && !b.aiLayoutPending ? MakingFlow(app: app, book: b, freeLeftBefore: _free) : BookScreen(app: app, book: b));
  }

  Future<void> _rename(ShelfBook s) async {
    final b = _book(s);
    final c = TextEditingController(text: b.title);
    final t = await showDialog<String>(
      context: context,
      builder: (dc) => AlertDialog(
        title: const Text('이름 바꾸기'),
        content: TextField(controller: c, autofocus: true),
        actions: [
          TextButton(onPressed: () => Navigator.of(dc).pop(), child: const Text('취소')),
          TextButton(onPressed: () => Navigator.of(dc).pop(c.text.trim()), child: const Text('바꾸기')),
        ],
      ),
    );
    if (t == null || t.isEmpty) return;
    b.title = t;
    await app.store.save(b);
    await _reload();
  }

  void _settings() => _go(Builder(
        builder: (c) => SettingsScreen(
          view: _view,
          quality: app.prefs.quality,
          books: _books.length,
          freeLeft: _free,
          access: app.limited ? '일부만 허용' : '모두 허용 · 위치 읽기 켜짐',
          version: kDevFree ? '1.0.0 개발용' : '1.0.0',
          onSave: (v, q) {
            app.prefs.quality = q;
            _setView(v); // saves prefs
            Navigator.of(c).pop();
            toast(context, '저장했어요');
          },
          onBack: Navigator.of(c).pop,
          onAccess: g.openSettings,
          onTerms: () => openUrl(privacyUrl),
          onRate: () => openUrl(storeUrl),
          onReport: () async {
            final sent = await showDialog<bool>(context: c, builder: (_) => ReportDialog(send: app.pipe.ai.report, onMail: () => openUrl(reportUrl)));
            if (sent == true && c.mounted) toast(c, '알려 주셔서 고마워요. 확인할게요');
          },
          onLab: kLab ? _shareLab : null,
        ),
      ));

  /// Test builds: the last pick's lab folder as one zip on the share sheet (to the PC, for tuning the picker).
  Future<void> _shareLab() async {
    final cache = await getTemporaryDirectory(), dir = await labDir(cache), out = '${cache.path}/lab.zip';
    if (!await dir.exists()) return;
    await Isolate.run(() => ZipFileEncoder().zipDirectory(dir, filename: out, level: ZipFileEncoder.store));
    await SharePlus.instance.share(ShareParams(files: [XFile(out)], title: '여행 한 권 실험 기록'));
  }

  Future<void> _new() async {
    if (app.capHit.value) return; // 서비스 점검 중: the shelf shows the button off
    final locked = _books.where((b) => b.written && !b.unlocked && !b.aiLayoutPending).toList();
    if (!canStartPreview([for (final b in _books) shelfOf(b, app.booksDir)])) {
      final choice = await showModalBottomSheet<(Book, bool)>(context: context, builder: (c) => SafeArea(
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          const ListTile(title: Text('새 책을 만들려면 미리보기 한 권을 받거나 지워 주세요')),
          for (final b in locked) ListTile(title: Text(b.title),
            trailing: Wrap(children: [
              TextButton(onPressed: () => Navigator.of(c).pop((b, true)), child: const Text('책 받기')),
              TextButton(onPressed: () => Navigator.of(c).pop((b, false)), child: const Text('삭제')),
            ])),
        ])));
      if (choice == null) return;
      if (choice.$2) { if (!await app.unlockBook(choice.$1)) return; }
      else if (!await deleteFromShelf(context, app, choice.$1)) return;
      await _reload();
    }
    final partial = app.limited ? await app.src.visibleCount() : null;
    await _go(NewBookFlow(app: app, freeLeft: _free, partial: partial));
  }

  @override
  Widget build(BuildContext context) {
    if (!app.prefs.onboarded) return Onboarding(onAllow: _allow);
    return Shelf(
      books: [
        if (app.picking case final p?) ShelfBook(id: pickingId, title: '새 책', start: p.from, end: p.to, pages: 0, busy: '사진 고르는 중'),
        for (final b in _books) shelfOf(b, app.booksDir, busy: app.writes.containsKey(b.id) || app.making.contains(b.id) ? '만드는 중' : null),
      ],
      view: _view,
      onViewChanged: _setView,
      onOpen: _open,
      onExport: (s) {
        final b = _book(s);
        if (!b.aiLayoutPending && !b.aiPickPending && b.aiPicksReady == null && b.aiPagesReady == null &&
            (b.unlocked || !b.written) && b.pages.isNotEmpty) _go(ExportFlow(app: app, book: b));
      },
      onRename: _rename,
      onDelete: (s) async {
        await deleteFromShelf(context, app, _book(s));
        await _reload();
      },
      onSettings: _settings,
      onGiftIn: _receiveGift,
      onNew: _new,
      newBlocked: app.capHit.value,
    );
  }
}
