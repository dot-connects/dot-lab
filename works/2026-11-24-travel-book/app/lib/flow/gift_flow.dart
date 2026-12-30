// 책 선물하기 / 선물 받기 by code (mockup r48, docs/gift-code-api.md). core/tbook.dart has the file format and the checks,
// core/gift_code.dart the code and the message, ai/gift_client.dart the Worker calls.
import 'dart:async';
import 'dart:io';

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';

import '../ai/gift_client.dart';
import '../book/font_store.dart';
import '../book/shelf_of.dart';
import '../core/book.dart';
import '../core/gift_code.dart';
import '../core/tbook.dart';
import '../ui/gift_arrival.dart';
import '../ui/gift_screens.dart';
import '../ui/tokens.dart';
import 'app.dart';

enum _Send { cancel, asIs, small }

typedef _Made = ({String code, DateTime expires});

/// [책 선물하기]: asks for an optional name and, over [tbookWarnBytes], offers a smaller book; packs the book, uploads it
/// (s2) and shows the code (s3a). Only a received (unlocked) book that is not itself a gift can go.
Future<void> giftBook(BuildContext context, App app, Book b) async {
  if (!b.unlocked || !b.written) return toast(context, '받기를 마친 책만 선물할 수 있어요');
  if (b.gifted) return toast(context, '선물 받은 책은 다시 선물할 수 없어요');
  final bytes = await tbookSize(b, app.store.dir(b.id));
  if (!context.mounted) return;
  final big = bytes > tbookWarnBytes, mb = (bytes / 1048576).ceil();
  final shelf = shelfOf(b, app.booksDir);
  final cover = shelf.cover == null || shelf.cover!.startsWith('gallery:') ? null : shelf.cover!;
  final plain = cover != null && !shelf.coverIsPage; // a plain photo: the title is written on it
  final answer = await showDialog<(_Send, String)>(
      context: context, builder: (c) => GiftDialog(name: app.prefs.giverName, mb: mb, big: big, title: b.title, cover: cover, titleOnCover: plain));
  final choice = answer?.$1, giver = answer?.$2.trim() ?? '';
  if (choice == null || choice == _Send.cancel || !context.mounted) return;
  app.prefs
    ..giverName = giver
    ..save();
  try {
    final dir = Directory('${(await getTemporaryDirectory()).path}/gift');
    if (await dir.exists()) await dir.delete(recursive: true); // an earlier gift's file
    if (!context.mounted) return;
    final file = await busy(context, () => packTbook(book: b, bookDir: app.store.dir(b.id), out: File('${dir.path}/${b.id}.tbook'), giver: giver, shrink: choice == _Send.small),
        label: '책을 올릴 준비를 하는 중이에요');
    if (await file.length() > tbookMaxFile) throw const TbookError('책이 너무 커요 (600MB까지). 작게 만들어 보내 주세요');
    if (!context.mounted) return;
    final r = await showDialog<Object?>(
        context: context,
        barrierDismissible: false,
        builder: (_) => GiftUploadDialog<_Made>(
            title: b.title,
            pages: b.pages.length,
            cover: cover,
            titleOnCover: plain,
            cancelled: const GiftError('cancel'),
            run: (onProgress, cancelled) => app.gifts.upload(file, title: b.title, giver: giver, onProgress: onProgress, cancelled: cancelled)));
    if (!context.mounted) return;
    if (r is! _Made) {
      final kind = r is GiftError ? r.kind : 'server';
      if (kind != 'cancel') toast(context, kind == 'net' ? '인터넷에 연결되지 않아 책을 올리지 못했어요' : '책을 올리지 못했어요. 잠시 뒤에 다시 해 주세요');
      return;
    }
    app.prefs
      ..giftCodes.add(r.code) // the sender's own code on the clipboard is never offered back
      ..save();
    await Navigator.of(context).push(MaterialPageRoute<void>(
        builder: (c) => GiftCodeScreen(
              giver: giver,
              title: b.title,
              pages: b.pages.length,
              cover: cover,
              titleOnCover: plain,
              code: r.code,
              expires: r.expires,
              onClose: Navigator.of(c).pop,
              onShare: () => SharePlus.instance.share(ShareParams(text: giftMessage(title: b.title, code: r.code, expires: r.expires))),
              onCopy: () async {
                await Clipboard.setData(ClipboardData(text: showGiftCode(r.code)));
                if (c.mounted) toast(c, '코드를 복사했어요');
              },
            )));
  } on TbookError catch (e) {
    if (context.mounted) toast(context, e.message);
  } catch (_) {
    if (context.mounted) toast(context, '책을 묶지 못했어요. 저장 공간을 확인해 주세요');
  }
}

