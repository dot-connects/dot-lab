// D4 영상을 눌렀을 때: plays the part that goes in the book (looping), the four scenes to start it from,
// other videos of that day to swap it for, and 빼기.
import 'dart:io';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';
import 'package:video_player/video_player.dart';

import '../new_book/draft.dart';
import '../tokens.dart';
import '../widgets.dart';

String mmss(int ms) => '${ms ~/ 60000}:${two(ms ~/ 1000 % 60)}';

/// The four scenes of a video sit at these fractions of its length (MediaChannel.videoFrames).
const sceneAt = [.15, .40, .65, .90];

class VideoSheet extends StatefulWidget {
  final PhotoRef video;
  final String place, when;
  final int durationMs;
  final (int, int) clip; // start, end ms
  final Future<String?> Function() file; // the video's own file, null = cannot play it here
  final Future<List<Uint8List>> Function() scenes;
  final List<PhotoRef> alts; // unpicked videos of the same day
  final Future<(int, int)> Function(int startMs) onStart; // the clip as saved
  final ValueChanged<PhotoRef> onSwap;
  final VoidCallback onRemove;
  const VideoSheet({
    super.key,
    required this.video,
    required this.place,
    required this.when,
    required this.durationMs,
    required this.clip,
    required this.file,
    required this.scenes,
    required this.alts,
    required this.onStart,
    required this.onSwap,
    required this.onRemove,
  });
  @override
  State<VideoSheet> createState() => _VideoSheetState();
}

class _VideoSheetState extends State<VideoSheet> {
  VideoPlayerController? _c;
  List<Uint8List> _scenes = const [];
  late (int, int) _clip = widget.clip;
  bool _noPlay = false;

  @override
  void initState() {
    super.initState();
    widget.scenes().then((s) => mounted ? setState(() => _scenes = s) : null).catchError((_) {});
    _open();
  }

  Future<void> _open() async {
    final f = await widget.file().catchError((_) => null);
    if (f == null || !mounted) return setState(() => _noPlay = true);
    final c = VideoPlayerController.file(File(f));
    try {
      await c.initialize();
      await c.setVolume(0); // a review in a quiet room: no sound unless they want it in the book
    } catch (_) {
      await c.dispose();
      if (mounted) setState(() => _noPlay = true);
      return;
    }
    if (!mounted) return c.dispose();
    c.addListener(_loop);
    setState(() => _c = c);
    await c.seekTo(Duration(milliseconds: _clip.$1));
    await c.play();
  }

  /// Only the clip plays, over and over.
  void _loop() {
    final c = _c;
    if (c == null || !c.value.isInitialized) return;
    final at = c.value.position.inMilliseconds;
    if (at >= _clip.$2 || at < _clip.$1 - 300) c.seekTo(Duration(milliseconds: _clip.$1));
  }

  Future<void> _from(int i) async {
    final clip = await widget.onStart((widget.durationMs * sceneAt[i]).round());
    if (!mounted) return;
    setState(() => _clip = clip);
    await _c?.seekTo(Duration(milliseconds: clip.$1));
  }

  @override
  void dispose() {
    _c?.removeListener(_loop);
    _c?.dispose();
    super.dispose();
  }

  int get _scene {
    // the scene nearest the clip's start
    var best = 0;
    for (var i = 1; i < sceneAt.length; i++) {
      if ((widget.durationMs * sceneAt[i] - _clip.$1).abs() < (widget.durationMs * sceneAt[best] - _clip.$1).abs()) best = i;
    }
    return best;
  }

