// 책 선물하기 / 선물받은 책 열기 (core/tbook.dart has the file format and the checks).
import 'dart:async';
import 'dart:io';
import 'dart:ui' as dui;

import 'package:file_picker/file_picker.dart';
import 'package:flutter/rendering.dart';
import 'package:material_ui/material_ui.dart';
import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';

import '../book/font_store.dart';
import '../book/shelf_of.dart';
import '../core/book.dart';
import '../core/tbook.dart';
import '../ui/gift_arrival.dart';
import '../ui/tokens.dart';
import 'app.dart';

enum _Send { cancel, asIs, small }

/// The message sent with the card and the file.
const giftShareText = '파일을 다운로드한 뒤 열어 주세요.';

/// Sent on its own after the file when 「앱 설치 링크도 같이 보내기」 is on: a chat app drops the words that ride with files.
const giftLinkText = '여행 한 권 앱이 없다면 여기서 받아 주세요.\n$playInstallLink';

const _cardW = 360.0, _cardH = 450.0; // 4:5; rendered at 3x = 1080x1350

ImageProvider? _coverProvider(String? path) => path == null ? null : ResizeImage(FileImage(File(path)), width: 600);

/// The 4:5 card that goes with the file (mockup r40 b/card): sender line, the real cover with the 선물 ribbon, title, and how to open it.
class GiftCard extends StatelessWidget {
  final String? giver;
  final String title;
  final int pages;
  final ImageProvider? cover;
  final bool titleOnCover; // true when [cover] is a plain photo: a cover snapshot already carries the title
  const GiftCard({super.key, required this.giver, required this.title, required this.pages, this.cover, this.titleOnCover = false});

  @override
  Widget build(BuildContext context) {
    const w = 188.0, h = 250.0;
    return SizedBox(
      width: _cardW,
      height: _cardH,
      child: DefaultTextStyle.merge( // no Material above it when drawn off-screen: keeps the debug underline away
        style: const TextStyle(decoration: TextDecoration.none),
        child: DecoratedBox(
        decoration: const BoxDecoration(gradient: LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, colors: [Color(0xFFF8F2E9), Color(0xFFF1E8DA)])),
        child: Column(children: [
          const SizedBox(height: 26),
          Text(giftFromLine(giver), key: const ValueKey('card-head'), style: ui(15, w: FontWeight.w700, color: C.oak2)),
          const SizedBox(height: 20),
          Stack(clipBehavior: Clip.none, children: [
            Container(
              width: w,
              height: h,
              clipBehavior: Clip.antiAlias,
              decoration: BoxDecoration(color: C.gridBg, borderRadius: BorderRadius.circular(4), boxShadow: const [BoxShadow(color: Color(0x59281A0A), blurRadius: 16, offset: Offset(0, 8))]),
              child: Stack(fit: StackFit.expand, children: [
                if (cover != null) Image(image: cover!, fit: BoxFit.cover),
                if (titleOnCover) ...[
                  const DecoratedBox(decoration: BoxDecoration(gradient: LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, stops: [.55, 1], colors: [Color(0x00000000), Color(0x80000000)]))),
                  Positioned(left: 10, right: 10, bottom: 10, child: Text(title, maxLines: 2, overflow: TextOverflow.ellipsis, style: ui(22, w: FontWeight.w800, color: Colors.white, h: 1.1))),
                ],
              ]),
            ),
            const Positioned(top: 12, right: -6, child: GiftRibbon(scale: .8)),
          ]),
          const SizedBox(height: 14),
          Text('$title · $pages쪽', maxLines: 1, overflow: TextOverflow.ellipsis, style: ui(13, color: C.body)),
          const Spacer(),
          Container(
            width: double.infinity,
            height: 88,
            color: const Color(0xFFEBDFCB),
            alignment: Alignment.center,
            child: Column(mainAxisSize: MainAxisSize.min, children: [
              Text('파일을 다운로드한 뒤 열어 주세요', style: ui(16, w: FontWeight.w800, color: C.ink)),
              const SizedBox(height: 6),
              Text.rich(TextSpan(children: [
                TextSpan(text: '여행 한 권', style: ui(12, w: FontWeight.w800, color: C.ink)),
                TextSpan(text: ' 앱에서 열려요', style: ui(12, color: C.ink2)),
              ])),
            ]),
          ),
        ]),
      )),
    );
  }
}

