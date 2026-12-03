// r39-A: the confirm sheet takes its own room; the page and its number are never covered, both buttons stay visible.
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/ui/book_view.dart';

import 'harness.dart';

void main() {
  void no() {}
  for (final size in const [Size(360, 640), Size(412, 915), Size(740, 360)]) {
    testWidgets('confirm sheet at $size keeps both buttons on screen and the page clear of the sheet', (t) async {
      await pump(
          t,
          BookView(
              title: '발리', page: const SizedBox.expand(key: ValueKey('pg')), pageLabel: '2 / 24', onBack: no, onEdit: no, onExport: no,
              previewTitle: '아직 결제 확정 전이에요', previewNote: '표지와 3쪽까지 보여요. 마음에 안 들면 전액 환불돼요.',
              confirmLabel: '결제 확정하고 다듬기', refundLabel: '취소하고 환불받기', onConfirm: no, onRefund: no),
          'r39-a-${size.width.toInt()}x${size.height.toInt()}',
          size);
      final screen = Offset.zero & size, pg = t.getRect(find.byKey(const ValueKey('pg')));
      for (final k in ['confirm', 'refund']) {
        expect(screen.contains(t.getRect(find.byKey(ValueKey(k))).bottomRight), isTrue, reason: k);
      }
      final sheet = t.getRect(find.byKey(const ValueKey('preview-title')));
      expect(pg.overlaps(sheet), isFalse);
      expect(pg.height, greaterThan(size.width > size.height ? 250 : 300));
    });
  }
}
