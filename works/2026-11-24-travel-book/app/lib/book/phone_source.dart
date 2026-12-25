// The real Source: photo_manager (gallery.dart), the media channel and the OS geocoder.
import 'dart:typed_data';

import 'package:flutter/widgets.dart' show Locale;
import 'package:geocoding/geocoding.dart';
import 'package:photo_manager/photo_manager.dart';

import '../device/gallery.dart' as g;
import '../device/media_channel.dart' as mc;
import '../pipeline.dart';

class PhoneSource implements Source {
  final _geo = Geocoding(locale: const Locale('ko', 'KR'));
  final _assets = <String, AssetEntity?>{};

  Future<AssetEntity?> _asset(String id) async => _assets.containsKey(id) ? _assets[id] : _assets[id] = await AssetEntity.fromId(id);

  @override
  Future<Map<DateTime, (int, int)>> monthCounts(DateTime month) async {
    final from = DateTime(month.year, month.month), to = DateTime(month.year, month.month + 1);
    // ponytail: DATE_TAKEN only (the calendar dots); messenger saves without it show up after the trip scan
    final f = AdvancedCustomFilter()
        .addWhereCondition(ColumnWhereCondition(column: CustomColumns.base.mediaType, operator: 'in', value: '(1,3)'))
        .addWhereCondition(DateColumnWhereCondition(column: CustomColumns.android.dateTaken, operator: '>=', value: from))
        .addWhereCondition(DateColumnWhereCondition(column: CustomColumns.android.dateTaken, operator: '<', value: to));
    final paths = await PhotoManager.getAssetPathList(onlyAll: true, type: RequestType.common, filterOption: f);
    final out = <DateTime, (int, int)>{};
    for (final p in paths) {
      final n = await p.assetCountAsync;
      for (final a in await p.getAssetListRange(start: 0, end: n)) {
        if ((a.relativePath ?? '').contains('/${g.savedPages}')) continue; // pages of a finished book, dated today
        final t = a.createDateTime.toLocal();
        final d = DateTime(t.year, t.month, t.day);
        final (ph, v) = out[d] ?? (0, 0);
        out[d] = a.type == AssetType.video ? (ph, v + 1) : (ph + 1, v);
      }
    }
    return out;
  }

  /// A photo from the middle of [from]..[to] and where it was taken, for the trip cards of the date screen.
  Future<({String id, String? place})?> tripPeek(DateTime from, DateTime to) async {
    final f = AdvancedCustomFilter(orderBy: [OrderByItem.desc(CustomColumns.android.dateTaken)])
        .addWhereCondition(ColumnWhereCondition(column: CustomColumns.base.mediaType, operator: '=', value: '1'))
        .addWhereCondition(DateColumnWhereCondition(column: CustomColumns.android.dateTaken, operator: '>=', value: from))
        .addWhereCondition(DateColumnWhereCondition(column: CustomColumns.android.dateTaken, operator: '<', value: DateTime(to.year, to.month, to.day + 1)));
    final p = (await PhotoManager.getAssetPathList(onlyAll: true, type: RequestType.common, filterOption: f)).firstOrNull;
    final n = await p?.assetCountAsync ?? 0;
    if (p == null || n == 0) return null;
    String? cover;
    // a few along the trip: the first one with a position names it (indoor shots and saved pictures have none)
    for (final k in [n ~/ 2, n ~/ 4, 3 * n ~/ 4, n ~/ 8, n - 1]) {
      final a = (await p.getAssetListRange(start: k, end: k + 1)).firstOrNull;
      if (a == null || (a.relativePath ?? '').contains('/${g.savedPages}')) continue;
      cover ??= a.id;
      final e = await mc.exifOf(a);
      if (e.lat == null || e.lng == null || (e.lat == 0 && e.lng == 0)) continue;
      final place = await placeOf(e.lat!, e.lng!);
      if (place != null) return (id: a.id, place: place);
    }
    return cover == null ? null : (id: cover, place: null);
  }

  /// Current access without asking (a later start may have "일부만 허용").
  Future<bool> isLimited() async =>
      await PhotoManager.getPermissionState(
        requestOption: const PermissionRequestOption(
          androidPermission: AndroidPermission(type: RequestType.common, mediaLocation: true),
        ),
      ) ==
      PermissionState.limited;

  /// Photos + videos the app can see (under "일부만 허용" only the allowed ones).
  Future<int> visibleCount() => PhotoManager.getAssetCount(type: RequestType.common);

  @override
  Future<List<g.Album>> scan(DateTime from, DateTime to) => g.scanTrip(from, to, exif: mc.exifOf);

  @override
  Future<Uint8List?> jpeg(String id, int long, {int quality = 80}) async {
    final a = await _asset(id);
    if (a == null) return null;
    final b = await g.thumbnail(a, long, quality: quality);
    return b == null ? null : Uint8List.fromList(b);
  }

  @override
  Future<bool> exists(String id) async => await _asset(id) != null;

  @override
  Future<List<Uint8List>> videoFrames(String id) async {
    final a = await _asset(id);
    return a == null ? const [] : mc.videoFrames(a);
  }

  @override
  Future<String?> trim(String id, int startMs, int endMs, String out) async {
    final a = await _asset(id);
    return a == null ? null : mc.trimClip(a, startMs, endMs, out);
  }

  @override
  Future<String?> videoFile(String id) async => (await (await _asset(id))?.file)?.path;

  @override
  Future<String?> placeOf(double lat, double lng) async {
    try {
      // offline, the OS geocoder can wait long per call: a book without a place name beats a frozen screen
      final p = (await _geo.placemarkFromCoordinates(lat, lng).timeout(const Duration(seconds: 4))).firstOrNull;
      if (p == null) return null;
      return placeName([p.locality, p.subAdministrativeArea, p.name, p.administrativeArea]);
    } catch (_) {
      return null; // offline or no geocoder: the book just has no place name there
    }
  }
}

/// The name a Korean reader can use: abroad the geocoder answers in the local script with admin prefixes
/// ("Kecamatan Denpasar Selatan"), so a Hangul name wins (Bali's province comes back as "발리"), else the first name
/// without its admin prefix. [names] go from the finest (locality) to the broadest.
String? placeName(List<String?> names) {
  final prefix = RegExp(r'^(Kecamatan|Kabupaten|Kota|Kelurahan|Desa|Provinsi|Distrik|Amphoe|Tambon|Changwat|Quận|Huyện|Phường|Thành phố|Tỉnh)\s+', caseSensitive: false);
  final ns = [for (final n in names) if (n != null && n.trim().isNotEmpty) n.trim().replaceFirst(prefix, '')];
  return ns.where((n) => RegExp(r'[가-힣]').hasMatch(n)).firstOrNull ?? ns.firstOrNull;
}