/// Draws [GiftCard] off-screen and saves it as a 1080x1350 PNG at [out]; null when anything goes wrong (the gift still goes).
Future<File?> renderGiftCard(BuildContext context, {required String giver, required String title, required int pages, String? cover, required bool titleOnCover, required File out}) async {
  final overlay = Overlay.of(context, rootOverlay: true);
  final key = GlobalKey();
  final provider = _coverProvider(cover);
  OverlayEntry? entry;
  try {
    if (provider != null) await precacheImage(provider, context);
    entry = OverlayEntry(
        builder: (c) => Positioned(
            left: -4000,
            top: 0,
            child: Directionality(
                textDirection: TextDirection.ltr,
                child: RepaintBoundary(key: key, child: GiftCard(giver: giver.isEmpty ? null : giver, title: title, pages: pages, cover: provider, titleOnCover: titleOnCover)))));
    overlay.insert(entry);
    await WidgetsBinding.instance.endOfFrame;
    await WidgetsBinding.instance.endOfFrame;
    final boundary = key.currentContext!.findRenderObject()! as RenderRepaintBoundary;
    final img = await boundary.toImage(pixelRatio: 3);
    final data = await img.toByteData(format: dui.ImageByteFormat.png);
    if (data == null) return null;
    await out.parent.create(recursive: true);
    return await out.writeAsBytes(data.buffer.asUint8List());
  } catch (_) {
    return null;
  } finally {
    entry?.remove();
  }
}

/// [책 선물하기]: asks for an optional name and, over [tbookWarnBytes], offers a smaller file; packs the book; opens the
/// share sheet. Only a received (unlocked) book that is not itself a gift can go.
Future<void> giftBook(BuildContext context, App app, Book b) async {
  if (!b.unlocked || !b.written) return toast(context, '받기를 마친 책만 선물할 수 있어요');
  if (b.gifted) return toast(context, '선물 받은 책은 다시 선물할 수 없어요');
  final bytes = await tbookSize(app.store.dir(b.id));
  if (!context.mounted) return;
  final big = bytes > tbookWarnBytes, mb = (bytes / 1048576).ceil();
  final shelf = shelfOf(b, app.booksDir);
  final cover = shelf.cover == null || shelf.cover!.startsWith('gallery:') ? null : (path: shelf.cover!, coverIsPage: shelf.coverIsPage);
  final answer = await showDialog<(_Send, String, bool)>(context: context, builder: (c) => GiftDialog(name: app.prefs.giverName, mb: mb, big: big, title: b.title, pages: b.pages.length, cover: cover?.path, titleOnCover: cover != null && !cover.coverIsPage));
  final choice = answer?.$1, giver = answer?.$2.trim() ?? '', withLink = answer?.$3 ?? false;
  if (choice == null || choice == _Send.cancel || !context.mounted) return;
  app.prefs
    ..giverName = giver
    ..save();
  try {
    final dir = Directory('${(await getTemporaryDirectory()).path}/gift');
    if (await dir.exists()) await dir.delete(recursive: true); // an earlier gift's file
    final safe = b.title.replaceAll(RegExp(r'[^\w가-힣 -]'), '').trim();
    if (!context.mounted) return;
    final file = await busy(context, () => packTbook(
          book: b, bookDir: app.store.dir(b.id), out: File('${dir.path}/${safe.isEmpty ? '여행 한 권' : safe}.tbook'), giver: giver, shrink: choice == _Send.small),
        label: '책을 파일 하나로 묶는 중이에요');
    if (!context.mounted) return;
    final card = await renderGiftCard(context,
        giver: giver, title: b.title, pages: b.pages.length, cover: cover?.path, titleOnCover: cover != null && !cover.coverIsPage, out: File('${dir.path}/${safe.isEmpty ? '여행 한 권' : safe}.png'));
    final sent = await SharePlus.instance.share(ShareParams(
        files: [if (card != null) XFile(card.path, mimeType: 'image/png'), XFile(file.path, mimeType: tbookMime)],
        title: '${b.title} · 여행 한 권',
        text: giftShareText));
    // the link goes second, so it lands under the file in the chat; the person picks the same chat again
    if (!withLink || sent.status == ShareResultStatus.dismissed || !context.mounted) return;
    final go = await showDialog<bool>(
        context: context,
        builder: (c) => AlertDialog(
              title: const Text('설치 링크도 보낼게요'),
              content: const Text('방금 보낸 대화방을 한 번 더 골라 주세요.'),
              actions: [
                TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('안 보내기')),
                TextButton(onPressed: () => Navigator.pop(c, true), child: const Text('링크 보내기')),
              ],
            ));
    if (go == true) await SharePlus.instance.share(ShareParams(text: giftLinkText));
  } on TbookError catch (e) {
    if (context.mounted) toast(context, e.message);
  } catch (_) {
    if (context.mounted) toast(context, '책을 묶지 못했어요. 저장 공간을 확인해 주세요');
  }
}

