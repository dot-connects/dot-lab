// 선물 코드 screens (mockup r48): the upload card (s2), the code (s3a), the clipboard sheet (r1a), the code field (r3b, r4).
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../core/gift_code.dart';
import 'gift_arrival.dart';
import 'tokens.dart';
import 'widgets.dart';

const _red = Color(0xFFA3261B);

String _mb(int bytes, {bool up = false}) => '${up ? (bytes / 1048576).ceil() : bytes ~/ 1048576}';

/// The book's cover with the 선물 tab. A cover snapshot carries its title; a plain photo (or none) gets it written on.
class GiftCover extends StatelessWidget {
  final String? cover;
  final String title;
  final bool titleOnCover;
  final double w, h;
  const GiftCover({super.key, this.cover, required this.title, this.titleOnCover = false, required this.w, required this.h});
  @override
  Widget build(BuildContext context) => Stack(clipBehavior: Clip.none, children: [
        Container(
          width: w,
          height: h,
          clipBehavior: Clip.antiAlias,
          decoration: BoxDecoration(color: C.gridBg, borderRadius: BorderRadius.circular(w > 100 ? 5 : 3), boxShadow: const [BoxShadow(color: Color(0x4D281A0A), blurRadius: 14, offset: Offset(0, 6))]),
          child: Stack(fit: StackFit.expand, children: [
            if (cover != null) Image(image: sizedImage(context, cover!, w, h), fit: BoxFit.cover),
            if (cover == null || titleOnCover) ...[
              const DecoratedBox(decoration: BoxDecoration(gradient: LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, stops: [.55, 1], colors: [Color(0x00000000), Color(0x80000000)]))),
              Positioned(left: w * .08, right: w * .08, bottom: w * .08, child: Text(title, maxLines: 2, overflow: TextOverflow.ellipsis, style: ui(w * .14, w: FontWeight.w800, color: Colors.white, h: 1.1))),
            ],
          ]),
        ),
        Positioned(top: h * .1, right: -w * .04, child: GiftRibbon(scale: (w / 190).clamp(.6, 1))),
      ]);
}

/// s2: 「책을 올리는 중이에요」 over the book. [run] gets a progress callback and a "cancelled?" question; the dialog
/// closes with what [run] returned, or with the error it threw. [취소] closes at once with GiftError-like [cancelled]
/// (the upload stops at its next part and is thrown away on the server).
class GiftUploadDialog<R> extends StatefulWidget {
  final String title;
  final int pages;
  final String? cover;
  final bool titleOnCover;
  final Future<R> Function(void Function(int sent, int total) onProgress, bool Function() cancelled) run;
  final Object cancelled; // what the dialog closes with on [취소]
  const GiftUploadDialog({super.key, required this.title, required this.pages, this.cover, this.titleOnCover = false, required this.run, required this.cancelled});
  @override
  State<GiftUploadDialog<R>> createState() => _GiftUploadDialogState<R>();
}

class _GiftUploadDialogState<R> extends State<GiftUploadDialog<R>> {
  int _sent = 0, _total = 0;
  bool _stop = false;

  @override
  void initState() {
    super.initState();
    widget.run((s, t) {
      if (mounted) {
        setState(() {
          _sent = s;
          _total = t;
        });
      }
    }, () => _stop).then((r) {
      if (mounted && !_stop) Navigator.of(context).pop(r);
    }, onError: (Object e) {
      if (mounted && !_stop) Navigator.of(context).pop(e);
    });
  }

  void _cancel() {
    if (_stop) return;
    _stop = true;
    Navigator.of(context).pop(widget.cancelled);
  }

