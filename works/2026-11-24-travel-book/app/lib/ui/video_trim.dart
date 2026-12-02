// 다듬기, photo step, a video slot: which part of the video plays. A strip of the video's four scenes (the frames the
// app already holds, nothing decoded here) with a start and an end handle; the range is forced into clampTrim's rules
// (1-6 s, inside the video). 미리 보기 plays the chosen range of the phone's own file, looping, and stops with the card.
import 'dart:io';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';
import 'package:video_player/video_player.dart';

import '../core/edit.dart' show clampTrim;
import 'making/video_sheet.dart' show mmss;
import 'tokens.dart';

class VideoTrimCard extends StatefulWidget {
  final String id;
  final int durationMs, startMs, endMs;
  final Future<List<Uint8List>> Function() scenes;
  final Future<String?> Function() file; // the video's own file, null = cannot play it here
  /// The clip as kept after the rules; [movedStart] says which handle moved.
  final void Function(int startMs, int endMs, bool movedStart) onChanged;
  /// The preview opens or closes: the page's own looping clips stop meanwhile (two decoders at once ran the phone warm).
  final ValueChanged<bool>? onPreview;
  const VideoTrimCard({
    super.key,
    required this.id,
    required this.durationMs,
    required this.startMs,
    required this.endMs,
    required this.scenes,
    required this.file,
    required this.onChanged,
    this.onPreview,
  });
  @override
  State<VideoTrimCard> createState() => _VideoTrimCardState();
}

class _VideoTrimCardState extends State<VideoTrimCard> {
  List<Uint8List> _scenes = const [];
  VideoPlayerController? _c;
  bool _preview = false, _noPlay = false;
  int _gen = 0; // each opening of the preview; a player that finishes starting for an older one is thrown away
  bool _drag = false; // a handle is being dragged
  bool _dragStart = false;

  @override
  void initState() {
    super.initState();
    widget.scenes().then((s) => mounted ? setState(() => _scenes = s) : null).catchError((_) {});
  }

  @override
  void dispose() {
    if (_preview) widget.onPreview?.call(false);
    _gen++;
    _stopPlayer();
    super.dispose();
  }

  void _stopPlayer() {
    _c?.removeListener(_loop);
    _c?.dispose();
    _c = null;
  }

  /// Only the chosen range plays, over and over.
  void _loop() {
    final c = _c;
    if (c == null || !c.value.isInitialized) return;
    final at = c.value.position.inMilliseconds;
    if (at >= widget.endMs || at < widget.startMs - 300) c.seekTo(Duration(milliseconds: widget.startMs));
  }

  Future<void> _togglePreview() async {
    if (_preview) {
      _gen++;
      setState(_stopPlayer);
      setState(() => _preview = false);
      widget.onPreview?.call(false);
      return;
    }
    final gen = ++_gen;
    setState(() {
      _preview = true;
      _noPlay = false;
    });
    widget.onPreview?.call(true);
    final f = await widget.file().catchError((_) => null);
    if (gen != _gen) return;
    if (f == null || !mounted || !_preview) return setState(() => _noPlay = f == null);
    final c = VideoPlayerController.file(File(f));
    try {
      await c.initialize();
      await c.setVolume(0);
    } catch (_) {
      await c.dispose();
      if (mounted && gen == _gen) setState(() => _noPlay = true);
      return;
    }
    if (!mounted || gen != _gen) return c.dispose();
    c.addListener(_loop);
    setState(() => _c = c);
    await c.seekTo(Duration(milliseconds: widget.startMs));
    await c.play();
  }

  void _move(double dx, double w) {
    final dur = widget.durationMs;
    if (dur <= 0 || w <= 0) return;
    final ms = (dx / w * dur).round().clamp(0, dur);
    final (s, e) = _dragStart
        ? clampTrim(ms, widget.endMs, dur, movedStart: true)
        : clampTrim(widget.startMs, ms, dur, movedStart: false);
    if (s == widget.startMs && e == widget.endMs) return;
    widget.onChanged(s, e, _dragStart); // the player is moved once, when the finger lifts (a seek per drag event re-decoded from a keyframe each time)
  }