/// A .tbook was opened (from another app, or picked inside this one): checked, shelved without asking, shown on the
/// arrival screen. Returns the book when the person taps [펼쳐 보기] (or picks 있는 책 열기), else null.
Future<Book?> receiveGift(BuildContext context, App app, String path) async {
  final f = File(path);
  try {
    if (path == 'toobig') throw const TbookError('책 파일이 너무 커요 (600MB까지)');
    final info = await peekTbook(f);
    if (!context.mounted) return null;
    final dup = findGiftDuplicate(await app.store.all(), info.bookId);
    if (dup != null) {
      if (!context.mounted) return null;
      final openIt = await _askDuplicate(context, app, dup);
      if (openIt == null) return null;
      if (openIt) return dup;
    }
    if (!context.mounted) return null;
    return await _arrive(context, app, f, info);
  } on TbookError catch (e) {
    if (context.mounted) await _sorry(context, e.message);
  } catch (_) {
    if (context.mounted) await _sorry(context, '책을 열지 못했어요');
  } finally {
    try {
      if (await f.exists() && f.path.contains('incoming-')) await f.delete(); // the cache copy made by the Android side
    } catch (_) {}
  }
  return null;
}

/// 「선물 받은 책 넣기」: any file (some content URIs carry no name, so no extension filter); its content is what is checked.
Future<String?> pickGiftFile(BuildContext context) async {
  final f = (await FilePicker.pickFiles()).firstOrNull;
  if (f == null) return null;
  if (f.path == null && context.mounted) await _sorry(context, '파일을 열 수 없어요');
  return f.path;
}

Future<Book?> _arrive(BuildContext context, App app, File f, TbookInfo info) async {
  final progress = ValueNotifier<double>(0);
  final work = importTbook(file: f, booksRoot: app.store.root, newId: app.pipe.newId(), onProgress: (v) => progress.value = v);
  final shown = await Navigator.of(context).push<Book>(MaterialPageRoute(builder: (_) => _Arrival(app: app, info: info, work: work, progress: progress)));
  try {
    await work; // a failure ends the arrival screen by itself; it is told here
  } finally {
    progress.dispose(); // only once the copy stops reporting (the person may leave the screen early)
  }
  return shown;
}

class _Arrival extends StatefulWidget {
  final App app;
  final TbookInfo info;
  final Future<Book> work;
  final ValueNotifier<double> progress;
  const _Arrival({required this.app, required this.info, required this.work, required this.progress});
  @override
  State<_Arrival> createState() => _ArrivalState();
}

class _ArrivalState extends State<_Arrival> {
  Book? _book;