  @override
  Widget build(BuildContext context) => PopScope(
        canPop: false,
        onPopInvokedWithResult: (did, _) {
          if (!did) _cancel(); // back = 취소
        },
        child: AlertDialog(
          backgroundColor: C.paper,
          title: Text('책을 올리는 중이에요', style: ui(17, w: FontWeight.w800)),
          content: Column(mainAxisSize: MainAxisSize.min, children: [
            // r49 B: the grey cover takes its colour from the bottom up as the book goes out; the gliding hides the chunk steps
            TweenAnimationBuilder<double>(
              tween: Tween(end: _total == 0 ? 0 : _sent / _total),
              duration: const Duration(milliseconds: 400),
              builder: (_, f, _) => _CoverFill(cover: widget.cover, title: widget.title, titleOnCover: widget.titleOnCover, fill: f),
            ),
            const SizedBox(height: 14),
            Text.rich(TextSpan(children: [
              TextSpan(text: '${_total == 0 ? 0 : (_sent * 100 ~/ _total)}', style: ui(40, w: FontWeight.w800, h: 1)),
              TextSpan(text: '%', style: ui(20, w: FontWeight.w700)),
            ])),
            const SizedBox(height: 6),
            Text.rich(
                TextSpan(children: [
                  TextSpan(text: '${widget.title} · ${widget.pages}쪽 · ', style: ui(14, color: C.ink2)),
                  TextSpan(text: _mb(_sent), style: ui(14, w: FontWeight.w800)),
                  TextSpan(text: ' / ${_mb(_total, up: true)}MB', style: ui(14, color: C.ink2)),
                ]),
                maxLines: 1,
                overflow: TextOverflow.ellipsis),
            const SizedBox(height: 16),
            Text(kw('다 올라가면 선물 코드가 나와요. 이 화면에서 잠시만 기다려 주세요.'), style: ui(13, color: C.body, h: 1.5)),
          ]),
          actions: [TextButton(onPressed: _cancel, child: const Text('취소'))],
        ),
      );
}

/// The upload cover: grey and faint, with the coloured cover showing from the bottom up to [fill] and a thin line at the edge.
class _CoverFill extends StatelessWidget {
  final String? cover;
  final String title;
  final bool titleOnCover;
  final double fill;
  const _CoverFill({this.cover, required this.title, required this.titleOnCover, required this.fill});
  static const _w = 120.0, _h = 160.0;
  static const _grey = ColorFilter.matrix([
    0.2126, 0.7152, 0.0722, 0, 0, //
    0.2126, 0.7152, 0.0722, 0, 0,
    0.2126, 0.7152, 0.0722, 0, 0,
    0, 0, 0, 0.4, 0,
  ]);
  @override
  Widget build(BuildContext context) {
    final c = GiftCoverPlain(cover: cover, title: title, titleOnCover: titleOnCover, w: _w, h: _h);
    return SizedBox(
      width: _w + 20,
      height: _h,
      child: Stack(clipBehavior: Clip.none, alignment: Alignment.bottomCenter, children: [
        ColorFiltered(colorFilter: _grey, child: c),
        ClipRect(child: Align(alignment: Alignment.bottomCenter, heightFactor: fill.clamp(0.0, 1.0), child: c)),
        if (fill > 0 && fill < 1) Positioned(left: 0, right: 0, bottom: _h * fill, child: Container(height: 1.5, color: C.oak2)),
      ]),
    );
  }
}

/// A small cover without the tab (the upload card).
class GiftCoverPlain extends StatelessWidget {
  final String? cover;
  final String title;
  final bool titleOnCover;
  final double w, h;
  const GiftCoverPlain({super.key, this.cover, required this.title, this.titleOnCover = false, required this.w, required this.h});
  @override
  Widget build(BuildContext context) => Container(
        width: w,
        height: h,
        clipBehavior: Clip.antiAlias,
        decoration: BoxDecoration(color: C.gridBg, borderRadius: BorderRadius.circular(3), boxShadow: const [BoxShadow(color: Color(0x30281A0A), blurRadius: 6, offset: Offset(0, 2))]),
        child: Stack(fit: StackFit.expand, children: [
          if (cover != null) Image(image: sizedImage(context, cover!, w, h), fit: BoxFit.cover),
          if (cover == null || titleOnCover)
            Positioned(left: 5, right: 5, bottom: 5, child: Text(title, maxLines: 2, overflow: TextOverflow.ellipsis, style: ui(11, w: FontWeight.w800, color: Colors.white, h: 1.1))),
        ]),
      );
}