  @override
  Widget build(BuildContext context) {
    final dur = widget.durationMs, len = widget.endMs - widget.startMs;
    return Container(
      margin: const EdgeInsets.only(top: 12),
      padding: const EdgeInsets.fromLTRB(12, 10, 12, 12),
      decoration: cardDeco(color: C.card, r: 14),
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Row(children: [
          Expanded(child: Text('영상에서 쓸 부분', style: ui(13, w: FontWeight.w700))),
          Text('${(len / 1000).toStringAsFixed(1)}초', key: const ValueKey('trim-len'), style: nm(13, w: FontWeight.w700)),
        ]),
        const SizedBox(height: 8),
        LayoutBuilder(builder: (_, box) {
          final w = box.maxWidth, x0 = dur <= 0 ? 0.0 : widget.startMs / dur * w, x1 = dur <= 0 ? w : widget.endMs / dur * w;
          return GestureDetector(
            key: const ValueKey('trim-strip'),
            behavior: HitTestBehavior.opaque,
            onHorizontalDragStart: (e) {
              // the handle nearer the finger moves
              final x = e.localPosition.dx;
              _dragStart = (x - x0).abs() <= (x - x1).abs();
              setState(() => _drag = true);
            },
            onHorizontalDragUpdate: (e) => _move(e.localPosition.dx, w),
            onHorizontalDragEnd: (_) {
              setState(() => _drag = false);
              _c?.seekTo(Duration(milliseconds: widget.startMs));
            },
            onHorizontalDragCancel: () => setState(() => _drag = false),
            child: SizedBox(
              height: 58,
              child: Stack(clipBehavior: Clip.none, children: [
                Positioned.fill(
                  child: ClipRRect(
                    borderRadius: BorderRadius.circular(6),
                    child: Row(children: [
                      for (var i = 0; i < 4; i++)
                        Expanded(
                          child: i < _scenes.length
                              ? Image.memory(_scenes[i], fit: BoxFit.cover, height: 58, gaplessPlayback: true, cacheWidth: 160)
                              : Container(color: const Color(0xFFE5DFD3)),
                        ),
                    ]),
                  ),
                ),
                // what is left out is dimmed; the kept part has a frame with a handle at each end
                Positioned(left: 0, top: 0, bottom: 0, width: x0, child: const ColoredBox(color: Color(0x99F4F0E6))),
                Positioned(left: x1, top: 0, bottom: 0, right: 0, child: const ColoredBox(color: Color(0x99F4F0E6))),
                Positioned(
                  left: x0,
                  width: (x1 - x0).clamp(0, w),
                  top: 0,
                  bottom: 0,
                  child: DecoratedBox(decoration: BoxDecoration(border: Border.symmetric(horizontal: BorderSide(color: C.ink, width: _drag ? 3 : 2)))),
                ),
                for (final (x, key) in [(x0, 'trim-start'), (x1, 'trim-end')])
                  Positioned(
                    left: x - 7,
                    top: -3,
                    bottom: -3,
                    width: 14,
                    child: Container(key: ValueKey(key), decoration: BoxDecoration(color: C.ink, borderRadius: BorderRadius.circular(4))),
                  ),
              ]),
            ),
          );
        }),
        const SizedBox(height: 6),
        Row(children: [
          Text(mmss(widget.startMs), style: nm(11.5, color: C.ink2)),
          const Spacer(),
          Text('1~6초 · 양쪽 끝을 끌어요', style: ui(11.5, color: C.ink2)),
          const Spacer(),
          Text(mmss(dur), style: nm(11.5, color: C.ink2)),
        ]),
        const SizedBox(height: 8),
        if (_preview)
          Container(
            height: 150,
            margin: const EdgeInsets.only(bottom: 8),
            decoration: BoxDecoration(color: const Color(0xFF1B1813), borderRadius: BorderRadius.circular(10)),
            clipBehavior: Clip.antiAlias,
            alignment: Alignment.center,
            child: _c != null
                ? AspectRatio(aspectRatio: _c!.value.aspectRatio, child: VideoPlayer(_c!))
                : _noPlay
                    ? Text('이 폰에서는 미리 볼 수 없어요', style: ui(12, color: C.paper))
                    : const SizedBox(width: 22, height: 22, child: CircularProgressIndicator(strokeWidth: 2, color: C.paper)),
          ),
        GestureDetector(
          key: const ValueKey('trim-preview'),
          onTap: _togglePreview,
          child: Container(
            height: 40,
            alignment: Alignment.center,
            decoration: cardDeco(color: _preview ? C.cardOn : C.card, r: 12),
            child: Text(_preview ? '미리 보기 닫기' : '고른 부분 미리 보기', style: ui(12.5, w: FontWeight.w600)),
          ),
        ),
      ]),
    );
  }
}
