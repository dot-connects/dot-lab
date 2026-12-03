// 다듬기 (mockup edit-ui, operator 11-27 "원래 6단계 전부" minus 정보 줄): one decision card per step under the page
// itself. The page is the book runtime ([page] builder) so every change shows exactly as the book will look.
import 'dart:async';
import 'dart:math' as math;
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../core/edit.dart';
import '../core/models.dart';
import '../book/font_store.dart';
import 'tokens.dart';
import 'video_trim.dart';
import 'widgets.dart';

/// photo = 사진 (the photo inside its frame), frame = 틀 (the frames themselves, 자유 다듬기 r42).
enum EditMode { none, text, photo, frame }

/// What the page view shows: page [page] of the working book, edited in [mode]; [version] bumps when it must redraw.
class EditPageArgs {
  final int page, slot, version;
  final EditMode mode;
  final TextCmd? cmd; // the word being typed: focus it, show what is typed so far, or let go
  final PageAct? act; // a one-off command for the page (맞춤, 뒤로 보내기)
  const EditPageArgs(this.page, this.mode, this.slot, this.version, {this.cmd, this.act});
}

enum PageActName { fit, back }

/// [name] runs once on the page when [seq] is new.
class PageAct {
  final int seq;
  final PageActName name;
  const PageAct(this.seq, this.name);
}

/// A command for the page's words (v3: typing happens in a field above the keyboard, the page shows it live).
/// [key] null = let go; [key] with [value] null = focus that word; [key] with [value] = it now reads [value].
class TextCmd {
  final int seq;
  final String? key, value;
  const TextCmd(this.seq, this.key, [this.value]);
}

/// What the page view reports back.
class EditEvents {
  final void Function(int page, String key, String value) onText;
  final void Function(int page, int slot) onSlot;
  final void Function(int page, int slot, String pos) onCrop;
  final ValueChanged<bool> onCoverPaper; // false = the cover is all photo: its colour can't show
  final void Function(int page, String key, String value, List<String> keys) onEdit; // a word was tapped
  final void Function(int page, List<String> keys) onFields; // the words the shown page lets you edit
  final void Function(int page, Map<String, FreeFrame> frames)? onFrames; // 틀: frames placed by hand (one undo)
  final void Function(int page, String key, bool text)? onFrameSel; // 틀: the frame touched
  final ValueChanged<double>? onZoom; // the page's zoom inside the preview (1 = fits)
  const EditEvents(this.onText, this.onSlot, this.onCrop, this.onCoverPaper, this.onEdit, this.onFields, {this.onFrames, this.onFrameSel, this.onZoom});
}

/// Same rule as the runtime's whiteOn: white words when they read better on [hex] than near-black ones.
bool whiteOn(String hex) {
  double lin(int v) {
    final c = v / 255;
    return c <= .03928 ? c / 12.92 : math.pow((c + .055) / 1.055, 2.4).toDouble();
  }

  double lum(int n) => .2126 * lin(n >> 16 & 255) + .7152 * lin(n >> 8 & 255) + .0722 * lin(n & 255);
  final l = lum(int.parse(hex.substring(1), radix: 16));
  return 1.05 / (l + .05) >= (l + .05) / (lum(0x161616) + .05);
}

String _hex(Color c) => '#${(c.toARGB32() & 0xFFFFFF).toRadixString(16).padLeft(6, '0').toUpperCase()}';
Color _color(String hex) => Color(0xFF000000 | int.parse(hex.substring(1), radix: 16));

class EditScreen extends StatefulWidget {
  final BookEdit edit;
  final Widget Function(EditPageArgs args, EditEvents events) page;
  /// What can take photo id's place (core/candidates.dart candidatesFor): the same scene, then the same day.
  final ({List<Candidate> sameScene, List<Candidate> sameDay}) Function(String id) candidates;
  final Future<void> Function(Set<String> ids) copyMedia;
  final Future<void> Function() onSave;
  final VoidCallback onClose;
  final Future<List<Uint8List>> Function(String id)? scenes; // a video's scene frames (the trim strip)
  final Future<String?> Function(String id)? videoFile; // a video's own file (the trim preview)
  final ValueChanged<bool>? onVideoPreview; // the trim preview opened / closed (the page's own clips pause meanwhile)
  final Future<List<Uint8List>> Function(List<PageSpec> covers)? coverShots; // 표지: each design as an image
  const EditScreen(
      {super.key,
      this.scenes,
      this.videoFile,
      this.onVideoPreview,
      this.coverShots,
      required this.edit,
      required this.page,
      required this.candidates,
      required this.copyMedia,
      required this.onSave,
      required this.onClose});
  @override
  State<EditScreen> createState() => _EditScreenState();
}

class _EditScreenState extends State<EditScreen> {
  BookEdit get e => widget.edit;
  EditStep _step = EditStep.cover;
  final Map<EditStep, int> _at = {}; // page shown per step
  int _slot = 0, _version = 0;
  bool _swapMode = false, _coverPaper = true, _custom = false, _saving = false;
  // 사진 step: 틀 mode (move the frames) instead of the photo inside; the frame touched last; the page's zoom
  bool _frames = false, _frameText = false;
  String? _frameKey;
  double _zoom = 1;
  PageAct? _act;
  bool _colorOnPage = false; // 색: the page colour row was touched last: the preview shows an inner page, else the cover
  String? _snack;
  bool _undoable = false; // the snack's change is the one undo() takes back
  Timer? _snackOff;
  // typing (문구): the word being edited, the words of the shown page, and what to pick when the page it turned to reports its words
  ({int page, String key, List<String> keys})? _edit;
  int _pending = 0, _cmdSeq = 0; // _pending: 1 = first word of the page turned to, -1 = last
  TextCmd? _cmd;
  final _tf = TextEditingController();
  final _tfFocus = FocusNode();
  String? _coversKey; // what the cover pictures were drawn from: redrawn when the cover's words, colour or font change
  Future<List<Uint8List>>? _covers;

  void _send(String? key, [String? value]) => _cmd = TextCmd(++_cmdSeq, key, value);

  /// A short note over the bottom of the page (never pushing the page smaller); it goes by itself.
  void _note(String text, {bool undoable = false}) {
    _snack = text;
    _undoable = undoable;
    _snackOff?.cancel();
    _snackOff = Timer(const Duration(seconds: 4), () {
      if (mounted) setState(() => _snack = null);
    });
  }

  @override
  void dispose() {
    _snackOff?.cancel();
    _tf.dispose();
    _tfFocus.dispose();
    super.dispose();
  }

  List<int> get _pages {
    final ps = e.b.pages;
    return switch (_step) {
      EditStep.cover || EditStep.check => [0],
      // 색: the cover while a cover colour is being chosen, the inner pages (a page with words first) for the page colour
      EditStep.color => _colorOnPage ? [for (var i = 1; i < ps.length; i++) i] : [0],
      EditStep.type => [for (var i = 0; i < ps.length; i++) i],
      EditStep.words => [for (var i = 0; i < ps.length; i++) if (e.hasWords(i)) i],
      EditStep.photos => [for (var i = 0; i < ps.length; i++) if (ps[i].ids.isNotEmpty) i],
    };
  }