/// s3a: the code is made. [onShare] sends the one message; [onCopy] copies the code.
class GiftCodeScreen extends StatelessWidget {
  final String giver; // "" = no name given
  final String title;
  final int pages;
  final String? cover;
  final bool titleOnCover;
  final String code; // K7Q4MX
  final DateTime expires;
  final VoidCallback onShare, onCopy, onClose;
  const GiftCodeScreen(
      {super.key,
      required this.giver,
      required this.title,
      required this.pages,
      this.cover,
      this.titleOnCover = false,
      required this.code,
      required this.expires,
      required this.onShare,
      required this.onCopy,
      required this.onClose});

  @override
  Widget build(BuildContext context) => Scaffold(
        backgroundColor: C.paper,
        body: SafeArea(
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Align(
              alignment: Alignment.centerLeft,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(6, 4, 0, 0),
                child: Semantics(
                  button: true,
                  label: '닫기',
                  child: GestureDetector(
                    behavior: HitTestBehavior.opaque,
                    onTap: onClose,
                    child: const SizedBox(width: 48, height: 48, child: Icon(Icons.close_rounded, size: 24, color: C.ink)),
                  ),
                ),
              ),
            ),
            Expanded(
              child: SingleChildScrollView(
                padding: const EdgeInsets.symmetric(horizontal: 28),
                child: Column(children: [
                  if (giver.isNotEmpty) Text('$giver 님이 보내는 책', style: ui(14, w: FontWeight.w700, color: C.oak2)),
                  const SizedBox(height: 4),
                  Text('선물 코드가 나왔어요', style: ui(23, w: FontWeight.w800, h: 1.25).copyWith(letterSpacing: -.5)),
                  const SizedBox(height: 26),
                  GiftCover(cover: cover, title: title, titleOnCover: titleOnCover, w: 156, h: 208),
                  const SizedBox(height: 16),
                  Text('$title · $pages쪽', maxLines: 1, overflow: TextOverflow.ellipsis, style: ui(14, color: C.body)),
                  const SizedBox(height: 22),
                  Container(
                    width: double.infinity,
                    padding: const EdgeInsets.fromLTRB(16, 14, 16, 14),
                    decoration: BoxDecoration(color: C.card, border: Border.all(color: C.line), borderRadius: BorderRadius.circular(18)),
                    child: Column(children: [
                      Text('선물 코드', style: ui(13, w: FontWeight.w700, color: C.oak2)),
                      FittedBox(child: Text(showGiftCode(code), key: const ValueKey('gift-code'), style: ui(44, w: FontWeight.w800, h: 1.25).copyWith(letterSpacing: 2))),
                      Text('${giftDeadline(expires)}까지 받을 수 있어요', style: ui(13.5, color: C.body)),
                    ]),
                  ),
                  const SizedBox(height: 20),
                ]),
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(20, 0, 20, 14),
              child: Column(children: [
                Btn('카톡 등으로 보내기', icon: Icons.ios_share_rounded, onTap: onShare),
                const SizedBox(height: 10),
                Btn('코드 복사', icon: Icons.copy_rounded, ghost: true, onTap: onCopy),
                const SizedBox(height: 12),
                Text('여러 사람에게 보내도 돼요.', style: ui(13, color: C.body)),
              ]),
            ),
          ]),
        ),
      );
}

