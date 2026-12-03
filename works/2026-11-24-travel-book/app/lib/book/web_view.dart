// The book runtime (assets/book/index.html + book.js) in a WebView, for BookView's page slot.
// Flutter assets are served from https://appassets.androidplatform.net/assets/flutter_assets/..., the book's own
// image/video files from /books/<id>/... (InternalStoragePathHandler over <app documents>/books).
import 'dart:convert';
import 'dart:io';

import 'package:flutter_inappwebview/flutter_inappwebview.dart';
import 'package:material_ui/material_ui.dart';

import 'font_store.dart';

const _origin = 'https://appassets.androidplatform.net';
const bookIndex = '$_origin/assets/flutter_assets/assets/book/index.html';

/// The runtime's WebView settings (also the headless one that exports pages).
InAppWebViewSettings bookSettings(String booksDir) => InAppWebViewSettings(
      webViewAssetLoader: WebViewAssetLoader(pathHandlers: [
        AssetsPathHandler(path: '/assets/'),
        InternalStoragePathHandler(path: '/books/', directory: booksDir),
        // the downloaded fonts (font_store.dart), a sibling folder of the books
        InternalStoragePathHandler(path: '/fonts/', directory: (Directory('${Directory(booksDir).parent.path}/fonts')..createSync(recursive: true)).path),
      ]),
      mediaPlaybackRequiresUserGesture: false,
      allowFileAccess: false,
      transparentBackground: true,
      supportZoom: false,
    );

/// A WebView that stops (video, timers, drawing) while its screen is covered by another route or the app is in the
/// background: a book's looping clips kept decoding under the export / 다듬기 screens and with the phone locked.
mixin PausesWhenHidden<T extends StatefulWidget> on State<T>, WidgetsBindingObserver {
  InAppWebViewController? get web;
  bool _paused = false, _covered = false;
  AppLifecycleState _life = AppLifecycleState.resumed;

  void _apply() {
    final c = web, p = _covered || _life != AppLifecycleState.resumed;
    if (c == null || p == _paused) return;
    _paused = p;
    p ? c.pause() : c.resume();
  }

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _covered = !TickerMode.valuesOf(context).enabled; // routes under an opaque one run with tickers off
    _apply();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    _life = state;
    _apply();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }
}

class BookWebView extends StatefulWidget {
  final Map<String, Object?> book; // bookJs(book)
  final String booksDir; // <app documents>/books
  final int version; // bump to re-render after an edit
  final ValueChanged<int> onLongPress; // page index
  final bool spread; // two pages side by side (an open book) instead of one
  final VoidCallback? onTapMiddle; // a tap in the middle third: show / hide the bars
  final void Function(String label, int total)? onPage; // the page(s) on screen: "표지", "3", "3–4"
  const BookWebView(
      {super.key,
      required this.book,
      required this.booksDir,
      this.version = 0,
      required this.onLongPress,
      this.spread = false,
      this.onTapMiddle,
      this.onPage});
  @override
  State<BookWebView> createState() => _BookWebViewState();
}

class _BookWebViewState extends State<BookWebView> with WidgetsBindingObserver, PausesWhenHidden {
  InAppWebViewController? _c;
  @override
  InAppWebViewController? get web => _c;
  bool _loaded = false;

  @override
  void initState() {
    super.initState();
    fontStore?.changed.addListener(_render); // a font that was still downloading has arrived: draw again with it
  }

  @override
  void dispose() {
    fontStore?.changed.removeListener(_render);
    super.dispose();
  }

  Future<void> _render() async {
    if (_c == null || !_loaded) return;
    fontStore?.forBook(widget.book);
    await _c!.evaluateJavascript(source: 'window.renderBook(${jsonEncode(widget.book)}, {spread: ${widget.spread}, reader: true})');
  }

  @override
  void didUpdateWidget(BookWebView old) {
    super.didUpdateWidget(old);
    if (old.version != widget.version || old.spread != widget.spread) _render();
  }

  @override
  Widget build(BuildContext context) => InAppWebView(
        initialUrlRequest: URLRequest(url: WebUri(bookIndex)),
        initialSettings: bookSettings(widget.booksDir),
        onWebViewCreated: (c) {
          _c = c;
          c.addJavaScriptHandler(
            handlerName: 'longPress',
            callback: (args) {
              final page = args.isNotEmpty && args.first is Map ? (args.first as Map)['page'] : null;
              if (page is int) widget.onLongPress(page);
            },
          );
          c.addJavaScriptHandler(handlerName: 'tapMiddle', callback: (_) => widget.onTapMiddle?.call());
          c.addJavaScriptHandler(
            handlerName: 'page',
            callback: (args) {
              final m = args.isNotEmpty && args.first is Map ? args.first as Map : const {};
              final label = m['label'], total = m['total'];
              if (label is String && total is int) widget.onPage?.call(label, total);
            },
          );
        },
        onLoadStop: (c, _) async {
          _loaded = true;
          await _render();
        },
      );
}