  int get _page {
    // 글자 opens on a page with body text: the cover's title does not change with the text size
    final ps = _pages,
        p = _at[_step] ?? (_step == EditStep.type || _step == EditStep.color && _colorOnPage ? ps.firstWhere((i) => i > 0 && e.hasWords(i), orElse: () => ps.first) : ps.first);
    return ps.contains(p) ? p : ps.firstWhere((x) => x >= p, orElse: () => ps.last);
  }

  EditMode get _mode => switch (_step) { EditStep.words => EditMode.text, EditStep.photos => _frames ? EditMode.frame : EditMode.photo, _ => EditMode.none };

  void _pageAct(PageActName n) => _act = PageAct((_act?.seq ?? 0) + 1, n);

  void _redraw(VoidCallback f) => setState(() {
        f();
        _version++;
      });

  void _go(EditStep s) => setState(() {
        e.forgetUndo();
        _step = s;
        _slot = 0;
        _swapMode = false;
        _snack = null;
        _edit = null;
        _pending = 0;
        _frameKey = null;
        _zoom = 1;
      });

  void _turn(int d, {int pending = 0}) {
    final ps = _pages, k = ps.indexOf(_page) + d;
    if (k < 0 || k >= ps.length) return;
    setState(() {
      _at[_step] = ps[k];
      _slot = 0;
      _swapMode = false;
      _snack = null;
      _edit = null;
      _pending = pending;
      _frameKey = null;
      _zoom = 1;
    });
  }

  void _openEdit(int page, String key, String value, List<String> keys) {
    _pending = 0;
    _tf.value = TextEditingValue(text: value, selection: TextSelection.collapsed(offset: value.length));
    setState(() => _edit = (page: page, key: key, keys: keys));
    _tfFocus.requestFocus();
  }

  void _typed(String raw) {
    final ed = _edit;
    if (ed == null) return;
    final v = raw.replaceAll(RegExp(r'\s+'), ' ');
    setState(() {
      e.setText(ed.page, ed.key, v.trim());
      _send(ed.key, v);
    });
  }

  /// 이전 글 / 다음 글: the next word of this page, else the first (last) word of the next (previous) page with words.
  void _hop(int d) {
    final ed = _edit;
    if (ed == null) return;
    final i = ed.keys.indexOf(ed.key) + d;
    if (i >= 0 && i < ed.keys.length) {
      setState(() => _send(ed.keys[i]));
    } else {
      _turn(d, pending: d);
    }
  }

  void _done() {
    _tfFocus.unfocus();
    setState(() {
      _edit = null;
      _send(null);
    });
  }

  Future<void> _save() async {
    if (_saving) return;
    setState(() => _saving = true);
    try {
      await widget.onSave();
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  Future<void> _close() async {
    if (!e.anyChange) return widget.onClose();
    final drop = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        backgroundColor: C.paper,
        content: Text('다듬은 걸 버리고 나갈까요?', style: ui(15, w: FontWeight.w600)),
        actions: [
          TextButton(onPressed: () => Navigator.of(c).pop(false), child: Text('계속 다듬기', style: ui(14, color: C.ink2))),
          TextButton(onPressed: () => Navigator.of(c).pop(true), child: Text('버리기', style: ui(14, w: FontWeight.w700))),
        ],
      ),
    );
    if (drop == true) widget.onClose();
  }

  // ----- photo step actions -----
  String _place(String id) {
    final c = e.b.pool.where((x) => x.id == id).firstOrNull;
    return c?.place ?? '사진';
  }

  /// Copies files in, then redraws whatever happened (a failed copy still leaves page and data in step).
  Future<void> _withMedia(Set<String> ids, VoidCallback after) async {
    try {
      await widget.copyMedia(ids);
    } finally {
      if (mounted) _redraw(after);
    }
  }

  Future<void> _swapTo(String id) async {
    final page = _page, slot = _slot; // the person may turn the page while the file copies
    await _withMedia({id}, () {
      e.swap(page, slot, id);
      _note('사진을 바꿨어요', undoable: true);
    });
  }

  Future<void> _remove() async {
    final page = _page, p = e.b.pages[page];
    if (_slot >= p.ids.length) return;
    final old = p.ids[_slot];
    final cs = widget.candidates(old), alts = [for (final c in [...cs.sameScene, ...cs.sameDay]) c.id];
    final before = p.ids.toSet();
    final r = e.remove(page, _slot, alts);
    if (r == RemoveResult.kept) {
      setState(() => _note('이 쪽에서는 뺄 수 없어요'));
      return;
    }
    final added = r == RemoveResult.filled ? e.b.pages[page].ids.toSet().difference(before) : <String>{};
    await _withMedia(added, () {
      _slot = 0;
      _swapMode = false;
      _note(
          switch (r) {
            RemoveResult.closedUp => '「${_place(old)}」 뺐어요 · ${p.ids.length}장 → ${p.ids.length - 1}장',
            RemoveResult.filled => '빼고 같은 날 사진으로 채웠어요',
            _ => '「${_place(old)}」 쪽을 뺐어요',
          },
          undoable: true);
    });
  }

  // ----- build -----
  static const _fieldNames = {'title': '제목', 'cap': '한 줄', 'body': '본문', 'where': '장소 · 시각', 'period': '기간', 'memo': '한마디', 'day': '날짜', 'dayline': '날', 'place': '장소', 'line': '한 줄', 'count': '쪽수'};