  @override
  void initState() {
    super.initState();
    widget.progress.addListener(_tick);
    widget.work.then((b) {
      widget.app.shelfChanged.value++;
      unawaited(fontStore?.prefetchAll()); // the fonts a gifted book may use
      if (mounted) setState(() => _book = b);
    }, onError: (Object _) {
      if (mounted) Navigator.of(context).pop();
    });
  }

  void _tick() => mounted ? setState(() {}) : null;

  @override
  void dispose() {
    widget.progress.removeListener(_tick);
    super.dispose();
  }

  String _day(DateTime d) => '${d.month}.${d.day}';

  @override
  Widget build(BuildContext context) {
    final i = widget.info, b = _book;
    final mb = (i.bytes / 1048576).ceil();
    final meta = b == null ? '${i.title} · ${i.pages}쪽 · ${mb}MB' : '${i.title} · ${i.pages}쪽 · ${_day(b.from)}–${_day(b.to)}';
    final cover = b == null ? null : shelfOf(b, widget.app.booksDir).cover;
    return PopScope(
      canPop: b != null,
      child: GiftArrivalScreen(
        giver: i.giver,
        title: i.title,
        meta: meta,
        cover: cover != null && File(cover).existsSync() ? cover : null,
        progress: b == null ? widget.progress.value : 1,
        done: b != null,
        onOpen: b == null ? null : () => Navigator.of(context).pop(b),
      ),
    );
  }
}

/// 이미 책장에 있는 책이에요: true = open the one there, false = shelve one more, null = dismissed.
Future<bool?> _askDuplicate(BuildContext context, App app, Book dup) {
  final cover = shelfOf(dup, app.booksDir).cover;
  return showDialog<bool>(
    context: context,
    builder: (c) => AlertDialog(
      backgroundColor: C.paper,
      title: Text('이미 책장에 있는 책이에요', style: ui(18, w: FontWeight.w800)),
      content: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Container(
            width: 62,
            height: 82,
            clipBehavior: Clip.antiAlias,
            decoration: BoxDecoration(color: C.gridBg, borderRadius: BorderRadius.circular(3)),
            child: cover == null ? null : Image(image: sizedImage(c, cover, 62, 82), fit: BoxFit.cover),
          ),
          const SizedBox(width: 14),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(dup.title, style: ui(16, w: FontWeight.w700)),
              if (dup.gifted) Text(giftShelfLine(dup.giftFrom), style: ui(12.5, color: C.ink2)),
            ]),
          ),
        ]),
        const SizedBox(height: 14),
        Text('같은 책을 한 권 더 꽂을 수도 있어요.', style: ui(13.5, color: C.body, h: 1.45)),
      ]),
      actions: [
        TextButton(onPressed: () => Navigator.of(c).pop(false), child: const Text('한 권 더 꽂기')),
        TextButton(onPressed: () => Navigator.of(c).pop(true), child: const Text('있는 책 열기')),
      ],
    ),
  );
}

/// What to do next, for a reason the importer gave.
String giftNextStep(String why) => why.contains('업데이트')
    ? ''
    : why.contains('너무 커요')
        ? '보낸 사람에게 "작게 만들어 보내기"로 다시 보내 달라고 해 주세요.'
        : '메신저에서 다시 받거나, 보낸 사람에게 한 번 더 보내 달라고 해 주세요.';

Future<void> _sorry(BuildContext context, String why) {
  final next = giftNextStep(why);
  return showDialog<void>(
    context: context,
    builder: (c) => AlertDialog(
      backgroundColor: C.paper,
      title: Text('책을 열 수 없어요', style: ui(18, w: FontWeight.w800)),
      content: Text(next.isEmpty ? why : '$why\n$next', style: ui(14, color: C.body, h: 1.5)),
      actions: [TextButton(onPressed: () => Navigator.of(c).pop(), child: const Text('확인'))],
    ),
  );
}

/// The gift dialog: it owns its name field (disposed with the dialog, after its closing animation), and answers with what
/// to send and the name.
class GiftDialog extends StatefulWidget {
  final String name;
  final int mb;
  final bool big;
  final String title;
  final int pages;
  final String? cover;
  final bool titleOnCover;
  const GiftDialog({super.key, required this.name, required this.mb, required this.big, required this.title, required this.pages, this.cover, this.titleOnCover = false});
  @override
  State<GiftDialog> createState() => _GiftDialogState();
}

