// [다듬기] host: loads the theme's designs, edits a copy of the book, and only on save writes it back (pops true).
import 'dart:io';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../book/edit_view.dart';
import '../book/exporter.dart';
import '../core/book.dart';
import '../core/candidates.dart';
import '../core/edit.dart';
import '../core/models.dart' show PageSpec;
import '../pipeline.dart' show bookJs;
import '../ui/edit_screen.dart';
import '../ui/tokens.dart';
import 'app.dart';

class EditFlow extends StatefulWidget {
  final App app;
  final Book book;
  const EditFlow({super.key, required this.app, required this.book});
  @override
  State<EditFlow> createState() => _EditFlowState();
}

class _EditFlowState extends State<EditFlow> {
  BookEdit? _edit;
  final _previewing = ValueNotifier(false); // the trim preview plays: the page's own clips stay still

  @override
  void initState() {
    super.initState();
    widget.app.pipe.layouts(widget.book.theme).then((defs) {
      if (!mounted) return;
      setState(() => _edit = BookEdit(widget.book, defs));
    });
  }

  /// The first save after the confirmation ends swapping and taking out photos: said before it happens.
  Future<bool> _sure() async =>
      !widget.book.editOnce ||
      await showDialog<bool>(
            context: context,
            builder: (c) => AlertDialog(
              backgroundColor: C.paper,
              title: Text('저장할까요?', style: ui(17, w: FontWeight.w800)),
              content: Text('저장하면 사진 바꾸기와 빼기는 끝나요. 글, 색, 표지는 언제든 다시 고칠 수 있어요.', style: ui(13.5, color: C.body, h: 1.45)),
              actions: [
                TextButton(onPressed: () => Navigator.of(c).pop(false), child: const Text('더 고치기')),
                TextButton(key: const ValueKey('save-final'), onPressed: () => Navigator.of(c).pop(true), child: const Text('저장')),
              ],
            ),
          ) ==
          true;

  Future<void> _save() async {
    final e = _edit!;
    if (!e.anyChange) return Navigator.of(context).pop(false); // nothing to save: the one full mode is not spent on it
    if (!await _sure() || !mounted) return;
    try {
      // saved first as a copy: the book the app holds changes only once the file is written
      final out = BookEdit.copyBook(widget.book);
      e.applyTo(out);
      // a video whose range changed is cut again (before the book is saved: a failed cut keeps the still frame)
      if (e.trimmed.isNotEmpty) await widget.app.pipe.recutClips(out, e.trimmed);
      consumeFullEdit(out);
      await widget.app.store.save(out);
      e.applyTo(widget.book);
      consumeFullEdit(widget.book);
      if (mounted) Navigator.of(context).pop(true);
    } catch (_) {
      if (mounted) toast(context, '저장하지 못했어요. 다시 해 주세요');
    }
  }

  /// 표지 step: every cover design drawn by the book runtime with this book's photo, words, colour and font.
  Future<List<Uint8List>> _coverShots(List<PageSpec> covers) async {
    final e = _edit!;
    final js = {...bookJs(e.b), 'pages': [for (final c in covers) c.toJson()]}..remove('locked');
    final paths = [await for (final (_, p) in BookExporter(widget.app.booksDir).render('covers-${e.b.id}', js, covers.length, dir: 'preview')) p];
    return [for (final p in paths) File(p).readAsBytesSync()];
  }

  @override
  Widget build(BuildContext context) {
    final e = _edit;
    if (e == null) return const Scaffold();
    final app = widget.app;
    return EditScreen(
      edit: e,
      page: (args, events) => EditWebView(book: () => bookJs(e.b), booksDir: app.booksDir, args: args, events: events, pauseVideos: _previewing),
      onVideoPreview: (on) => _previewing.value = on,
      candidates: (id) => candidatesFor(e.b, id), // the working copy: photos already on its pages are left out
      copyMedia: (ids) => app.pipe.copyMedia(e.b, ids),
      scenes: (id) => app.pipe.framesOf(e.b, id),
      videoFile: (id) => app.pipe.videoFileOf(e.b, id),
      coverShots: _coverShots,
      onSave: _save,
      onClose: () => Navigator.of(context).pop(false),
    );
  }
}
