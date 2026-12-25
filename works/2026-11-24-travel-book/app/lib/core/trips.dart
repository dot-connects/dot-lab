// Runs of days with many photos: probably trips. The new book's first screen offers the latest ones, so the person does not
// have to remember dates (operator 12-25: the calendar opened on an empty month).
import 'dart:math' as math;

typedef TripDays = ({DateTime start, DateTime end, int photos});

/// The trips in [perDay] (photos per local day), latest first. A trip = days in a row, one quiet day allowed inside, each
/// busy for this phone: at least [least] photos and twice its usual day; 2 to 30 days, or one day of 60 and more.
List<TripDays> tripRuns(Map<DateTime, int> perDay, {int least = 12}) {
  final days = [for (final e in perDay.entries) if (e.value > 0) e.key]..sort();
  if (days.isEmpty) return const [];
  final counts = [for (final d in days) perDay[d]!]..sort();
  final busy = math.max(least, counts[counts.length ~/ 2] * 2 > 60 ? 60 : counts[counts.length ~/ 2] * 2);
  // a phone used only on trips has no quiet days to compare with: its usual day is the busy one
  final bar = days.length < 12 ? least : busy;
  int gap(DateTime a, DateTime b) => DateTime.utc(b.year, b.month, b.day).difference(DateTime.utc(a.year, a.month, a.day)).inDays;
  final runs = <List<DateTime>>[];
  for (final d in days) {
    if (perDay[d]! < bar) continue;
    runs.isNotEmpty && gap(runs.last.last, d) <= 2 ? runs.last.add(d) : runs.add([d]);
  }
  final out = <TripDays>[];
  for (final r in runs) {
    var n = 0;
    for (var d = r.first; !d.isAfter(r.last); d = DateTime(d.year, d.month, d.day + 1)) {
      n += perDay[d] ?? 0;
    }
    final len = gap(r.first, r.last) + 1;
    if (len > 30 || (len == 1 && n < 60)) continue;
    out.add((start: r.first, end: r.last, photos: n));
  }
  return out.reversed.toList();
}