class _GiftDialogState extends State<GiftDialog> {
  late final _name = TextEditingController(text: widget.name);
  bool _link = true;

  @override
  void dispose() {
    _name.dispose();
    super.dispose();
  }

  /// 「이렇게 가요」: the card as it will look (its top line follows the name field) and the three things that go.
  Widget _preview() => Container(
        key: const ValueKey('gift-preview'),
        margin: const EdgeInsets.only(top: 4),
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(color: C.card, border: Border.all(color: C.line), borderRadius: BorderRadius.circular(14)),
        child: Row(children: [
          ListenableBuilder(
            listenable: _name,
            builder: (_, _) => Container(
              width: 80,
              height: 100,
              clipBehavior: Clip.antiAlias,
              decoration: BoxDecoration(borderRadius: BorderRadius.circular(3), boxShadow: const [BoxShadow(color: Color(0x30281A0A), blurRadius: 6, offset: Offset(0, 2))]),
              child: FittedBox(
                  child: GiftCard(giver: _name.text.trim().isEmpty ? null : _name.text.trim(), title: widget.title, pages: widget.pages, cover: _coverProvider(widget.cover), titleOnCover: widget.titleOnCover)),
            ),
          ),
          const SizedBox(width: 14),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text('이렇게 가요', style: ui(13, w: FontWeight.w800, color: C.oak2)),
              const SizedBox(height: 6),
              Text('1  표지 카드', style: ui(13, color: C.body, h: 1.5)),
              Text('2  책 파일 약 ${fmtInt(widget.mb)}MB', style: ui(13, color: C.body, h: 1.5)),
              Text('3  받는 법 안내 글', style: ui(13, color: C.body, h: 1.5)),
            ]),
          ),
        ]),
      );

  @override
  Widget build(BuildContext context) => AlertDialog(
        backgroundColor: C.paper,
        title: Text('책 선물하기', style: ui(17, w: FontWeight.w800)),
        content: SingleChildScrollView(child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('책을 파일 하나로 묶어 보내요. 받는 사람도 여행 한 권 앱이 있어야 열 수 있어요. 서버를 거치지 않아요.', style: ui(13, color: C.body, h: 1.45)),
          const SizedBox(height: 10),
          TextField(
            key: const ValueKey('gift-name'),
            controller: _name,
            maxLength: 20,
            decoration: const InputDecoration(labelText: '보내는 사람 이름 (선택)', counterText: ''),
          ),
          _preview(),
          CheckboxListTile(
            key: const ValueKey('gift-link'),
            value: _link,
            onChanged: (v) => setState(() => _link = v ?? false),
            dense: true,
            contentPadding: EdgeInsets.zero,
            controlAffinity: ListTileControlAffinity.leading,
            title: Text('앱 설치 링크도 같이 보내기', style: ui(13.5, color: C.body)),
            subtitle: Text('안내 글 끝에 붙여요', style: ui(11.5, color: C.ink2)),
          ),
          if (widget.big)
            Padding(padding: const EdgeInsets.only(top: 6), child: Text('200MB가 넘어서 메신저로 보내기 어려울 수 있어요. 사진을 작게 줄여 보낼 수 있어요.', style: ui(12.5, color: const Color(0xFFA3261B), h: 1.4))),
        ])),
        actions: [
          TextButton(onPressed: () => Navigator.of(context).pop((_Send.cancel, _name.text, _link)), child: const Text('취소')),
          if (widget.big) TextButton(onPressed: () => Navigator.of(context).pop((_Send.small, _name.text, _link)), child: const Text('작게 만들어 보내기')),
          TextButton(onPressed: () => Navigator.of(context).pop((_Send.asIs, _name.text, _link)), child: Text(widget.big ? '그대로 보내기' : '보내기')),
        ],
      );
}
