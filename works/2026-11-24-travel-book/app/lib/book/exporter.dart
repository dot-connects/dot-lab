// Export (mockup exp B): each page rendered alone in a headless WebView (the book runtime's export mode) and saved as a
// JPG in the cache; from there to the gallery album "여행 한 권", a PDF, or the share sheet. Nothing leaves the phone
// unless the person shares it.
import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter_inappwebview/flutter_inappwebview.dart';
import 'package:material_ui/material_ui.dart';
import 'package:path_provider/path_provider.dart';
import 'package:pdf/pdf.dart';
import 'package:pdf/widgets.dart' as pw;
import 'package:photo_manager/photo_manager.dart';
import 'package:share_plus/share_plus.dart';

import '../device/gallery.dart' show savedPages;
import 'web_view.dart';

const album = savedPages;
const _width = 420.0; // logical px; the phone's pixel ratio makes it ~1100 px wide

/// Pixels across a page for paper: A5 at 300 dpi, a 20 cm square at 250 (the same number of pixels, about 16 MB a page).
const printPx = {'a5': 1750, 'phone': 1750, 'square': 2000};
/// How wide the PDF's page is, in mm.
const pageMm = {'square': 200.0};

/// A safe file name from a book title.
String fileTitle(String t) {
  final s = t.replaceAll(RegExp(r'[\\/:*?"<>|\n]'), ' ').trim();
  return s.isEmpty ? '여행' : s;
}

class BookExporter {
  final String booksDir;
  BookExporter(this.booksDir);

  /// Renders every page to `<cache>/export/<id>/p<n>.jpg`, yielding (n, path) as each one is ready.
  /// [dir] is the cache folder under temp: `export` (emptied at every start) or `preview` (kept up to 7 days).
  Stream<(int, String)> render(String id, Map<String, Object?> bookJs, int pages, {String dir = 'export', double width = _width}) async* {
    final out = Directory('${(await getTemporaryDirectory()).path}/$dir/$id');
    if (out.existsSync()) out.deleteSync(recursive: true);
    out.createSync(recursive: true);
    final loaded = Completer<void>();
    final web = HeadlessInAppWebView(
      initialUrlRequest: URLRequest(url: WebUri(bookIndex)),
      initialSettings: bookSettings(booksDir),
      initialSize: Size(width, width * 2),
      onLoadStop: (_, _) {
        if (!loaded.isCompleted) loaded.complete();
      },
    );
    try {
      await web.run();
      await loaded.future;
      final c = web.webViewController!;
      await c.callAsyncJavaScript(functionBody: 'await window.renderBook(${jsonEncode(bookJs)}, {exportMode: true});');
      // the viewport becomes exactly one page, so the screenshot is the page
      await c.callAsyncJavaScript(functionBody: 'await window.showPage(0);');
      final h = (await c.evaluateJavascript(source: "document.querySelector('.pg').getBoundingClientRect().height") as num).toDouble();
      await web.setSize(Size(width, h.floorToDouble()));
      for (var n = 0; n < pages; n++) {
        await c.callAsyncJavaScript(functionBody: 'await window.showPage($n);');
        final jpg = await c.takeScreenshot(
            screenshotConfiguration: ScreenshotConfiguration(compressFormat: CompressFormat.JPEG, quality: 90));
        if (jpg == null) throw StateError('screenshot');
        final f = File('${out.path}/p${n + 1}.jpg')..writeAsBytesSync(jpg);
        yield (n, f.path);
      }
    } finally {
      await web.dispose();
    }
  }

  /// The theme's own cover (page 1) as `<books>/<id>/cover-<ms>.jpg`, for the shelf (operator 11-29: it showed the bare
  /// photo). A new name each time, so the image cache never shows an old one; older snapshots are deleted.
  Future<String?> renderCover(String id, Map<String, Object?> bookJs) async {
    final dir = Directory('$booksDir/$id');
    if (!dir.existsSync()) return null;
    String? out;
    await for (final (_, path) in render('cover-$id', bookJs, 1)) {
      final f = File('${dir.path}/cover-${DateTime.now().millisecondsSinceEpoch}.jpg');
      File(path).copySync(f.path);
      out = f.path;
    }
    for (final old in coverShots(dir.path)) {
      if (old.path != out) old.deleteSync();
    }
    return out;
  }

  /// Saves the page images into the gallery album; [tick] after each one.
  Future<void> toGallery(List<String> paths, String title, void Function(int done) tick) async {
    final name = fileTitle(title);
    for (final (i, p) in paths.indexed) {
      await PhotoManager.editor.saveImageWithPath(p, title: '$name ${i + 1}.jpg', relativePath: 'Pictures/$album');
      tick(i + 1);
    }
  }

  /// One PDF page per image, [mm] wide (A5's width) at the page's own ratio, no margin.
  // ponytail: images on paper, not re-laid out per print format; a real print size needs the runtime to lay out A5.
  Future<String> toPdf(List<String> paths, String title, void Function(int done) tick, {double mm = 148}) async {
    final doc = pw.Document(title: title);
    final w = mm * PdfPageFormat.mm;
    for (final (i, p) in paths.indexed) {
      final img = pw.MemoryImage(File(p).readAsBytesSync());
      final h = w * img.height! / img.width!;
      doc.addPage(pw.Page(pageFormat: PdfPageFormat(w, h), margin: pw.EdgeInsets.zero,
          build: (_) => pw.Image(img, fit: pw.BoxFit.cover)));
      tick(i + 1);
      await Future<void>.delayed(Duration.zero); // let the progress paint
    }
    final f = File('${File(paths.first).parent.path}/${fileTitle(title)}.pdf')..writeAsBytesSync(await doc.save());
    return f.path;
  }

  Future<void> share(List<String> paths, String title) =>
      SharePlus.instance.share(ShareParams(files: [for (final p in paths) XFile(p)], title: title));
}

/// Cover snapshots in a book's folder, newest first.
List<File> coverShots(String bookDir) {
  final d = Directory(bookDir);
  if (!d.existsSync()) return const [];
  return d.listSync().whereType<File>().where((f) => RegExp(r'[\\/]cover-\d+\.jpg$').hasMatch(f.path)).toList()
    ..sort((a, b) => b.path.compareTo(a.path));
}