/// r1a: 「복사한 선물 코드가 있어요」 once per code. True = 선물 받기.
Future<bool?> askClipboardGift(BuildContext context, String code) => showSheet<bool>(
    context,
    (c) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          Text('복사한 선물 코드가 있어요', style: ui(19, w: FontWeight.w800)),
          const SizedBox(height: 14),
          Container(
            height: 70,
            alignment: Alignment.center,
            decoration: BoxDecoration(color: C.tint, borderRadius: BorderRadius.circular(16)),
            child: Text(showGiftCode(code), style: ui(32, w: FontWeight.w800).copyWith(letterSpacing: 2)),
          ),
          const SizedBox(height: 14),
          Text('이 코드로 선물받은 책을 받아 올까요?', textAlign: TextAlign.center, style: ui(14, color: C.body)),
          const SizedBox(height: 16),
          Btn('선물 받기', onTap: () => Navigator.of(c).pop(true)),
          const SizedBox(height: 4),
          TextButton(onPressed: () => Navigator.of(c).pop(false), child: Text('나중에', style: ui(14.5, w: FontWeight.w600, color: C.ink2))),
        ]));

/// The two lines under the field for a failed look-up (r4a-c); [kind] as GiftError's.
(String, String) giftErrorLines(String kind) => switch (kind) {
      'code' => ('이 코드로 온 선물을 찾지 못했어요', '글자를 다시 확인해 주세요. 헷갈리는 0, O, 1, I는 코드에 쓰지 않아요.'),
      'expired' => ('받을 수 있는 기간이 지났어요', '선물 코드는 7일 동안 쓸 수 있어요. 보낸 사람에게 한 번 더 선물해 달라고 해 주세요.'),
      'net' => ('인터넷에 연결되지 않았어요', '연결을 확인한 뒤 [책 받기]를 다시 눌러 주세요.'),
      _ => ('지금은 선물을 찾지 못했어요', '잠시 뒤에 [책 받기]를 다시 눌러 주세요.'),
    };

/// r3b / r4: one field for the code. [find] looks it up and returns what the screen closes with; it throws an error
/// whose kind [errorKind] reads. [initial] (from the clipboard) is looked up at once.
class GiftReceiveScreen<R> extends StatefulWidget {
  final String? initial;
  final Future<R> Function(String code) find;
  final String Function(Object error) errorKind;
  const GiftReceiveScreen({super.key, this.initial, required this.find, required this.errorKind});
  @override
  State<GiftReceiveScreen<R>> createState() => _GiftReceiveScreenState<R>();
}