/// [선물 받기]: the code screen ([code] from the clipboard is looked up at once), then the download, check and shelving
/// on the arrival screen. Returns the book when the person taps [펼쳐 보기] (or picks 있는 책 열기), else null.
Future<Book?> receiveGift(BuildContext context, App app, {String? code}) async {
  final found = await Navigator.of(context).push<(String, GiftFound)>(MaterialPageRoute(
      builder: (_) => GiftReceiveScreen<(String, GiftFound)>(
          initial: code, find: (c) async => (c, await app.gifts.find(c)), errorKind: (e) => e is GiftError ? e.kind : 'server')));
  if (found == null || !context.mounted) return null;
  final file = File('${(await getTemporaryDirectory()).path}/gift-in/${found.$1}.tbook');
  if (!context.mounted) return null;
  final r = await Navigator.of(context).push<Object?>(MaterialPageRoute(builder: (_) => _Arrival(app: app, code: found.$1, found: found.$2, file: file)));
  try {
    if (await file.exists()) await file.delete();
  } catch (_) {}
  if (r is Book) return r;
  if (r == null || !context.mounted) return null;
  if (r is TbookError) {
    await _sorry(context, r.message);
  } else if (r is GiftError) {
    final (why, next) = r.kind == 'net' ? ('책을 받는 중에 인터넷이 끊겼어요', '연결을 확인한 뒤 선물 코드를 다시 넣어 주세요.') : giftErrorLines(r.kind);
    await _sorry(context, why, next: next);
  } else {
    await _sorry(context, '책을 열지 못했어요');
  }
  return null;
}

/// r5 and then r39 e2-e3: downloads, checks, asks about a duplicate, shelves. Closes with the book ([펼쳐 보기] or the
/// one already there), null (dismissed), or the error that stopped it.
class _Arrival extends StatefulWidget {
  final App app;
  final String code;
  final GiftFound found;
  final File file;
  const _Arrival({required this.app, required this.code, required this.found, required this.file});
  @override
  State<_Arrival> createState() => _ArrivalState();
}

class _ArrivalState extends State<_Arrival> {
  int _got = 0;
  TbookInfo? _info; // once downloaded
  double _shelving = 0;
  Book? _book;

  @override
  void initState() {
    super.initState();
    _run();
  }

  Future<void> _run() async {
    final app = widget.app;
    Object? out;
    try {
      await app.gifts.download(widget.code, widget.file, onProgress: (g, _) => mounted ? setState(() => _got = g) : null);
      final info = await peekTbook(widget.file);
      if (!mounted) return;
      setState(() => _info = info);
      final dup = findGiftDuplicate(await app.store.all(), info.bookId);
      if (dup != null && mounted) {
        final openIt = await _askDuplicate(context, app, dup);
        if (openIt != false) {
          if (mounted) Navigator.of(context).pop(openIt == true ? dup : null);
          return;
        }
      }
      final b = await importTbook(
          file: widget.file, booksRoot: app.store.root, newId: app.pipe.newId(), onProgress: (v) => mounted ? setState(() => _shelving = v) : null);
      app.shelfChanged.value++;
      unawaited(fontStore?.prefetchAll()); // the fonts a gifted book may use
      if (mounted) setState(() => _book = b);
      return;
    } catch (e) {
      out = e;
    }
    if (mounted) Navigator.of(context).pop(out);
  }

  String _day(DateTime d) => '${d.month}.${d.day}';

