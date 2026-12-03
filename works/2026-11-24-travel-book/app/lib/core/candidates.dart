// 다듬기 사진 바꾸기: what can take a photo's place (r42 B). Only references into the trip's pool (gallery ids):
// nothing is copied until the person chooses one.
import 'book.dart';
import 'chapters.dart' show tripDay;
import 'models.dart';
import 'prefilter.dart' show hamming, isBad, isScreenshot;
import 'selection.dart' show momentsBy, posOf;

/// Candidates for photo [id] of [b]: [sameScene] = the same moment (selection.dart momentsBy: 20 min / 300 m), then
/// [sameDay] = the rest of that trip day; at most [max] in all, the scene first. Photos already on a page (before the
/// book has pages: the picks) are left out, look-alikes (dHash <= 10) collapse to the sharpest, and in each group the
/// editor's unplaced picks come first, then the nearest in time. A photo is swapped for a photo, a video for a video.
({List<Candidate> sameScene, List<Candidate> sameDay}) candidatesFor(Book b, String id, {int max = 24}) {
  final c = b.pool.where((x) => x.id == id).firstOrNull;
  if (c == null) return (sameScene: const <Candidate>[], sameDay: const <Candidate>[]);
  final picks = {for (final p in b.picks) p.id};
  final taken = b.pages.isEmpty ? picks : {for (final p in b.pages) ...p.ids};
  final day = tripDay(c.local);
  final sameKind = b.pool.where((x) => x.shot.isVideo == c.shot.isVideo && tripDay(x.local) == day).toList();
  final scene = momentsBy(sameKind, (x) => x.local, posOf).firstWhere((m) => m.contains(c)).toSet();
  final kept = <Candidate>[];
  for (final x in sameKind.where((x) => x.id != id && !taken.contains(x.id) && !isBad(x) && !isScreenshot(x.shot)).toList()
    ..sort((a, z) => z.sharp.compareTo(a.sharp))) {
    // a video's frame hash says little about the clip: videos are never collapsed
    if (x.shot.isVideo || !kept.any((k) => hamming(k.dhash, x.dhash) <= 10)) kept.add(x);
  }
  int order(Candidate a, Candidate z) {
    final r = (picks.contains(a.id) ? 0 : 1) - (picks.contains(z.id) ? 0 : 1);
    return r != 0 ? r : a.local.difference(c.local).abs().compareTo(z.local.difference(c.local).abs());
  }

  final inScene = kept.where(scene.contains).toList()..sort(order);
  final rest = kept.where((x) => !scene.contains(x)).toList()..sort(order);
  final first = inScene.take(max).toList();
  return (sameScene: first, sameDay: rest.take(max - first.length).toList());
}
