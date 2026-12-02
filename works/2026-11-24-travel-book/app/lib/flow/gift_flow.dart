// 책 선물하기 / 선물받은 책 열기 (core/tbook.dart has the file format and the checks).
import 'dart:async';
import 'dart:io';

import 'package:material_ui/material_ui.dart';
import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';

import '../book/font_store.dart';
import '../core/book.dart';
import '../core/tbook.dart';
import '../ui/tokens.dart';
import 'app.dart';

enum _Send { cancel, asIs, small }

/// [책 선물하기]: asks for an optional name and, over [tbookWarnBytes], offers a smaller file; packs the book; opens the
/// share sheet. Only a received (unlocked) book that is not itself a gift can go.
Future<void> giftBook(BuildContext context, App app, Book b) async {
  if (!b.unlocked || !b.written) return toast(context, '받기를 마친 책만 선물할 수 있어요');
  if (b.gifted) return toast(context, '선물 받은 책은 다시 선물할 수 없어요');
  final bytes = await tbookSize(app.store.dir(b.id));
  if (!context.mounted) return;
  final big = bytes > tbookWarnBytes, mb = (bytes / 1048576).ceil();
  final answer = await showDialog<(_Send, String)>(context: context, builder: (c) => _GiftDialog(name: app.prefs.giverName, mb: mb, big: big));
  final choice = answer?.$1, giver = answer?.$2.trim() ?? '';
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
    await SharePlus.instance.share(ShareParams(files: [XFile(file.path, mimeType: tbookMime)], title: '${b.title} · 여행 한 권'));
  } on TbookError catch (e) {
    if (context.mounted) toast(context, e.message);
  } catch (_) {
    if (context.mounted) toast(context, '책을 묶지 못했어요. 저장 공간을 확인해 주세요');
  }
}

/// A .tbook was opened: checks it, saves it as a new gifted copy, and returns it (null after telling the person why not).
Future<Book?> receiveGift(BuildContext context, App app, String path) async {
  if (path == 'toobig') {
    await _sorry(context, '책 파일이 너무 커요 (600MB까지)');
    return null;
  }
  final f = File(path);
  try {
    final b = await busy(context, () => importTbook(file: f, booksRoot: app.store.root, newId: app.pipe.newId()), label: '선물받은 책을 여는 중이에요');
    app.shelfChanged.value++;
    unawaited(fontStore?.prefetchAll()); // the fonts a gifted book may use
    if (context.mounted) toast(context, b.giftFrom == null ? '선물받은 책을 책장에 꽂았어요' : '${b.giftFrom}님이 보낸 책을 책장에 꽂았어요');
    return b;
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

Future<void> _sorry(BuildContext context, String why) => showDialog<void>(
      context: context,
      builder: (c) => AlertDialog(
        backgroundColor: C.paper,
        title: Text('책을 열 수 없어요', style: ui(17, w: FontWeight.w800)),
        content: Text(why, style: ui(13.5, color: C.body, h: 1.45)),
        actions: [TextButton(onPressed: () => Navigator.of(c).pop(), child: const Text('확인'))],
      ),
    );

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
          Text('책을 파일 하나로 묶어 보내요. 받는 사람이 앱에서 열면 자기 책장에 꽂혀요. 서버를 거치지 않아요.', style: ui(13, color: C.body, h: 1.45)),
          const SizedBox(height: 10),
          TextField(
            key: const ValueKey('gift-name'),
            controller: _name,
            maxLength: 20,
            decoration: const InputDecoration(labelText: '보내는 사람 이름 (선택)', counterText: ''),
          ),
          Text('파일 크기 약 ${fmtInt(widget.mb)}MB', style: ui(12.5, color: C.ink2)),
          if (widget.big)
            Padding(padding: const EdgeInsets.only(top: 6), child: Text('200MB가 넘어서 메신저로 보내기 어려울 수 있어요. 사진을 작게 줄여 보낼 수 있어요.', style: ui(12.5, color: const Color(0xFFA3261B), h: 1.4))),
        ]),
        actions: [
          TextButton(onPressed: () => Navigator.of(context).pop((_Send.cancel, _name.text)), child: const Text('취소')),
          if (widget.big) TextButton(onPressed: () => Navigator.of(context).pop((_Send.small, _name.text)), child: const Text('작게 만들어 보내기')),
          TextButton(onPressed: () => Navigator.of(context).pop((_Send.asIs, _name.text)), child: Text(widget.big ? '그대로 보내기' : '보내기')),
        ],
      );
}