  @override
  Widget build(BuildContext context) {
    final g = widget.found, i = _info, b = _book;
    final total = i?.bytes ?? g.size, mb = (total / 1048576).ceil();
    final meta = b != null
        ? '${b.title} · ${b.pages.length}쪽 · ${_day(b.from)}–${_day(b.to)}'
        : i != null
            ? '${i.title} · ${i.pages}쪽 · ${mb}MB'
            : '${g.title} · ${mb}MB'; // the page count is known once the file is here
    final cover = b == null ? null : shelfOf(b, widget.app.booksDir).cover;
    final downloading = i == null;
    return PopScope(
      canPop: b != null,
      child: GiftArrivalScreen(
        giver: i?.giver ?? g.giver,
        title: i?.title ?? g.title,
        meta: meta,
        cover: cover != null && File(cover).existsSync() ? cover : null,
        progress: b != null ? 1 : downloading ? (total == 0 ? 0 : _got / total) : _shelving,
        got: downloading ? _got : null,
        total: downloading ? total : null,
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
        : '보낸 사람에게 한 번 더 선물해 달라고 해 주세요.';

Future<void> _sorry(BuildContext context, String why, {String? next}) {
  final n = next ?? giftNextStep(why);
  return showDialog<void>(
    context: context,
    builder: (c) => AlertDialog(
      backgroundColor: C.paper,
      title: Text('책을 열 수 없어요', style: ui(18, w: FontWeight.w800)),
      content: Text(n.isEmpty ? why : '$why\n$n', style: ui(14, color: C.body, h: 1.5)),
      actions: [TextButton(onPressed: () => Navigator.of(c).pop(), child: const Text('확인'))],
    ),
  );
}

/// s1: the name field, the cover and 「이렇게 가요」, the 7-day note. It owns its name field (disposed with the dialog,
/// after its closing animation) and answers with what to send and the name.
class GiftDialog extends StatefulWidget {
  final String name;
  final int mb;
  final bool big;
  final String title;
  final String? cover;
  final bool titleOnCover;
  const GiftDialog({super.key, required this.name, required this.mb, required this.big, required this.title, this.cover, this.titleOnCover = false});
  @override
  State<GiftDialog> createState() => _GiftDialogState();
}

class _GiftDialogState extends State<GiftDialog> {
  late final _name = TextEditingController(text: widget.name);

  @override
  void dispose() {
    _name.dispose();
    super.dispose();
  }

  Widget _step(String n, String t, [String? small]) => Padding(
        padding: const EdgeInsets.only(top: 6),
        child: Row(children: [
          SizedBox(width: 18, child: Text(n, style: ui(13.5, w: FontWeight.w700, color: C.body))),
          Expanded(
              child: Text.rich(TextSpan(children: [
            TextSpan(text: t, style: ui(13.5, color: C.body)),
            if (small != null) TextSpan(text: '  $small', style: ui(12.5, color: C.ink2)),
          ]))),
        ]),
      );

  Widget _preview() => Container(
        key: const ValueKey('gift-preview'),
        margin: const EdgeInsets.only(top: 16),
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(color: C.card, border: Border.all(color: C.line), borderRadius: BorderRadius.circular(14)),
        child: Row(children: [
          GiftCover(cover: widget.cover, title: widget.title, titleOnCover: widget.titleOnCover, w: 60, h: 80),
          const SizedBox(width: 14),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text('이렇게 가요', style: ui(13.5, w: FontWeight.w800, color: C.oak2)),
              _step('1', '책 올리기', '약 ${fmtInt(widget.mb)}MB'),
              _step('2', '선물 코드 만들기'),
              _step('3', '코드가 담긴 글 보내기'),
            ]),
          ),
        ]),
      );

  @override
  Widget build(BuildContext context) => AlertDialog(
        backgroundColor: C.paper,
        insetPadding: const EdgeInsets.symmetric(horizontal: 22, vertical: 24), // the three steps fit on one line each
        title: Text('책 선물하기', style: ui(17, w: FontWeight.w800)),
        content: SingleChildScrollView(
            child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(kw('책을 올려 두고 선물 코드를 만들어요. 코드를 받은 사람이 여행 한 권 앱에서 책을 받아요.'), style: ui(13, color: C.body, h: 1.5)),
          const SizedBox(height: 10),
          TextField(
            key: const ValueKey('gift-name'),
            controller: _name,
            maxLength: 20,
            decoration: const InputDecoration(labelText: '보내는 사람 이름 (선택)', counterText: ''),
          ),
          _preview(),
          const SizedBox(height: 12),
          Text('올린 책은 7일 뒤에 서버에서 지워져요.', style: ui(12.5, color: C.ink2, h: 1.4)),
          if (widget.big)
            Padding(
                padding: const EdgeInsets.only(top: 6),
                child: Text(kw('200MB가 넘어서 올리는 데 오래 걸릴 수 있어요. 사진을 작게 줄여 보낼 수 있어요.'), style: ui(12.5, color: const Color(0xFFA3261B), h: 1.4))),
        ])),
        actions: [
          TextButton(onPressed: () => Navigator.of(context).pop((_Send.cancel, _name.text)), child: const Text('취소')),
          if (widget.big) TextButton(onPressed: () => Navigator.of(context).pop((_Send.small, _name.text)), child: const Text('작게 만들어 보내기')),
          TextButton(onPressed: () => Navigator.of(context).pop((_Send.asIs, _name.text)), child: Text(widget.big ? '그대로 보내기' : '코드 만들기')),
        ],
      );
}
