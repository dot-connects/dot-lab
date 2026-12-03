// 책 선물하기 / 선물받은 책 열기 (core/tbook.dart has the file format and the checks).
import 'dart:async';
import 'dart:io';

import 'package:file_picker/file_picker.dart';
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

/// Sent after the file when the giver leaves 「앱 설치 링크도 같이 보내기」 on: the receiver needs the app to open it.
const giftShareText = '여행 한 권 앱으로 열 수 있어요. 앱이 없다면 여기서 설치해 주세요: $playInstallLink';

/// [책 선물하기]: asks for an optional name and, over [tbookWarnBytes], offers a smaller file; packs the book; opens the
/// share sheet. Only a received (unlocked) book that is not itself a gift can go.
Future<void> giftBook(BuildContext context, App app, Book b) async {
  if (!b.unlocked || !b.written) return toast(context, '받기를 마친 책만 선물할 수 있어요');
  if (b.gifted) return toast(context, '선물 받은 책은 다시 선물할 수 없어요');
  final bytes = await tbookSize(app.store.dir(b.id));
  if (!context.mounted) return;
  final big = bytes > tbookWarnBytes, mb = (bytes / 1048576).ceil();
  final answer = await showDialog<(_Send, String, bool)>(context: context, builder: (c) => _GiftDialog(name: app.prefs.giverName, mb: mb, big: big));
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
    await SharePlus.instance.share(ShareParams(
        files: [XFile(file.path, mimeType: tbookMime)], title: '${b.title} · 여행 한 권', text: withLink ? giftShareText : null));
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
class _GiftDialog extends StatefulWidget {
  final String name;
  final int mb;
  final bool big;
  const _GiftDialog({required this.name, required this.mb, required this.big});
  @override
  State<_GiftDialog> createState() => _GiftDialogState();
}

class _GiftDialogState extends State<_GiftDialog> {
  late final _name = TextEditingController(text: widget.name);
  bool _link = true;

  @override
  void dispose() {
    _name.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        backgroundColor: C.paper,
        title: Text('책 선물하기', style: ui(17, w: FontWeight.w800)),
        content: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('책을 파일 하나로 묶어 보내요. 받는 사람도 여행 한 권 앱이 있어야 열 수 있어요. 서버를 거치지 않아요.', style: ui(13, color: C.body, h: 1.45)),
          const SizedBox(height: 10),
          TextField(
            key: const ValueKey('gift-name'),
            controller: _name,
            maxLength: 20,
            decoration: const InputDecoration(labelText: '보내는 사람 이름 (선택)', counterText: ''),
          ),
          CheckboxListTile(
            key: const ValueKey('gift-link'),
            value: _link,
            onChanged: (v) => setState(() => _link = v ?? false),
            dense: true,
            contentPadding: EdgeInsets.zero,
            controlAffinity: ListTileControlAffinity.leading,
            title: Text('앱 설치 링크도 같이 보내기', style: ui(13.5, color: C.body)),
            subtitle: Text('파일 다음에 메시지로 한 번 더 보내요', style: ui(11.5, color: C.ink2)),
          ),
          Text('파일 크기 약 ${fmtInt(widget.mb)}MB', style: ui(12.5, color: C.ink2)),
          if (widget.big)
            Padding(padding: const EdgeInsets.only(top: 6), child: Text('200MB가 넘어서 메신저로 보내기 어려울 수 있어요. 사진을 작게 줄여 보낼 수 있어요.', style: ui(12.5, color: const Color(0xFFA3261B), h: 1.4))),
        ]),
        actions: [
          TextButton(onPressed: () => Navigator.of(context).pop((_Send.cancel, _name.text, _link)), child: const Text('취소')),
          if (widget.big) TextButton(onPressed: () => Navigator.of(context).pop((_Send.small, _name.text, _link)), child: const Text('작게 만들어 보내기')),
          TextButton(onPressed: () => Navigator.of(context).pop((_Send.asIs, _name.text, _link)), child: Text(widget.big ? '그대로 보내기' : '보내기')),
        ],
      );
}
