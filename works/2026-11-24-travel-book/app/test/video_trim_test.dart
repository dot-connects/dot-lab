// The trim card of 다듬기: the handle nearer the finger moves, the range stays 1-6 s inside the video.
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:tripbook/ui/tokens.dart' show appTheme;
import 'package:tripbook/ui/video_trim.dart';

void main() {
  testWidgets('dragging the end handle changes the end, the start handle the start; the length is shown', (t) async {
    var start = 4000, end = 8000;
    final moves = <(int, int, bool)>[];
    late StateSetter set;
    t.view.physicalSize = const Size(360, 740) * 2;
    t.view.devicePixelRatio = 2;
    addTearDown(t.view.reset);
    await t.pumpWidget(MaterialApp(
      theme: appTheme(),
      home: Scaffold(
        body: StatefulBuilder(builder: (_, s) {
          set = s;
          return VideoTrimCard(
            id: 'v1',
            durationMs: 20000,
            startMs: start,
            endMs: end,
            scenes: () async => const [],
            file: () async => null,
            onChanged: (a, b, movedStart) {
              moves.add((a, b, movedStart));
              set(() => (start, end) = (a, b));
            },
          );
        }),
      ),
    ));
    expect(find.text('4.0초'), findsOneWidget);
    final strip = t.getRect(find.byKey(const ValueKey('trim-strip')));
    final endX = strip.left + strip.width * .4; // 8000 of 20000
    await t.dragFrom(Offset(endX, strip.center.dy), Offset(strip.width * .05, 0)); // +1 s
    await t.pump();
    expect(moves.last.$3, isFalse);
    expect(end, greaterThan(8000));
    expect(start, 4000);
    final startX = strip.left + strip.width * .2;
    await t.dragFrom(Offset(startX, strip.center.dy), Offset(-strip.width * .3, 0)); // far left: start 0, 6 s max
    await t.pump();
    expect(moves.last.$3, isTrue);
    expect(start, 0);
    expect(end - start, lessThanOrEqualTo(6000));
    expect(end - start, greaterThanOrEqualTo(1000));
    await t.pumpWidget(const SizedBox()); // leaving: nothing keeps running
  });
}
