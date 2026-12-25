// A saved Book as the shelf shows it.
import 'dart:io';

import '../core/book.dart';
import '../core/library.dart';
import '../core/paginate.dart' show travelKm;
import '../pipeline.dart' show fileId;
import 'exporter.dart' show coverShots;

ShelfBook shelfOf(Book b, String booksDir, {String? busy}) {
  final pool = {for (final c in b.pool) c.id: c};
  // a written book counts what is on its pages: the editor's unplaced candidates are picks too (r46)
  final ids = b.pages.isEmpty ? [for (final p in b.picks) p.id] : {for (final p in b.pages) ...p.ids}.toList();
  final picked = [for (final id in ids) pool[id]].nonNulls.toList()..sort((a, x) => a.local.compareTo(x.local));
  final shot = b.pages.isEmpty ? null : coverShots('$booksDir/${b.id}').firstOrNull?.path;
  final cover = shot ?? (b.cover == null ? null : '$booksDir/${b.id}/img/${fileId(b.cover!)}.jpg');
  final km = travelKm(picked).round();
  return ShelfBook(
    id: b.id,
    title: b.title.isEmpty ? '만드는 중' : b.title,
    start: b.from,
    end: b.to,
    pages: b.pages.length,
    places: picked.map((c) => c.place).nonNulls.toSet().length,
    photos: picked.where((c) => !c.shot.isVideo).length,
    km: km > 0 ? km : null,
    cover: cover != null && File(cover).existsSync() ? cover : (picked.isEmpty ? null : 'gallery:${b.cover ?? picked.first.id}'),
    theme: b.theme,
    stage: b.stage,
    unlocked: b.unlocked,
    gifted: b.gifted,
    giftFrom: b.giftFrom,
    pending: b.aiPickPending || b.aiLayoutPending || b.aiPicksReady != null || b.aiPagesReady != null,
    paid: b.paid,
    coverIsPage: shot != null,
    busy: busy,
  );
}
