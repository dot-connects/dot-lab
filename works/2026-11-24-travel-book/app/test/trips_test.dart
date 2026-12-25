// core/trips.dart: which days are offered as a trip on the first screen of a new book.
import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/core/trips.dart';

void main() {
  DateTime d(int m, int day) => DateTime(2026, m, day);
  String show(Map<DateTime, int> x) => [for (final t in tripRuns(x)) '${t.start.month}/${t.start.day}-${t.end.month}/${t.end.day}:${t.photos}'].join(' ');

  test('busy days in a row are a trip, everyday photos are not, the latest comes first', () {
    final x = <DateTime, int>{for (var k = 1; k <= 28; k++) if (k % 2 == 0) d(5, k): 3};
    x.addAll({d(6, 12): 90, d(6, 13): 178, d(6, 14): 60, d(9, 30): 40, d(10, 1): 4, d(10, 2): 55});
    expect(show(x), '9/30-10/2:99 6/12-6/14:328'); // one quiet day inside belongs to the trip
  });

  test('one ordinary busy day is no trip, a very full one is', () {
    expect(show({d(6, 1): 30}), '');
    expect(show({d(6, 1): 90}), '6/1-6/1:90');
  });

  test('a phone that takes many photos every day offers only what stands out', () {
    final x = <DateTime, int>{for (var k = 1; k <= 30; k++) d(6, k): 20};
    x.addAll({d(6, 20): 150, d(6, 21): 170});
    expect(show(x), '6/20-6/21:320');
  });

  test('nothing for an empty phone', () => expect(tripRuns({}), isEmpty));
}
