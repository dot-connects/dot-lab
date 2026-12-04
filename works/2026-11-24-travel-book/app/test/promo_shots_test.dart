// Promo screenshot (store image 2; mockups/r55-final): the real picks review at a 360x740 phone with the sample trip.
// (다듬기 and the shelf hung in the harness on 12-05 and were drawn instead.) Only writes PNGs when SHOTS=<dir>; nothing in lib/ is changed.

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:tripbook/ui/making/picks_review.dart';
import 'package:tripbook/ui/sample.dart';

import 'harness.dart';


void main() {
  setUpAll(loadFonts);
  void no() {}

  testWidgets('promo: picks review', (t) async {
    await pump(
        t,
        PicksReviewScreen(
            days: samplePicks, must: sampleMustPicks, coverId: sampleCoverId, from: 2295, videos: 0,
            onTapPhoto: (_) {}, onAdd: (_) {}, onBack: no, onMake: no),
        'promo-picks');
    expect(t.takeException(), isNull);
  });
}
