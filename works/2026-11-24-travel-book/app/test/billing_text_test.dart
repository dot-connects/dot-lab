import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:tripbook/core/library.dart';
import 'package:tripbook/ui/failures.dart' show quotaBanner;
import 'package:tripbook/ui/price_sheet.dart';
import 'package:tripbook/ui/settings.dart';
import 'package:tripbook/ui/shelf.dart';

import 'harness.dart';

void main() {
  testWidgets('zero free books shows paid price without a free count', (tester) async {
    if (freeBooks != 0) return;
    Finder textWithoutJoiners(String value) => find.byWidgetPredicate((w) => w is Text && (w.data ?? '').replaceAll('\u2060', '').contains(value));
    await tester.pumpWidget(MaterialApp(home: SettingsScreen(
      view: ShelfView.display, quality: 'reduced', books: 0, freeLeft: 0, access: '', version: '1',
      onSave: (_, _) {}, onBack: () {}, onAccess: () {},
    )));
    expect(textWithoutJoiners('1권 1,500원'), findsOneWidget);
    expect(textWithoutJoiners('무료 0권'), findsNothing);
    await tester.pumpWidget(MaterialApp(home: Scaffold(body: SingleChildScrollView(child: PriceSheet(
      line: '새 책', onLater: () {}, onMake: () {},
    )))));
    expect(find.textContaining('1권에 1,500원이에요'), findsOneWidget);
    expect(textWithoutJoiners('무료 0권'), findsNothing);
    expect(find.textContaining('결제는 아직 준비 중이에요'), findsNothing);
  });

  // run with the default (2) and with --dart-define=FREE_BOOKS=0
  testWidgets('M3: the shelf hint and the quota banner name freeBooks, and no free books at all when it is 0', (tester) async {
    Widget shelf(ShelfView v) => Shelf(books: const [], view: v, onViewChanged: (_) {}, onOpen: (_) {}, onExport: (_) {}, onRename: (_) {},
        onDelete: (_) {}, onNew: () {}, onSettings: () {}, now: DateTime(2026, 11, 25));
    final banner = quotaBanner(onRetry: () {}, onClose: () {}).text;
    for (final v in [ShelfView.display, ShelfView.year]) {
      await pump(tester, shelf(v));
      if (freeBooks > 0) {
        expect(find.textContaining('처음 $freeBooks권은 무료예요'), findsOneWidget);
      } else {
        expect(find.textContaining('무료'), findsNothing);
        expect(find.textContaining('1권 1,500원이에요'), findsOneWidget);
        expect(find.textContaining('한 달 3번까지'), findsOneWidget);
      }
    }
    if (freeBooks > 0) {
      expect(banner, contains('무료 $freeBooks권에 넣지 않았어요'));
    } else {
      expect(banner, isNot(contains('무료')));
    }
  });
}
