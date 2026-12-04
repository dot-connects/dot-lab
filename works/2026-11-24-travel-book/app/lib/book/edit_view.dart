// 다듬기's page: the book runtime showing one page of the working copy, in the step's edit mode. A new version
// re-renders the book (colour, font, size, photos); a new page or mode only moves the runtime to it.
import 'dart:convert';

import 'package:flutter/foundation.dart' show ValueListenable;
import 'package:flutter/services.dart' show HapticFeedback;

import 'package:flutter_inappwebview/flutter_inappwebview.dart';
import 'package:material_ui/material_ui.dart';

import '../core/models.dart' show FreeFrame;
import '../ui/edit_screen.dart';
import 'font_store.dart';
import 'web_view.dart';

class EditWebView extends StatefulWidget {
  final Map<String, Object?> Function() book; // bookJs of the working copy, read at each render
  final String booksDir;
  final EditPageArgs args;
  final EditEvents events;
  final ValueListenable<bool>? pauseVideos; // true: the page's looping clips pause (another decoder is playing)
  const EditWebView({super.key, required this.book, required this.booksDir, required this.args, required this.events, this.pauseVideos});
  @override
  State<EditWebView> createState() => _EditWebViewState();
}

class _EditWebViewState extends State<EditWebView> with WidgetsBindingObserver, PausesWhenHidden {
  InAppWebViewController? _c;
  @override
  InAppWebViewController? get web => _c;
  bool _loaded = false;
  int _drawn = -1; // the version the runtime holds
  Future<void> _queue = Future.value();

  @override
  void initState() {
    super.initState();
    widget.pauseVideos?.addListener(_pauseClips);
    fontStore?.changed.addListener(_fontArrived);
  }

  @override
  void dispose() {
    widget.pauseVideos?.removeListener(_pauseClips);
    fontStore?.changed.removeListener(_fontArrived);
    super.dispose();
  }

  void _fontArrived() {
    _drawn = -1; // draw the book again, now with the font that arrived
    _sync();
  }

  void _pauseClips() {
    final on = widget.pauseVideos!.value;
    _c?.evaluateJavascript(source: "document.querySelectorAll('video').forEach(v => " + (on ? "v.pause()" : "v.play().catch(() => {})") + ');');
  }

  /// One sync at a time, each reading the newest args when it runs: a page turned during a slow render ends on
  /// the page the app shows, never on the one the render started with.
  void _sync() => _queue = _queue.then((_) => _run()).catchError((Object _) {});

  Future<void> _run() async {
    final c = _c;
    if (c == null || !_loaded || !mounted) return;
    while (widget.args.version != _drawn) {
      _drawn = widget.args.version;
      // the page to land on goes with the render: the new pages swap in already on it (no flash of the cover)
      await c.callAsyncJavaScript(functionBody: 'await window.renderBook(${jsonEncode(widget.book())}, {page: ${widget.args.page}});');
      if (!mounted) return;
    }
    final a = widget.args;
    await c.callAsyncJavaScript(functionBody: 'await window.showPage(${a.page}); window.editMode("${a.mode.name}", ${a.page}, ${a.slot});');
  }

  @override
  void didUpdateWidget(EditWebView old) {
    super.didUpdateWidget(old);
    final a = widget.args, o = old.args;
    if (a.version != o.version || a.page != o.page || a.mode != o.mode || a.slot != o.slot) _sync();
    final cmd = a.cmd;
    if (cmd != null && cmd.seq != o.cmd?.seq) _queue = _queue.then((_) => _text(a.page, cmd)).catchError((Object _) {});
    final act = a.act;
    if (act != null && act.seq != o.act?.seq) {
      final js = switch (act.name) { PageActName.fit => 'window.fitBook();', PageActName.back => 'window.frameBack();' };
      _queue = _queue.then((_) => _c?.evaluateJavascript(source: js)).catchError((Object _) {});
    }
  }

  /// A word being typed: focus it, show what is typed so far, or let go (the page's words are tapped, typed in Flutter's field).
  Future<void> _text(int page, TextCmd c) async {
    final k = jsonEncode(c.key), v = jsonEncode(c.value);
    final js = c.key == null ? 'window.blurText();' : c.value == null ? 'window.focusText($page, $k);' : 'window.liveText($page, $k, $v);';
    await _c?.evaluateJavascript(source: js);
  }

  Map<String, Object?> _arg(List<dynamic> args) => args.isNotEmpty && args.first is Map ? (args.first as Map).cast<String, Object?>() : const {};

  @override
  Widget build(BuildContext context) => InAppWebView(
        initialUrlRequest: URLRequest(url: WebUri(bookIndex)),
        initialSettings: bookSettings(widget.booksDir),
        onWebViewCreated: (c) {
          _c = c;
          c.addJavaScriptHandler(handlerName: 'text', callback: (a) {
            final m = _arg(a);
            widget.events.onText(m['page'] as int, m['key'] as String, m['value'] as String);
          });
          c.addJavaScriptHandler(handlerName: 'edit', callback: (a) {
            final m = _arg(a);
            widget.events.onEdit(m['page'] as int, m['key'] as String, m['value'] as String, [for (final k in m['keys'] as List) k as String]);
          });
          c.addJavaScriptHandler(handlerName: 'fields', callback: (a) {
            final m = _arg(a);
            widget.events.onFields(m['page'] as int, [for (final k in m['keys'] as List) k as String]);
          });
          c.addJavaScriptHandler(handlerName: 'slot', callback: (a) {
            final m = _arg(a);
            widget.events.onSlot(m['page'] as int, m['slot'] as int);
          });
          c.addJavaScriptHandler(handlerName: 'crop', callback: (a) {
            final m = _arg(a);
            widget.events.onCrop(m['page'] as int, m['slot'] as int, m['pos'] as String);
          });
          // 틀: frames placed by hand (one or several at once), the selected frame, the page's zoom, a snap's tick
          c.addJavaScriptHandler(handlerName: 'frames', callback: (a) {
            final m = _arg(a);
            final Map<String, FreeFrame> fs;
            try {
              fs = {for (final e in (m['frames'] as Map).entries) e.key as String: FreeFrame.fromJson((e.value as Map).cast<String, dynamic>())};
            } catch (_) {
              return; // a frame the app cannot read is not kept
            }
            widget.events.onFrames?.call(m['page'] as int, fs);
          });
          c.addJavaScriptHandler(handlerName: 'frameSel', callback: (a) {
            final m = _arg(a);
            widget.events.onFrameSel?.call(m['page'] as int, m['key'] as String?, m['text'] == true);
          });
          c.addJavaScriptHandler(handlerName: 'zoom', callback: (a) => widget.events.onZoom?.call((_arg(a)['k'] as num? ?? 1).toDouble()));
          c.addJavaScriptHandler(handlerName: 'haptic', callback: (_) => HapticFeedback.lightImpact());
          c.addJavaScriptHandler(handlerName: 'rendered', callback: (a) {
            final paper = _arg(a)['coverPaper'];
            if (paper is bool) widget.events.onCoverPaper(paper);
          });
        },
        onLoadStop: (c, _) async {
          _loaded = true;
          _drawn = -1;
          _sync();
        },
      );
}
