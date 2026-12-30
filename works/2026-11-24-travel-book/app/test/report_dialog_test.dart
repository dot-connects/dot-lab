// 문제 신고: nothing goes without a reason; a failed send keeps what was typed; a sent one closes.
import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/ui/report_dialog.dart';

void main() {
  testWidgets('a reason first, a failure keeps the text, then it closes', (t) async {
    final sent = <(String, String)>[];
    var ok = false;
    bool? result;
    await t.pumpWidget(MaterialApp(home: Builder(builder: (c) => TextButton(
        onPressed: () async => result = await showDialog<bool>(context: c, builder: (_) => ReportDialog(send: (r, x) async { sent.add((r, x)); return ok; }, onMail: () {})),
        child: const Text('open')))));
    await t.tap(find.text('open'));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('report-send')));
    await t.pumpAndSettle();
    expect(sent, isEmpty);
    await t.tap(find.byKey(const ValueKey('report-harmful')));
    await t.enterText(find.byKey(const ValueKey('report-text')), ' 이상한 문장 ');
    await t.pump();
    await t.tap(find.byKey(const ValueKey('report-send')));
    await t.pumpAndSettle();
    expect(sent, [('harmful', '이상한 문장')]);
    expect(find.textContaining('보내지 못했어요'), findsOneWidget);
    expect(find.text(' 이상한 문장 '), findsOneWidget);
    ok = true;
    await t.tap(find.byKey(const ValueKey('report-send')));
    await t.pumpAndSettle();
    expect((sent.length, result, find.byType(ReportDialog).evaluate().length), (2, true, 0));
  });
}
