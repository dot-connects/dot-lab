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
      setState(() => _edit = BookEdit(widget.book, defs)); // the copy is made first: this open is still the full one
      // the one full 다듬기 is used up by opening it: from the next time on this book is in the limited mode
      if (consumeFullEdit(widget.book)) widget.app.store.save(widget.book);
    });
  }

  Future<void> _save() async {
    final e = _edit!;
    try {
      // saved first as a copy: the book the app holds changes only once the file is written
      final out = BookEdit.copyBook(widget.book);
      e.applyTo(out);
      // a video whose range changed is cut again (before the book is saved: a failed cut keeps the still frame)
      if (e.trimmed.isNotEmpty) await widget.app.pipe.recutClips(out, e.trimmed);
      await widget.app.store.save(out);
      e.applyTo(widget.book);
      if (mounted) Navigator.of(context).pop(true);
    } catch (_) {
      if (mounted) toast(context, '저장하지 못했어요. 다시 해 주세요');
    }
  }

  /// 표지 step: every cover design drawn by the book runtime with this book's photo, words, colour and font.
  Future<List<Uint8List>> _coverShots(List<PageSpec> covers) async {
    final e = _edit!;
    final js = {...bookJs(e.b), 'pages': [for (final c in covers) c.toJson()]}..remove('lockedFrom');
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