  @override
  Widget build(BuildContext context) {
    final c = _c, w = widget;
    final h = MediaQuery.sizeOf(context).height * .3;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, mainAxisSize: MainAxisSize.min, children: [
      Container(
        height: h,
        decoration: BoxDecoration(color: const Color(0xFF1B1813), borderRadius: BorderRadius.circular(12)),
        clipBehavior: Clip.antiAlias,
        alignment: Alignment.center,
        child: c != null
            ? AspectRatio(aspectRatio: c.value.aspectRatio, child: VideoPlayer(c))
            : _noPlay
                ? Photo(w.video.path, fit: BoxFit.contain)
                : const SizedBox(width: 22, height: 22, child: CircularProgressIndicator(strokeWidth: 2, color: C.paper)),
      ),
      Padding(
        padding: const EdgeInsets.only(top: 10, bottom: 12),
        child: Row(crossAxisAlignment: CrossAxisAlignment.baseline, textBaseline: TextBaseline.alphabetic, children: [
          Expanded(child: Text(w.place, style: ui(14.5, w: FontWeight.w700), maxLines: 1, overflow: TextOverflow.ellipsis)),
          Text('${mmss(_clip.$1)}~${mmss(_clip.$2)} 넣어요 · 전체 ${mmss(w.durationMs)}', style: nm(11, color: C.ink2)),
        ]),
      ),
      Text('어디부터 넣을까요?', style: ui(12, w: FontWeight.w600)),
      const SizedBox(height: 7),
      Row(children: [
        for (var i = 0; i < sceneAt.length; i++) ...[
          if (i > 0) const SizedBox(width: 6),
          Expanded(
            child: GestureDetector(
              onTap: () => _from(i),
              child: Column(children: [
                AspectRatio(
                  aspectRatio: 1,
                  child: Container(
                    decoration: BoxDecoration(
                      color: C.gridBg,
                      borderRadius: BorderRadius.circular(8),
                      border: Border.all(color: i == _scene ? C.ink : Colors.transparent, width: 2),
                    ),
                    clipBehavior: Clip.antiAlias,
                    child: i < _scenes.length ? Image.memory(_scenes[i], fit: BoxFit.cover, gaplessPlayback: true) : null,
                  ),
                ),
                const SizedBox(height: 3),
                Text(mmss((w.durationMs * sceneAt[i]).round()), style: nm(10.5, color: i == _scene ? C.ink : C.ink2)),
              ]),
            ),
          ),
        ],
      ]),
      if (w.alts.isNotEmpty) ...[
        const SizedBox(height: 14),
        Text('이 영상 대신', style: ui(12, w: FontWeight.w600)),
        const SizedBox(height: 7),
        SizedBox(
          height: 64,
          child: ListView.separated(
            scrollDirection: Axis.horizontal,
            itemCount: w.alts.length,
            separatorBuilder: (_, _) => const SizedBox(width: 6),
            itemBuilder: (_, i) => GestureDetector(
              onTap: () => w.onSwap(w.alts[i]),
              child: SizedBox(width: 64, child: VideoTile(w.alts[i], r: 8)),
            ),
          ),
        ),
      ],
      const SizedBox(height: 14),
      SizedBox(height: 46, child: Btn('빼기', ghost: true, onTap: w.onRemove)),
    ]);
  }
}

/// A video's poster with ▶ and its length.
class VideoTile extends StatelessWidget {
  final PhotoRef v;
  final double r;
  const VideoTile(this.v, {super.key, this.r = 0});
  @override
  Widget build(BuildContext context) => Stack(fit: StackFit.expand, children: [
        Photo(v.path, r: r),
        Positioned(
          left: 3,
          bottom: 3,
          child: Container(
            padding: const EdgeInsets.fromLTRB(3, 1, 5, 1),
            decoration: BoxDecoration(color: const Color(0xA6181410), borderRadius: BorderRadius.circular(5)),
            child: Row(mainAxisSize: MainAxisSize.min, children: [
              const Icon(Icons.play_arrow_rounded, size: 12, color: Colors.white),
              Text(mmss(v.videoMs ?? 0), style: nm(9.5, w: FontWeight.w600, color: Colors.white)),
            ]),
          ),
        ),
      ]);
}