class _GiftReceiveScreenState<R> extends State<GiftReceiveScreen<R>> {
  late final _c = TextEditingController(text: widget.initial == null ? '' : showGiftCode(widget.initial!));
  String? _error; // GiftError kind
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _c.addListener(() => setState(() => _error = null)); // typing again clears the error
    if (widget.initial != null) WidgetsBinding.instance.addPostFrameCallback((_) => _go());
  }

  @override
  void dispose() {
    _c.dispose();
    super.dispose();
  }

  bool get _full => _c.text.replaceAll('-', '').length == 6;

  Future<void> _go() async {
    if (_busy || !_full) return;
    final code = normalizeGiftCode(_c.text);
    if (code == null) return setState(() => _error = 'code'); // 0 O 1 I: no such code can exist
    setState(() => _busy = true);
    try {
      final r = await widget.find(code);
      if (mounted) Navigator.of(context).pop(r);
    } catch (e) {
      if (mounted) setState(() => _error = widget.errorKind(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _paste() async {
    final t = (await Clipboard.getData(Clipboard.kTextPlain))?.text ?? '';
    final code = giftCodeIn(t, loose: true);
    if (!mounted) return;
    if (code == null) return toastIn(context, '붙여넣은 글에서 선물 코드를 찾지 못했어요');
    _c.value = TextEditingValue(text: showGiftCode(code), selection: const TextSelection.collapsed(offset: 7));
  }

  @override
  Widget build(BuildContext context) {
    final style = ui(36, w: FontWeight.w800, h: 1.2).copyWith(letterSpacing: 2);
    final typed = _c.text;
    final err = _error == null ? null : giftErrorLines(_error!);
    return Scaffold(
      backgroundColor: C.paper,
      body: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            SizedBox(
              height: 52,
              child: Row(children: [
                Semantics(
                  button: true,
                  label: '뒤로',
                  child: GestureDetector(
                    behavior: HitTestBehavior.opaque,
                    onTap: () => Navigator.of(context).maybePop(),
                    child: const SizedBox(width: 36, height: 44, child: Align(alignment: Alignment.centerLeft, child: Icon(Icons.arrow_back_ios_new_rounded, size: 18, color: C.ink))),
                  ),
                ),
                Text('선물 받기', style: ui(17, w: FontWeight.w700)),
              ]),
            ),
            const SizedBox(height: 18),
            Text('선물 코드를 넣어 주세요', style: ui(21, w: FontWeight.w800, h: 1.25).copyWith(letterSpacing: -.4)),
            const SizedBox(height: 22),
            Container(
              height: 66,
              alignment: Alignment.center,
              decoration: BoxDecoration(color: C.card, borderRadius: BorderRadius.circular(16), border: Border.all(color: err == null ? C.ink : _red, width: 1.3)),
              // the field sits on its own faded template: what is typed covers the template's first characters
              child: Stack(children: [
                Text.rich(TextSpan(style: style, children: [
                  TextSpan(text: typed, style: const TextStyle(color: Colors.transparent)),
                  if (typed.length < giftCodeTemplate.length)
                    TextSpan(text: giftCodeTemplate.substring(typed.length), style: const TextStyle(color: Color(0xFFD3C8B8))),
                  const TextSpan(text: ' '), // room for the cursor
                ])),
                Positioned.fill(
                  child: TextField(
                    key: const ValueKey('gift-code-field'),
                    controller: _c,
                    autofocus: widget.initial == null,
                    style: style,
                    cursorColor: C.ink,
                    cursorWidth: 1.5,
                    // a Latin keyboard: a password keyboard that shows what is typed (Gboard and Samsung open on A-Z)
                    keyboardType: TextInputType.visiblePassword,
                    textCapitalization: TextCapitalization.characters,
                    autocorrect: false,
                    enableSuggestions: false,
                    textInputAction: TextInputAction.go,
                    onSubmitted: (_) => _go(),
                    inputFormatters: [
                      TextInputFormatter.withFunction((_, n) {
                        final f = formatGiftInput(n.text);
                        return TextEditingValue(text: f, selection: TextSelection.collapsed(offset: f.length));
                      }),
                    ],
                    decoration: const InputDecoration(isCollapsed: true, border: InputBorder.none, filled: false, contentPadding: EdgeInsets.zero),
                  ),
                ),
              ]),
            ),
            const SizedBox(height: 12),
            if (err != null) ...[
              Text(err.$1, key: const ValueKey('gift-error'), style: ui(15, w: FontWeight.w700, color: _red)),
              const SizedBox(height: 3),
              Text(kw(err.$2), style: ui(13.5, color: C.body, h: 1.5)),
            ] else
              Row(children: [
                GestureDetector(
                  onTap: _paste,
                  child: Container(
                    height: 40,
                    padding: const EdgeInsets.symmetric(horizontal: 14),
                    decoration: BoxDecoration(color: C.card, borderRadius: BorderRadius.circular(20), border: Border.all(color: C.dash, width: 1.2)),
                    child: Row(mainAxisSize: MainAxisSize.min, children: [
                      const Icon(Icons.content_paste_rounded, size: 17, color: C.ink),
                      const SizedBox(width: 6),
                      Text('붙여넣기', style: ui(13.5, w: FontWeight.w700)),
                    ]),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(child: Text(kw('받은 글을 통째로 붙여넣어도 돼요.'), style: ui(13, color: C.ink2, h: 1.4))),
              ]),
            const SizedBox(height: 22),
            Btn(_busy ? '찾는 중이에요' : '책 받기', onTap: _full && !_busy ? _go : null),
          ]),
        ),
      ),
    );
  }
}

/// A snackbar here (ui/ cannot import the flow's toast).
void toastIn(BuildContext context, String s) => ScaffoldMessenger.of(context)
  ..hideCurrentSnackBar()
  ..showSnackBar(SnackBar(content: Text(s)));