  @override
  Widget build(BuildContext context) {
    final last = _step == EditStep.check, ps = _pages, k = ps.indexOf(_page);
    // typing: the page takes the room above the keyboard (the runtime zooms to the words)
    final typing = MediaQuery.viewInsetsOf(context).bottom > 0;
    final avail = MediaQuery.sizeOf(context).height - MediaQuery.paddingOf(context).vertical;
    final events = EditEvents(
      (page, key, value) => setState(() => e.setText(page, key, value)),
      (page, slot) => setState(() {
        _slot = slot;
        _swapMode = false;
      }),
      // no note for a move or zoom (operator 11-27: it shrank the page); 되돌리기 takes it back
      (page, slot, pos) => setState(() => e.setCrop(page, slot, pos)),
      (paper) {
        if (paper != _coverPaper && mounted) setState(() => _coverPaper = paper);
      },
      (page, key, value, keys) {
        if (page == _page && mounted) _openEdit(page, key, value, keys);
      },
      (page, keys) {
        if (page != _page || !mounted) return;
        if (_pending != 0 && keys.isNotEmpty) {
          final key = _pending > 0 ? keys.first : keys.last;
          _pending = 0;
          setState(() => _send(key));
        }
      },
      onFrames: (page, frames) => setState(() {
        e.setFrames(page, frames);
        _note('틀을 옮겼어요', undoable: true);
      }),
      onFrameSel: (page, key, text) {
        if (page == _page && mounted) {
          setState(() {
            _frameKey = key;
            _frameText = text;
          });
        }
      },
      onZoom: (k) {
        if (mounted && k != _zoom) setState(() => _zoom = k);
      },
    );
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (did, _) {
        if (!did) _close();
      },
      child: Scaffold(
        backgroundColor: C.paper,
        body: SafeArea(
          child: Column(children: [
            _fade(typing, Column(mainAxisSize: MainAxisSize.min, children: [_topBar(last), _tabs()])),
            // keyed: the keyboard drops the bars around it, and an unkeyed Expanded would be rebuilt (WebView reload, focus lost)
            Expanded(
              key: const ValueKey('page'),
              child: Container(
                color: C.gridBg,
                child: Stack(children: [
                  Positioned.fill(child: widget.page(EditPageArgs(_page, _mode, _slot, _version, cmd: _cmd, act: _act), events)),
                  if (ps.length > 1 && !typing) ...[
                    Positioned(left: 6, top: 0, bottom: 0, child: Center(child: _round(Icons.chevron_left, k > 0 ? () => _turn(-1) : null, '이전 쪽'))),
                    Positioned(right: 6, top: 0, bottom: 0, child: Center(child: _round(Icons.chevron_right, k < ps.length - 1 ? () => _turn(1) : null, '다음 쪽'))),
                    Positioned(
                      left: 0,
                      right: 0,
                      bottom: 8,
                      child: Center(
                        child: Container(
                          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                          decoration: BoxDecoration(color: C.ink.withValues(alpha: .72), borderRadius: BorderRadius.circular(12)),
                          child: Text(_page == 0 ? '표지' : '$_page쪽 / ${e.b.pages.length - 1}', style: nm(12, color: C.paper)),
                        ),
                      ),
                    ),
                  ],
                  if (_step == EditStep.photos && !typing) Positioned(top: 8, left: 0, right: 0, child: Center(child: _modeToggle())),
                  if (_zoom > 1.01 && !typing) Positioned(left: 10, bottom: 5, child: _fitPill()),
                  if (_snack != null) Positioned(left: 0, right: 0, bottom: 34, child: _snackBar()),
                  if (!typing && _edit == null && _step != EditStep.check && e.changed(_step)) Positioned(right: 10, bottom: 5, child: _reset()),
                ]),
              ),
            ),
            if (_edit != null)
              _fieldPanel()
            else
              _fade(
                typing,
                Column(mainAxisSize: MainAxisSize.min, children: [
                  ConstrainedBox(
                    // the controls dock at the bottom; the page above gets the rest of the height
                    constraints: BoxConstraints(maxHeight: math.max(120, math.min(avail * .46, avail - 330))),
                    child: SingleChildScrollView(
                      padding: const EdgeInsets.fromLTRB(20, 12, 20, 0),
                      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: _card()),
                    ),
                  ),
                  Padding(padding: const EdgeInsets.fromLTRB(20, 10, 20, 14), child: _buttons(last)),
                ]),
              ),
          ]),
        ),
      ),
    );
  }

  /// The top bar and the controls fade and fold away while typing with the same timing as the page's zoom in book.js
  /// (320 ms in, 260 ms out; reduced motion: a 150 ms fade).
  Widget _fade(bool hide, Widget child) {
    final d = Duration(milliseconds: MediaQuery.disableAnimationsOf(context) ? 150 : hide ? 320 : 260);
    final c = hide ? const Cubic(.2, .8, .2, 1) : const Cubic(.3, 0, .2, 1);
    return IgnorePointer(
      ignoring: hide,
      child: ClipRect(
        child: AnimatedAlign(
          alignment: Alignment.topCenter,
          heightFactor: hide ? 0 : 1,
          duration: d,
          curve: c,
          child: AnimatedOpacity(opacity: hide ? 0 : 1, duration: d, curve: c, child: child),
        ),
      ),
    );
  }

  Widget _topBar(bool last) => SizedBox(
        height: 48,
        child: Row(children: [
          IconButton(onPressed: _close, tooltip: '닫기', icon: const Icon(Icons.close_rounded, size: 22, color: C.ink)),
          Expanded(child: Text('다듬기', style: ui(17, w: FontWeight.w700))),
          if (!last)
            Padding(
              padding: const EdgeInsets.only(right: 14),
              child: GestureDetector(
                onTap: _saving ? null : _save,
                child: Container(
                  height: 34,
                  padding: const EdgeInsets.symmetric(horizontal: 14),
                  alignment: Alignment.center,
                  decoration: BoxDecoration(border: Border.all(color: C.ink2, width: 1.2), borderRadius: BorderRadius.circular(17)),
                  child: Text('바로 저장', style: ui(13, w: FontWeight.w600)),
                ),
              ),
            ),
        ]),
      );

  /// The six step names are the progress bar: the current one is ink with an underline, any of them can be tapped.
  Widget _tabs() => Container(
        height: 40,
        decoration: const BoxDecoration(border: Border(bottom: BorderSide(color: C.line, width: .8))),
        child: Row(children: [
          for (final (i, n) in stepNames.indexed)
            Expanded(
              child: Semantics(
                button: true,
                selected: i == _step.index,
                label: '$n 단계',
                child: GestureDetector(
                  key: ValueKey('tab-$i'),
                  behavior: HitTestBehavior.opaque,
                  onTap: () => _go(EditStep.values[i]),
                  child: Container(
                    alignment: Alignment.center,
                    decoration: BoxDecoration(border: Border(bottom: BorderSide(color: i == _step.index ? C.ink : Colors.transparent, width: 2.5))),
                    child: Text(n, style: ui(14, w: i == _step.index ? FontWeight.w800 : FontWeight.w500, color: i == _step.index ? C.ink : C.ink2)),
                  ),
                ),
              ),
            ),
        ]),
      );

  Widget _round(IconData i, VoidCallback? onTap, String label) => Semantics(
        label: label,
        button: true,
        child: GestureDetector(
          onTap: onTap,
          child: Opacity(
            opacity: onTap == null ? .3 : 1,
            child: Container(
                width: 36, height: 36, decoration: BoxDecoration(color: C.paper.withValues(alpha: .92), shape: BoxShape.circle), child: Icon(i, size: 22, color: C.ink)),
          ),
        ),
      );

  Widget _snackBar() => Container(
        margin: const EdgeInsets.fromLTRB(12, 0, 12, 10),
        padding: const EdgeInsets.fromLTRB(14, 4, 4, 4),
        decoration: BoxDecoration(color: C.ink, borderRadius: BorderRadius.circular(12)),
        child: Row(children: [
          Expanded(child: Text(_snack!, style: ui(13, color: C.paper))),
          if (_undoable && e.canUndo)
            TextButton(
              onPressed: () => _redraw(() {
                e.undo();
                _snack = null;
                _undoable = false;
                _slot = 0;
              }),
              child: Text('취소', style: ui(13, w: FontWeight.w700, color: C.oak1)),
            )
          else
            const SizedBox(height: 40),
        ]),
      );

  Widget _buttons(bool last) {
    Widget light(String label, VoidCallback onTap) => SizedBox(
        width: 84,
        child: GestureDetector(
          onTap: onTap,
          child: Container(
            height: 50,
            alignment: Alignment.center,
            decoration: BoxDecoration(color: C.tint, borderRadius: BorderRadius.circular(25)),
            child: Text(label, style: ui(15, w: FontWeight.w600)),
          ),
        ));
    // one ink button (다음 · <next step> / 저장하기); 이전 only where there is a step before
    final prev = [if (_step.index > 0) ...[light('이전', () => _go(EditStep.values[_step.index - 1])), const SizedBox(width: 8)]];
    if (last) return Row(children: [...prev, Expanded(child: Btn(_saving ? '저장하는 중…' : '저장하기', onTap: _saving ? null : _save))]);
    final next = Btn('다음 · ${stepNames[_step.index + 1]}', onTap: () => _go(EditStep.values[_step.index + 1]));
    return Row(children: [...prev, Expanded(child: next)]);
  }

  /// 되돌리기: a floating pill at the bottom-right of the preview (only when this step changed something); it takes
  /// no layout room, so the page never shrinks when it appears (r39-B).
  Widget _reset() => Semantics(
        button: true,
        label: '되돌리기',
        child: GestureDetector(
          key: const ValueKey('reset'),
          onTap: () {
            e.reset(_step);
            _withMedia(e.b.pages.first.ids.toSet(), () {
              _slot = 0;
              _note('처음대로 되돌렸어요', undoable: true);
            });
          },
          child: Container(
            height: 30,
            padding: const EdgeInsets.symmetric(horizontal: 11),
            decoration: BoxDecoration(color: C.ink.withValues(alpha: .72), borderRadius: BorderRadius.circular(15)),
            child: Row(mainAxisSize: MainAxisSize.min, children: [
              const Icon(Icons.undo_rounded, size: 15, color: C.paper),
              const SizedBox(width: 4),
              Text('되돌리기', style: ui(12.5, w: FontWeight.w600, color: C.paper)),
            ]),
          ),
        ),
      );

  /// 사진 / 틀 (mockup r42 f1-f2): what a finger on the page moves — the photo inside its frame, or the frames.
  Widget _modeToggle() {
    Widget seg(bool frames, IconData icon, String label) {
      final on = _frames == frames;
      return Semantics(
        button: true,
        selected: on,
        label: label == '틀' ? '틀 옮기기' : '사진 옮기기',
        child: GestureDetector(
          key: ValueKey(frames ? 'mode-frame' : 'mode-photo'),
          onTap: on
              ? null
              : () => setState(() {
                    _frames = frames;
                    _frameKey = null;
                    _swapMode = false;
                    _snack = null;
                  }),
          child: Container(
            height: 32,
            padding: const EdgeInsets.symmetric(horizontal: 14),
            decoration: BoxDecoration(color: on ? C.ink : Colors.transparent, borderRadius: BorderRadius.circular(16)),
            child: Row(mainAxisSize: MainAxisSize.min, children: [
              Icon(icon, size: 16, color: on ? C.paper : C.ink2),
              const SizedBox(width: 5),
              Text(label, style: ui(13.5, w: on ? FontWeight.w700 : FontWeight.w500, color: on ? C.paper : C.ink2)),
            ]),
          ),
        ),
      );
    }

    return Container(
      padding: const EdgeInsets.all(3),
      decoration: BoxDecoration(
          color: C.paper.withValues(alpha: .96), borderRadius: BorderRadius.circular(19), boxShadow: const [BoxShadow(color: Color(0x403C2814), blurRadius: 3, offset: Offset(0, 1))]),
      child: Row(mainAxisSize: MainAxisSize.min, children: [seg(false, Icons.image_outlined, '사진'), seg(true, Icons.tag, '틀')]),
    );
  }

  /// The page is zoomed inside the preview: 맞춤 fits it again (a double tap on an empty spot does too).
  Widget _fitPill() => Semantics(
        button: true,
        label: '맞춤',
        child: GestureDetector(
          key: const ValueKey('fit'),
          onTap: () => setState(() {
            _zoom = 1;
            _pageAct(PageActName.fit);
          }),
          child: Container(
            height: 30,
            padding: const EdgeInsets.fromLTRB(9, 0, 12, 0),
            decoration: BoxDecoration(color: C.paper.withValues(alpha: .94), borderRadius: BorderRadius.circular(15)),
            child: Row(mainAxisSize: MainAxisSize.min, children: [
              const Icon(Icons.fit_screen_outlined, size: 16, color: C.ink),
              const SizedBox(width: 4),
              Text('맞춤', style: ui(12.5, w: FontWeight.w700)),
              const SizedBox(width: 6),
              Text('${_zoom.toStringAsFixed(1)}×', style: nm(12, color: C.ink2)),
            ]),
          ),
        ),
      );

  List<Widget> _card() => [
        ...switch (_step) {
          EditStep.cover => _coverCard(),
          EditStep.color => _colorCard(),
          EditStep.type => _typeCard(),
          EditStep.words => _wordsCard(),
          EditStep.photos => _photoCard(),
          EditStep.check => _checkCard(),
        },
      ];

  /// 표지: a small picture of every cover design (mockup e3-1), drawn with this book's photo, title, colour and font.
  List<Widget> _coverCard() {
    final covers = e.coverLayouts, now = e.b.pages.first.layout;
    void pick(String id) {
      final hadFrames = e.b.pages.first.free.isNotEmpty && id != now;
      e.setCoverLayout(id);
      _withMedia(e.b.pages.first.ids.toSet(), () {
        if (hadFrames) _note('표지 모양을 바꿔서 옮긴 틀은 처음 자리로 돌아갔어요');
      });
    }

    final shots = widget.coverShots;
    if (shots == null || covers.isEmpty) {
      return [
        const OptLabel('표지 모양', top: 0),
        Sg([for (final (i, d) in covers.indexed) SgItem(d.id, '표지 ${i + 1}')], now, pick),
      ];
    }
    final p0 = e.b.pages.first;
    final key = [e.b.font, e.b.textSize, e.b.coverColor, p0.ids.firstOrNull, p0.crop.firstOrNull, ...p0.text.entries.map((x) => '${x.key}=${x.value}'),
      ...p0.free.entries.map((x) => '${x.key}=${x.value.toJson()}')].join('|');
    if (key != _coversKey) {
      _coversKey = key;
      _covers = shots([for (final d in covers) e.coverAs(d.id)!]);
    }
    return [
      const OptLabel('표지 모양', top: 0),
      LayoutBuilder(builder: (_, box) {
        const gap = 12.0;
        final n = covers.length, w = math.min(104.0, (box.maxWidth - gap * (n - 1)) / n), h = w * (const {'a5': 1.4142, 'square': 1.0}[e.b.opts.format] ?? 4 / 3);
        return FutureBuilder<List<Uint8List>>(
          future: _covers,
          builder: (_, snap) {
            final imgs = snap.data;
            return Row(mainAxisAlignment: MainAxisAlignment.center, children: [
              for (final (i, d) in covers.indexed) ...[
                if (i > 0) const SizedBox(width: gap),
                Semantics(
                  button: true,
                  selected: d.id == now,
                  label: '표지 ${i + 1}',
                  child: GestureDetector(
                    key: ValueKey('cover-${d.id}'),
                    onTap: () => pick(d.id),
                    child: Container(
                      width: w + 8,
                      height: h + 8,
                      padding: const EdgeInsets.all(2),
                      decoration: BoxDecoration(
                          borderRadius: BorderRadius.circular(8), border: Border.all(color: d.id == now ? C.ink : Colors.transparent, width: 2.5)),
                      child: ClipRRect(
                        borderRadius: BorderRadius.circular(3),
                        child: imgs != null && i < imgs.length
                            ? Image.memory(imgs[i], fit: BoxFit.cover, gaplessPlayback: true)
                            : snap.hasError
                                ? Container(color: C.card, alignment: Alignment.center, child: Text('표지 ${i + 1}', style: ui(12, color: C.ink2)))
                                : Container(color: C.line.withValues(alpha: .5)),
                      ),
                    ),
                  ),
                ),
              ],
            ]);
          },
        );
      }),
    ];
  }

  String _swatchName(String? hex, List<(String?, String)> list) => [for (final (h, n) in list) if (h == hex) n].firstOrNull ?? '직접 고른 색';

  /// 색: the cover's colour and every inner page's colour. Touching a cover swatch shows the cover, touching a page swatch
  /// shows an inner page; the ink follows the colour on both. 44 px swatches in seven columns.
  List<Widget> _colorCard() {
    final c = e.b.coverColor, page = e.b.pageColor;
    Widget grid(List<Widget Function(double)> kids) => LayoutBuilder(builder: (_, box) {
          final d = math.min(44.0, (box.maxWidth - 6 * 4) / 7), gap = (box.maxWidth - 7 * d) / 6;
          return Wrap(spacing: gap, runSpacing: 8, children: [for (final k in kids) k(d)]);
        });
    return [
      OptLabel('표지 색', top: 0, note: c == null ? '테마 기본' : _swatchName(c, coverSwatches)),
      grid([
        for (final (hex, name) in coverSwatches) (d) => _swatch(hex, name, on: !_custom && c == hex, d: d),
        (d) => _rainbow(d),
      ]),
      if (_custom) _hueSlider(),
      Padding(
        padding: const EdgeInsets.only(top: 6),
        child: Text(
          !_coverPaper && !_colorOnPage
              ? '이 표지는 사진이 꽉 차서 색이 보이지 않아요. 표지 단계에서 다른 모양을 고르면 보여요.'
              : c == null
                  ? '표지는 테마의 종이 색 그대로예요.'
                  : '표지 글자는 ${whiteOn(c) ? '흰색' : '먹색'}으로 맞췄어요.',
          style: ui(12, color: C.ink2, h: 1.4),
        ),
      ),
      OptLabel('속지 색', note: page == null ? '표지는 빼고 안쪽 쪽 전체에' : _swatchName(page, pageSwatches)),
      grid([
        for (final (hex, name) in pageSwatches)
          (d) => _dot(hex, name, on: page == hex, d: d, label: '쪽 바탕색 $name', onTap: () => _redraw(() {
                _colorOnPage = true;
                e.b.pageColor = hex;
              })),
      ]),
      Padding(
        padding: const EdgeInsets.only(top: 6),
        child: Text(page == null ? '테마의 종이 색 그대로예요.' : '글자는 ${whiteOn(page) ? '흰색' : '먹색'}으로 맞췄어요.', style: ui(12, color: C.ink2, h: 1.4)),
      ),
    ];
  }

  Widget _swatch(String? hex, String name, {required bool on, double d = 44}) => _dot(hex, name, on: on, d: d, label: '표지 색 $name', onTap: () => _redraw(() {
        _custom = false;
        _colorOnPage = false;
        _at.remove(EditStep.color);
        e.b.coverColor = hex;
      }));

  Widget _dot(String? hex, String name, {required bool on, required String label, required VoidCallback onTap, double d = 44}) => Semantics(
        label: label,
        selected: on,
        button: true,
        child: GestureDetector(
          key: ValueKey('dot-$label'),
          onTap: onTap,
          child: Container(
            width: d,
            height: d,
            decoration: BoxDecoration(
              shape: BoxShape.circle,
              color: hex == null ? C.paper : _color(hex),
              border: Border.all(color: on ? C.ink : C.line, width: on ? 2.5 : 1),
            ),
            child: hex == null
                ? Center(child: Text('기본', style: ui(10.5, w: FontWeight.w600, color: C.ink2)))
                : on
                    ? Icon(Icons.check, size: 20, color: whiteOn(hex) ? Colors.white : C.ink)
                    : null,
          ),
        ),
      );

  Widget _rainbow(double d) => Semantics(
        label: '표지 색 직접 고르기',
        button: true,
        selected: _custom,
        child: GestureDetector(
          onTap: () => setState(() => _custom = !_custom),
          child: Container(
            width: d,
            height: d,
            decoration: BoxDecoration(
              shape: BoxShape.circle,
              border: _custom ? Border.all(color: C.ink, width: 2.5) : null,
              gradient: const SweepGradient(colors: [
                Color(0xFFE5484D), Color(0xFFF5A524), Color(0xFFE7D33A), Color(0xFF46A758), Color(0xFF3E8EED), Color(0xFF8E4EC6), Color(0xFFE5484D),
              ]),
            ),
          ),
        ),
      );

  // hue around the wheel; light colours at the left end of the second slider, deep ones at the right
  double _hue = 210, _depth = .6;
  Widget _hueSlider() {
    void set() => _redraw(() => e.b.coverColor = _hex(HSLColor.fromAHSL(1, _hue, .45, .88 - _depth * .7).toColor()));
    return Column(children: [
      Row(children: [
        SizedBox(width: 40, child: Text('색', style: ui(12, color: C.ink2))),
        Expanded(child: Slider(value: _hue, max: 359, activeColor: HSLColor.fromAHSL(1, _hue, .6, .5).toColor(), onChanged: (v) => setState(() => _hue = v), onChangeEnd: (_) => set())),
      ]),
      Row(children: [
        SizedBox(width: 40, child: Text('진하기', style: ui(12, color: C.ink2))),
        Expanded(child: Slider(value: _depth, activeColor: C.ink, onChanged: (v) => setState(() => _depth = v), onChangeEnd: (_) => set())),
      ]),
    ]);
  }

  /// 글자 (r46): the fonts are two rows that slide sideways, each cell 「여행 한 권」 in its face (names only for a screen reader);
  /// the first is the theme's own, picked while book.font is null. Under them 가늘게 · 보통 · 굵게 for the whole book (greyed for a
  /// face with one weight), then the 3-stop size. A font whose file is not stored yet still applies as the theme's own and swaps
  /// when it arrives (font_store.dart); its cell draws from the tiny 「여행 한 권」 file in the APK.
  List<Widget> _typeCard() {
    final fonts = fontsOf(e.b.theme), cur = knownFont(e.b.font);
    final picked = fonts.firstWhere((f) => f.css == cur, orElse: () => fonts.first);
    final shown = picked.css == null ? themeFont(e.b.theme) : picked; // what the weight cells draw in
    final missing = cur != null && fontStore != null && !fontStore!.has(cur);
    final sizeAt = const ['s', 'm', 'l'].indexOf(e.b.textSize);
    final cols = (fonts.length / 2).ceil();
    const cellW = 112.0, cellH = 46.0, gap = 8.0;
    FontWeight fw(BookFont f, int d) => FontWeight.values[previewWeight(f, d) ~/ 100 - 1];
    Widget cell(BookFont f) {
      final on = f == picked, face = f.css == null ? themeFont(e.b.theme) : f;
      return Semantics(
        button: true,
        selected: on,
        label: f.css == null ? '글꼴 테마 기본' : '글꼴 ${f.label}',
        excludeSemantics: true,
        child: GestureDetector(
          key: ValueKey('font-${f.css ?? 'theme'}'),
          onTap: () {
            final to = on ? null : f.css; // the picked cell again: back to the theme's own
            if (to == cur) return;
            _redraw(() => e.b.font = to);
            if (to != null) fontStore?.ensure(to); // quiet: the page keeps the theme's font until the file is stored
          },
          child: Container(
            width: cellW,
            height: cellH,
            alignment: Alignment.center,
            decoration: BoxDecoration(color: on ? C.ink : C.card, borderRadius: BorderRadius.circular(12), border: Border.all(color: on ? C.ink : C.cardEdge)),
            child: Stack(fit: StackFit.expand, alignment: Alignment.center, children: [
              Padding(padding: EdgeInsets.only(top: f.css == null ? 12 : 0), child: Center(child: Text('여행 한 권', maxLines: 1, style: TextStyle(fontFamily: 'Pv${face.preview}', fontSize: 16.5, fontWeight: fw(face, e.b.weight), color: on ? C.paper : C.ink)))), // below the 「기본」 tag
              if (f.css == null)
                Positioned(
                  top: 3,
                  right: 5,
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1),
                    decoration: BoxDecoration(color: on ? C.oak1 : C.tint, borderRadius: BorderRadius.circular(6)),
                    child: Text('기본', style: ui(9.5, w: FontWeight.w700)),
                  ),
                ),
            ]),
          ),
        ),
      );
    }

    Widget weight(int d) {
      final on = e.b.weight == d, off = shown.single;
      final ink = off ? C.ink2.withValues(alpha: .45) : on ? C.paper : C.ink;
      return Expanded(
        child: Semantics(
          button: true,
          selected: on,
          enabled: !off,
          label: '굵기 ${weightNames[d]}',
          excludeSemantics: true,
          child: GestureDetector(
            key: ValueKey('weight-$d'),
            onTap: off || on ? null : () => _redraw(() => e.b.weight = d),
            child: Container(
              height: 36,
              alignment: Alignment.center,
              decoration: BoxDecoration(color: on && !off ? C.ink : Colors.transparent, borderRadius: BorderRadius.circular(10)),
              child: Text.rich(TextSpan(children: [
                TextSpan(text: '가', style: TextStyle(fontFamily: 'Pv${shown.preview}', fontSize: 16, fontWeight: fw(shown, d), color: ink)),
                TextSpan(text: ' ${weightNames[d]}', style: ui(12, w: FontWeight.w600, color: ink)),
              ])),
            ),
          ),
        ),
      );
    }

    return [
      OptLabel('글꼴', top: 0, note: picked.css == null ? '테마 기본' : null),
      SizedBox(
        height: cellH * 2 + gap,
        child: ListView.separated(
          key: const ValueKey('font-grid'),
          scrollDirection: Axis.horizontal,
          padding: const EdgeInsets.only(right: 6),
          itemCount: cols,
          separatorBuilder: (_, _) => const SizedBox(width: gap),
          itemBuilder: (_, col) => Column(mainAxisSize: MainAxisSize.min, children: [
            cell(fonts[col]),
            if (cols + col < fonts.length) ...[const SizedBox(height: gap), cell(fonts[cols + col])],
          ]),
        ),
      ),
      if (missing)
        Padding(
          padding: const EdgeInsets.only(top: 6),
          child: Text(fontStore!.failed(cur) ? '인터넷 연결 후 받을 수 있어요' : '이 글꼴을 받는 중이에요 · 받으면 바로 바뀌어요', key: const ValueKey('font-wait'), style: ui(12, color: C.ink2)),
        ),
      Padding(
        padding: const EdgeInsets.only(top: 10),
        child: Row(children: [
          SizedBox(width: 40, child: Text('굵기', style: ui(12.5, w: FontWeight.w700, color: shown.single ? C.ink2 : C.ink))),
          Expanded(
            child: Container(
              padding: const EdgeInsets.all(3),
              decoration: BoxDecoration(color: C.tint.withValues(alpha: shown.single ? .5 : 1), borderRadius: BorderRadius.circular(12)),
              child: Row(children: [for (final d in const [-1, 0, 1]) weight(d)]),
            ),
          ),
        ]),
      ),
      if (shown.single)
        Padding(
          padding: const EdgeInsets.only(top: 5, left: 40),
          child: Text('이 글꼴은 굵기가 하나예요', key: const ValueKey('weight-note'), style: ui(11.5, color: C.ink2)),
        ),
      OptLabel('글자 크기', note: textSizeNames[e.b.textSize]),
      Row(children: [
        Text('가', style: ui(13, w: FontWeight.w700)),
        Expanded(
          child: Slider(
            key: const ValueKey('size-slider'),
            value: math.max(0, sizeAt).toDouble(),
            max: 2,
            divisions: 2,
            activeColor: C.ink,
            inactiveColor: C.line,
            onChanged: (v) {
              final k = const ['s', 'm', 'l'][v.round()];
              if (k != e.b.textSize) _redraw(() => e.b.textSize = k);
            },
          ),
        ),
        Text('가', style: ui(24, w: FontWeight.w700)),
      ]),
    ];
  }

  /// 문구 (v3 A): the words are tapped on the page itself (a field opens above the keyboard); AI title ideas only on the cover;
  /// a strip of page thumbnails moves between the pages that have words.
  List<Widget> _wordsCard() {
    final ideas = e.titleIdeas, ps = _pages;
    return [
      if (_page == 0 && ideas.isNotEmpty) ...[
        const OptLabel('제목 후보', top: 0),
        Wrap(spacing: 8, runSpacing: 8, children: [
          for (final t in ideas)
            ChoiceChip(
              label: Text(t, style: ui(13.5, w: FontWeight.w600, color: e.b.title == t ? C.paper : C.ink)),
              selected: e.b.title == t,
              selectedColor: C.ink,
              backgroundColor: C.card,
              showCheckmark: false,
              side: BorderSide.none,
              onSelected: (_) => _redraw(() => e.setText(0, 'title', t)),
            ),
        ]),
      ],
      Padding(padding: EdgeInsets.only(top: _page == 0 && ideas.isNotEmpty ? 10 : 0, bottom: 8), child: Text('점선 글을 눌러 그 자리에서 고쳐요.', style: ui(12.5, color: C.ink2))),
      SizedBox(
        height: 78,
        child: ListView.separated(
          scrollDirection: Axis.horizontal,
          itemCount: ps.length,
          separatorBuilder: (_, _) => const SizedBox(width: 8),
          itemBuilder: (_, i) {
            final n = ps[i], on = n == _page, ids = e.b.pages[n].ids;
            return GestureDetector(
              key: ValueKey('thumb-$n'),
              onTap: () => setState(() {
                _at[_step] = n;
                _edit = null;
              }),
              child: Column(children: [
                Container(
                  width: 46,
                  height: 58,
                  decoration: BoxDecoration(color: C.card, borderRadius: BorderRadius.circular(8), border: Border.all(color: on ? C.ink : C.line, width: on ? 2.5 : 1)),
                  child: ids.isEmpty ? null : Photo('gallery:${ids.first}', w: 46, h: 58, r: 6),
                ),
                const SizedBox(height: 3),
                Text(n == 0 ? '표지' : '$n', style: ui(11, w: on ? FontWeight.w800 : FontWeight.w500, color: on ? C.ink : C.ink2)),
              ]),
            );
          },
        ),
      ),
    ];
  }

  /// The field above the keyboard: what is typed shows on the page at once.
  Widget _fieldPanel() {
    final ed = _edit!, limit = math.max(40, _tf.text.length);
    Widget hop(String label, IconData icon, bool left, VoidCallback onTap) => GestureDetector(
          onTap: onTap,
          child: Container(
            height: 34,
            padding: const EdgeInsets.symmetric(horizontal: 10),
            decoration: BoxDecoration(color: C.tint, borderRadius: BorderRadius.circular(17)),
            child: Row(mainAxisSize: MainAxisSize.min, children: [
              if (left) Icon(icon, size: 16, color: C.ink),
              Text(label, style: ui(13, w: FontWeight.w600)),
              if (!left) Icon(icon, size: 16, color: C.ink),
            ]),
          ),
        );
    return Container(
      color: C.paper,
      padding: const EdgeInsets.fromLTRB(16, 10, 16, 10),
      child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Row(children: [
          Text('${_page == 0 ? '표지' : '$_page쪽'} · ${_fieldNames[ed.key] ?? '글'}', style: ui(13.5, w: FontWeight.w700)),
          const SizedBox(width: 8),
          Text('${_tf.text.length} / $limit', key: const ValueKey('field-count'), style: nm(12.5, color: C.ink2)),
          const Spacer(),
          hop('이전 글', Icons.chevron_left, true, () => _hop(-1)),
          const SizedBox(width: 6),
          hop('다음 글', Icons.chevron_right, false, () => _hop(1)),
        ]),
        const SizedBox(height: 8),
        Row(children: [
          Expanded(
            child: TextField(
              key: const ValueKey('field'),
              controller: _tf,
              focusNode: _tfFocus,
              maxLength: limit,
              maxLines: ed.key == 'body' ? 3 : 1,
              minLines: 1,
              textInputAction: TextInputAction.done,
              onChanged: _typed,
              onSubmitted: (_) => _done(),
              style: ui(16),
              buildCounter: (_, {required currentLength, required isFocused, maxLength}) => null,
              decoration: InputDecoration(
                filled: true,
                fillColor: C.card,
                isDense: true,
                contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 13),
                enabledBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(14), borderSide: const BorderSide(color: C.ink, width: 1.8)),
                focusedBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(14), borderSide: const BorderSide(color: C.ink, width: 1.8)),
              ),
            ),
          ),
          const SizedBox(width: 8),
          SizedBox(width: 72, child: Btn('완료', onTap: _done)),
        ]),
      ]),
    );
  }

  List<Widget> _photoCard() {
    final p = e.b.pages[_page], id = _slot < p.ids.length ? p.ids[_slot] : null;
    final alts = id == null || !_swapMode ? (sameScene: const <Candidate>[], sameDay: const <Candidate>[]) : widget.candidates(id);
    final gifted = e.gifted;
    Widget act(IconData i, String label, VoidCallback? onTap, {bool on = false, Color color = C.ink, int flex = 1}) => Expanded(
          flex: flex,
          child: Semantics(
            button: true,
            selected: on,
            enabled: onTap != null,
            child: GestureDetector(
              onTap: onTap,
              child: Opacity(opacity: onTap == null ? .4 : 1, child: Container(
                height: 46,
                decoration: cardDeco(color: on ? C.cardOn : C.card, r: 14),
                child: Row(mainAxisAlignment: MainAxisAlignment.center, children: [
                  Icon(i, size: 19, color: color),
                  const SizedBox(width: 6),
                  Text(label, style: ui(13, w: FontWeight.w600, color: color)),
                ]),
              )),
            ),
          ),
        );
    Widget hint(String t) => Padding(padding: const EdgeInsets.only(top: 8), child: Text(t, textAlign: TextAlign.center, style: ui(12, color: C.ink2, h: 1.4)));
    final giftNote = gifted
        ? Padding(
            padding: const EdgeInsets.only(top: 8),
            child: Text('${e.b.gifted ? '선물받은' : '확정한'} 책은 사진을 바꾸거나 뺄 수 없어요. 사진 옮기기·키우기, 틀 바꾸기는 돼요.',
                key: const ValueKey('gift-reason'), style: ui(12, color: C.ink2, h: 1.4)),
          )
        : null;
    if (_frames) {
      // 틀 (mockup r42 f2-f12): the frame touched last goes back to the theme's place, or under the photos it overlaps
      final key = _frameKey, placed = key != null && p.free.containsKey(key);
      return [
        Row(children: [
          act(Icons.undo_rounded, '처음 자리로', placed ? () => _redraw(() {
                e.clearFrame(_page, key);
                _note('처음 자리로 돌렸어요', undoable: true);
              }) : null, flex: 3),
          const SizedBox(width: 8),
          act(Icons.flip_to_back_outlined, '뒤로 보내기', key != null ? () => setState(() => _pageAct(PageActName.back)) : null, flex: 2),
        ]),
        hint(_frameText ? '모서리는 글자까지 같이 커지고 · 옆은 줄 너비만' : '한 손가락으로 옮기고 · 두 손가락으로 키우고 돌려요'),
        ?giftNote,
      ];
    }
    // operator 11-27: moving is what a finger on the photo always does (one finger moves, two zoom), so no 옮기기 button
    return [
      Row(children: [
        act(Icons.swap_horiz, _swapMode ? '바꿀 사진 고르는 중' : '다른 사진으로 바꾸기', gifted ? null : () => setState(() => _swapMode = !_swapMode), on: _swapMode, flex: 3),
        const SizedBox(width: 8),
        act(Icons.delete_outline, '이 사진 빼기', gifted ? null : _remove, color: const Color(0xFFA3261B), flex: 2),
      ]),
      if (!_swapMode) hint('끌면 사진이 움직여요 · 두 손가락으로 키우고 돌려요 · 빈 곳에서 벌리면 책이 커져요'),
      ?giftNote,
      if (id != null && widget.scenes != null && (e.b.pool.where((x) => x.id == id).firstOrNull?.shot.isVideo ?? false) && e.clipOf(id) != null)
        Padding(
          padding: const EdgeInsets.only(top: 10),
          child: VideoTrimCard(
            key: ValueKey('trim-$id'),
            id: id,
            durationMs: e.b.pool.firstWhere((x) => x.id == id).shot.durationMs,
            startMs: e.clipOf(id)!.startMs,
            endMs: e.clipOf(id)!.endMs,
            scenes: () => widget.scenes!(id),
            file: () => widget.videoFile?.call(id) ?? Future.value(null),
            onChanged: (s, x, movedStart) => setState(() => e.setTrim(id, s, x, movedStart: movedStart)),
            onPreview: widget.onVideoPreview,
          ),
        ),
      if (_swapMode) ..._tray(alts.sameScene, alts.sameDay),
    ];
  }

  /// 바꾸기 tray (mockup r42 f10): the same scene, a divider, the same day; a tap swaps the selected slot.
  List<Widget> _tray(List<Candidate> scene, List<Candidate> day) {
    if (scene.isEmpty && day.isEmpty) {
      return [Padding(padding: const EdgeInsets.only(top: 10), child: Text('같은 날 다른 사진이 없어요.', style: ui(12.5, color: C.ink2)))];
    }
    Widget thumb(Candidate a) => GestureDetector(
          key: ValueKey('alt-${a.id}'),
          onTap: () => _swapTo(a.id),
          child: SizedBox(
            width: 70,
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Photo('gallery:${a.id}', w: 70, h: 70, r: 10),
              const SizedBox(height: 3),
              Text('${two(a.local.hour)}:${two(a.local.minute)}', style: nm(11.5)),
            ]),
          ),
        );
    final items = <Widget>[
      ...scene.map(thumb),
      if (scene.isNotEmpty && day.isNotEmpty)
        Row(mainAxisSize: MainAxisSize.min, children: [
          Container(width: 1, height: 70, margin: const EdgeInsets.only(bottom: 18), color: C.line),
          const SizedBox(width: 10),
          Padding(padding: const EdgeInsets.only(bottom: 30), child: Text('같은 날\n${day.length}장', style: ui(12, w: FontWeight.w600, color: C.ink2, h: 1.3))),
        ]),
      ...day.map(thumb),
    ];
    return [
      Padding(
        padding: const EdgeInsets.only(top: 10),
        child: Row(children: [
          Text(scene.isNotEmpty ? '같은 장면 ${scene.length}장' : '같은 날 ${day.length}장', style: ui(13, w: FontWeight.w700)),
          const Spacer(),
          Text('비슷한 컷은 한 장만 보여요', style: ui(11.5, color: C.ink2)),
        ]),
      ),
      SizedBox(
        height: 100,
        child: ListView.separated(
          padding: const EdgeInsets.only(top: 8),
          scrollDirection: Axis.horizontal,
          itemCount: items.length,
          separatorBuilder: (_, _) => const SizedBox(width: 8),
          itemBuilder: (_, i) => items[i],
        ),
      ),
    ];
  }

  /// 확인: what was changed, as chips; a chip jumps to its step.
  List<Widget> _checkCard() {
    final b = e.b, s0 = e.start;
    final chips = <(EditStep, String, Color?)>[
      if (e.changed(EditStep.cover)) (EditStep.cover, '표지 모양', null),
      if (b.coverColor != null && b.coverColor != s0.coverColor) (EditStep.color, '표지 ${_swatchName(b.coverColor, coverSwatches)}', _color(b.coverColor!)),
      if (b.pageColor != null && b.pageColor != s0.pageColor) (EditStep.color, '속지 ${_swatchName(b.pageColor, pageSwatches)}', _color(b.pageColor!)),
      if (b.font != s0.font) (EditStep.type, '글꼴 ${bookFonts.where((f) => f.css == b.font).firstOrNull?.label ?? '테마 기본'}', null),
      if (b.textSize != s0.textSize) (EditStep.type, '글자 ${textSizeNames[b.textSize] ?? ''}', null),
      if (b.weight != s0.weight) (EditStep.type, '굵기 ${weightNames[b.weight] ?? ''}', null),
      if (e.changed(EditStep.words)) (EditStep.words, '문구 ${e.typedPages.isEmpty ? '제목' : '${e.typedPages.length}곳'}', null),
      if (e.moved + e.swapped + e.removed + e.trimmed.length > 0) (EditStep.photos, '사진 ${e.moved + e.swapped + e.removed + e.trimmed.length}곳', null),
      if (e.framesChanged > 0) (EditStep.photos, '틀 ${e.framesChanged}곳', null),
    ];
    return [
      Text('이렇게 저장할까요?', style: ui(17, w: FontWeight.w800)),
      OptLabel('바꾼 것', note: chips.isEmpty ? null : '누르면 그 단계로'),
      if (chips.isEmpty)
        Text('바꾼 게 없어요. 책이 그대로 저장돼요.', style: ui(13, color: C.ink2))
      else
        Wrap(spacing: 8, runSpacing: 8, children: [
          for (final (step, label, dot) in chips)
            GestureDetector(
              onTap: () => _go(step),
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 9),
                decoration: cardDeco(color: C.card, r: 18),
                child: Row(mainAxisSize: MainAxisSize.min, children: [
                  if (dot != null) ...[Container(width: 12, height: 12, decoration: BoxDecoration(color: dot, shape: BoxShape.circle, border: Border.all(color: C.line))), const SizedBox(width: 6)],
                  Text(label, style: ui(13, w: FontWeight.w600)),
                ]),
              ),
            ),
        ]),
    ];
  }
}
