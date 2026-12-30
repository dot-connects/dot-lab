// 책 선물하기 (operator 12-02): a book travels as one file, `.tbook` = a zip of manifest.json, book.json and the book's own
// media at the stored resolution (img/<id>.jpg, vid/<id>.mp4, the clips already cut). No server: the file goes through
// the phone's share sheet and the receiver's app opens it. Everything coming in is checked before anything is written.
import 'dart:convert';
import 'dart:io';
import 'dart:isolate';
import 'dart:typed_data';

import 'package:archive/archive_io.dart';
import 'package:image/image.dart' as img;

import 'book.dart';
import 'route.dart' show r5;

/// The newest gift file this app opens. A book with frames placed by hand (자유 다듬기) or a turned photo packs as 2:
/// an older app cannot draw those and asks for an update; any other book stays 1.
const tbookVersion = 2;

int tbookVersionOf(Book b) => b.pages.any((p) => p.free.isNotEmpty || p.crop.any(_turned)) ? 2 : 1;

/// A crop "x% y% s r" with a rotation other than 0.
bool _turned(String c) {
  final v = c.split(' ');
  return v.length > 3 && (double.tryParse(v[3]) ?? 0) != 0;
}

/// Above this a gift is slow to upload: the sender is offered a smaller version (photos at [smallLong] px).
const tbookWarnBytes = 200 * 1024 * 1024;
const smallLong = 1000;


// what the importer accepts (a friendly error beyond these)
const tbookMaxFile = 600 * 1024 * 1024, _maxJson = 2 * 1024 * 1024, _maxEntries = 700, _maxEntry = 80 * 1024 * 1024, _maxTotal = 900 * 1024 * 1024, _maxPages = 300;

/// A reason the person can read (Korean, one line).
class TbookError implements Exception {
  final String message;
  const TbookError(this.message);
  @override
  String toString() => message;
}

final _mediaName = RegExp(r'^(img/[\w-]{1,80}\.jpg|vid/[\w-]{1,80}\.mp4)$');

/// The photos and videos the book's pages show. Swapped-out and removed ones stay in the book's folder, so a gift must pick.
Set<String> shownIds(Book b) => {for (final p in b.pages) ...p.ids};

/// The media files of [dir] that travel with [b], as (name in the zip, file): only what its pages show.
Future<List<(String, File)>> tbookMedia(Book b, Directory dir) async {
  final shown = {for (final id in shownIds(b)) fileIdOf(id)};
  final out = <(String, File)>[];
  for (final sub in const ['img', 'vid']) {
    final d = Directory('${dir.path}/$sub');
    if (!await d.exists()) continue;
    await for (final e in d.list()) {
      if (e is! File) continue;
      final name = e.uri.pathSegments.last;
      if (name.endsWith('.orig.mp4') || name.endsWith('.part')) continue; // a gifted book's source clip stays home
      if (!shown.contains(name.replaceFirst(RegExp(r'\.\w+$'), ''))) continue;
      out.add(('$sub/$name', e));
    }
  }
  out.sort((a, b) => a.$1.compareTo(b.$1));
  return out;
}

/// Blanks the place a phone's camera wrote into an mp4 (the `©xyz` box, "+33.4500+126.5600/"; the cutter copies it into the
/// clip). In place and the same length, so nothing else in the file moves. True when there was one.
bool scrubPlace(Uint8List mp4) {
  var found = false;
  for (var i = 4; i + 12 < mp4.length; i++) {
    if (mp4[i] != 0xA9 || mp4[i + 1] != 0x78 || mp4[i + 2] != 0x79 || mp4[i + 3] != 0x7A) continue;
    final size = ByteData.sublistView(mp4, i - 4, i).getUint32(0), end = i - 4 + size;
    final sign = mp4[i + 8]; // after the text's length and language, two bytes each
    if (size < 16 || size > 128 || end > mp4.length || (sign != 0x2B && sign != 0x2D)) continue;
    mp4.setAll(i, ascii.encode('free')); // a box every reader skips
    mp4.fillRange(i + 4, end, 0);
    found = true;
  }
  return found;
}

/// Bytes the gift would take as it is stored.
Future<int> tbookSize(Book b, Directory dir) async {
  var n = 0;
  for (final (_, f) in await tbookMedia(b, dir)) {
    n += await f.length();
  }
  return n;
}

/// The route was drawn from every photo of the trip: the gift keeps the positions [shown] photos have, and the numbered
/// stops the page prints. Where the trip started (often home) stays only as near as the small locator globe can show.
void _giftMap(Map<String, dynamic> m, Set<(double, double)> shown) {
  List kept(Object? pts) => [for (final p in pts as List? ?? const []) if (shown.contains(((p[0] as num).toDouble(), (p[1] as num).toDouble()))) p];
  final at = {for (final s in m['stops'] as List? ?? const []) s['n']: [s['lat'], s['lng']]};
  if (m['pts'] != null) {
    final pts = kept(m['pts']);
    m['pts'] = pts.length > 1 ? pts : at.values.toList(); // the page draws nothing with fewer than two
  }
  for (final l in m['legs'] as List? ?? const []) {
    final pts = kept(l['pts']);
    l['pts'] = pts.isEmpty ? [at[l['n']]] : pts;
  }
  if (m['from'] is List) m['from'] = [for (final v in m['from'] as List) (v as num).round()];
}

/// The book as the receiver gets it: unlocked, gifted, nothing of the giver's AI jobs, and each video reduced to the clip
/// that travels (the original video is not in the file: its range is 0..clip length).
Map<String, dynamic> giftJson(Book b, {String? giver}) {
  final j = jsonDecode(jsonEncode(b.toJson())) as Map<String, dynamic>;
  // only the photos the book shows travel: the pool also holds the time and place of every other photo of the trip
  final used = shownIds(b);
  j['pool'] = [for (final p in j['pool'] as List) if (used.contains(((p as Map)['shot'] as Map)['id'])) p];
  // nothing else may point at the photos left behind: the receiver's 처음대로 is the book as it was given
  j['original'] = j['pages'];
  j['spare'] = const <Object>[];
  if (j['picks'] is List) j['picks'] = [for (final p in j['picks'] as List) if (p is Map && used.contains(p['id'])) p];
  final len = {for (final c in b.clips) if (used.contains(c.id)) c.id: c.endMs - c.startMs};
  // where the photos were taken travels only when the book itself shows it (a 다닌 길 page draws the route and its pins)
  final route = b.pages.any((p) => p.layout.contains('/route'));
  if (!route) j.remove('map');
  if (j['map'] case final Map<String, dynamic> m) _giftMap(m, {for (final c in b.pool) if (used.contains(c.id) && c.shot.lat != null && c.shot.lng != null) (r5(c.shot.lat!), r5(c.shot.lng!))});
  final printed = jsonEncode([for (final p in b.pages) p.text]);
  for (final p in j['pool'] as List) {
    final shot = (p as Map<String, dynamic>)['shot'] as Map<String, dynamic>;
    if (!route) {
      shot['lat'] = shot['lng'] = null;
      if (p['place'] is String && !printed.contains((p['place'] as String).trim())) p['place'] = null; // a neighbourhood no page names
    }
    shot['rel'] = ''; // the folder on the giver's phone
    final l = len[shot['id']];
    if (l != null) shot['dur'] = l;
  }
  j['clips'] = [for (final e in len.entries) {'id': e.key, 'startMs': 0, 'endMs': e.value, 'file': null}];
  if (!used.contains(j['cover'])) j['cover'] = used.firstOrNull; // the shelf shows it until the cover page is drawn
  // what the giver typed or the AI wrote for photos left out stays home; the pages carry their own text
  j['texts'] = {for (final e in b.texts.entries) e.key: {'titles': e.value.titles, 'captions': const <String, String>{}, 'chapterLines': const <String, String>{}, 'essay': ''}};
  j
    ..['pickLines'] = const <String, String>{}
    ..['must'] = const <String>[]
    ..['groups'] = const <Object>[];
  (j['opts'] as Map<String, dynamic>)
    ..['who'] = null
    ..['about'] = '';
  for (final k in ['job', 'pickJob', 'aiError', 'aiPicksReady', 'aiPagesReady', 'nextPendingAt', 'purchaseToken']) {
    j.remove(k);
  }
  j
    ..['stage'] = 'written'
    ..['unlocked'] = true
    ..['aiPickPending'] = false
    ..['aiLayoutPending'] = false
    ..['jobFix'] = false
    ..['provisionalEdited'] = false
    ..['pickSentIds'] = const <String>[]
    ..['pendingAttempts'] = 0
    ..['gifted'] = true
    ..['giftFrom'] = (giver ?? '').trim().isEmpty ? null : giver!.trim();
  return j;
}

/// Writes the gift to [out]. [shrink] re-encodes photos to [smallLong] px (a smaller file for a chat app).
Future<File> packTbook({required Book book, required Directory bookDir, required File out, String? giver, bool shrink = false}) async {
  if (!book.unlocked || !book.written) throw const TbookError('받은 책만 선물할 수 있어요');
  if (book.gifted) throw const TbookError('선물 받은 책은 다시 선물할 수 없어요');
  final media = await tbookMedia(book, bookDir);
  final tmp = shrink ? await Directory.systemTemp.createTemp('tbook') : null;
  final enc = ZipFileEncoder();
  try {
    await out.parent.create(recursive: true);
    enc.create(out.path);
    final manifest = {'format': 'tbook', 'version': tbookVersionOf(book), 'app': '여행 한 권', 'title': book.title, 'bookId': book.id, 'shrunk': shrink, if ((giver ?? '').trim().isNotEmpty) 'giver': giver!.trim()};
    // everything is stored, never deflated: the importer refuses compressed entries (a small file that unpacks huge)
    enc.addArchiveFile(ArchiveFile.bytes('manifest.json', utf8.encode(jsonEncode(manifest)))..compression = CompressionType.none);
    enc.addArchiveFile(ArchiveFile.bytes('book.json', utf8.encode(jsonEncode(giftJson(book, giver: giver))))..compression = CompressionType.none);
    // a smaller version: all the photos in one background isolate (one core for a while, never the UI thread)
    final small = shrink ? await _shrinkAll([for (final (n, f) in media) if (n.startsWith('img/')) (n, f.path)], tmp!.path) : const <String, String>{};
    for (final (name, f) in media) {
      if (name.startsWith('vid/')) {
        final clip = await f.readAsBytes();
        if (scrubPlace(clip)) {
          enc.addArchiveFile(ArchiveFile.bytes(name, clip)..compression = CompressionType.none);
          continue;
        }
      }
      await enc.addFile(small[name] == null ? f : File(small[name]!), name, 0); // jpg and mp4 are compressed already: stored
    }
    await enc.close();
  } catch (_) {
    try {
      await enc.close();
    } catch (_) {}
    if (await out.exists()) await out.delete();
    rethrow;
  } finally {
    if (tmp != null && await tmp.exists()) await tmp.delete(recursive: true);
  }
  return out;
}

/// [photos] = (name in the zip, path) -> name -> path of the smaller copy made under [outDir] (photos already small, or that
/// cannot be decoded, are left out and travel as they are).
Future<Map<String, String>> _shrinkAll(List<(String, String)> photos, String outDir) => Isolate.run(() {
      final out = <String, String>{};
      for (final (name, path) in photos) {
        final im = img.decodeJpg(File(path).readAsBytesSync());
        if (im == null) continue;
        final long = im.width > im.height ? im.width : im.height;
        if (long <= smallLong) continue;
        final r = img.copyResize(im, width: im.width >= im.height ? smallLong : null, height: im.height > im.width ? smallLong : null);
        final dst = File('$outDir/${name.substring(4)}')..writeAsBytesSync(img.encodeJpg(r, quality: 80));
        out[name] = dst.path;
      }
      return out;
    });

/// Opens [file] and checks it without writing anything: the manifest, the book JSON and every entry name and size.
/// Returns the parsed book, the media entries to copy and [close] (the file stays open until the entries are read).
/// Throws [TbookError] (with the file already closed).
typedef TbookRead = ({Book book, List<ArchiveFile> media, Future<void> Function() close, String? giver, String? bookId});

TbookRead readTbook(File file) {
  if (!file.existsSync()) throw const TbookError('파일을 열 수 없어요');
  final size = file.lengthSync();
  if (size > tbookMaxFile) throw const TbookError('책 파일이 너무 커요 (600MB까지)');
  if (size < 64) throw const TbookError('여행 한 권 책 파일이 아니에요');
  final input = InputFileStream(file.path);
  try {
    return _check(input);
  } catch (_) {
    input.closeSync();
    rethrow;
  }
}

TbookRead _check(InputFileStream input) {
  final Archive zip;
  try {
    zip = ZipDecoder().decodeStream(input);
  } catch (_) {
    throw const TbookError('여행 한 권 책 파일이 아니에요');
  }
  final files = zip.files.where((f) => f.isFile).toList();
  if (files.length > _maxEntries) throw const TbookError('파일이 이상해요 (쪽수가 너무 많아요)');
  var total = 0;
  ArchiveFile? manifest, bookFile;
  final media = <ArchiveFile>[];
  for (final f in files) {
    final name = f.name;
    // everything in a real gift is stored: a compressed entry may unpack to far more than it says, so it is refused
    if (f.isCompressed) throw const TbookError('파일이 이상해요 (압축된 항목이 있어요)');
    if (f.size > _maxEntry || name.endsWith('.json') && f.size > _maxJson) throw const TbookError('파일 안에 너무 큰 항목이 있어요');
    total += f.size;
    if (total > _maxTotal) throw const TbookError('책 파일이 너무 커요');
    if (name == 'manifest.json') {
      manifest = f;
    } else if (name == 'book.json') {
      bookFile = f;
    } else if (_mediaName.hasMatch(name)) {
      media.add(f);
    } else {
      // an unexpected name (a path out of the folder, a hidden file, anything else) is refused, never written
      throw const TbookError('파일이 이상해요 (모르는 항목이 있어요)');
    }
  }
  if (manifest == null || bookFile == null) throw const TbookError('여행 한 권 책 파일이 아니에요');
  final Map<String, dynamic> m;
  try {
    m = jsonDecode(utf8.decode(manifest.content)) as Map<String, dynamic>;
  } catch (_) {
    throw const TbookError('여행 한 권 책 파일이 아니에요');
  }
  if (m['format'] != 'tbook') throw const TbookError('여행 한 권 책 파일이 아니에요');
  final v = m['version'];
  if (v is! int || v < 1) throw const TbookError('여행 한 권 책 파일이 아니에요');
  if (v > tbookVersion) throw const TbookError('더 새로운 앱으로 만든 책이에요. 앱을 업데이트한 뒤 다시 열어 주세요');
  final Book book;
  try {
    final j = jsonDecode(utf8.decode(bookFile.content)) as Map<String, dynamic>;
    book = Book.fromJson(j);
  } catch (_) {
    throw const TbookError('책 내용을 읽을 수 없어요');
  }
  if (book.pages.isEmpty || book.pages.length > _maxPages || book.title.length > 200) throw const TbookError('책 내용이 이상해요');
  if (!book.gifted) throw const TbookError('선물용으로 만든 책 파일이 아니에요');
  // every photo a page uses must be in the file: a book with holes is not opened
  final have = {for (final f in media) f.name};
  for (final p in book.pages) {
    for (final id in p.ids) {
      if (!have.contains('img/${fileIdOf(id)}.jpg')) throw const TbookError('책 파일에 사진이 빠져 있어요');
    }
  }
  String? text(Object? v) => v is String && v.trim().isNotEmpty && v.length <= 200 ? v.trim() : null;
  return (book: book, media: media, close: () async => input.close(), giver: text(m['giver']) ?? book.giftFrom, bookId: text(m['bookId']));
}

/// Same rule as pipeline.dart fileId (the pure core cannot import the pipeline).
String fileIdOf(String id) => id.replaceAll(RegExp(r'[^\w-]'), '_');

/// What the arrival screen shows before anything is written: the title, the sender, the book's own id, the page count.
typedef TbookInfo = ({String title, String? giver, String? bookId, int pages, int bytes});

/// Reads and checks [file] without writing anything; throws [TbookError].
Future<TbookInfo> peekTbook(File file) async {
  final r = readTbook(file);
  try {
    return (title: r.book.title, giver: r.giver, bookId: r.bookId, pages: r.book.pages.length, bytes: file.lengthSync());
  } finally {
    await r.close();
  }
}

/// The book on the shelf that came from the same gift (or is the giver's own copy), or null. A second import of the
/// same .tbook is offered "있는 책 열기 / 한 권 더 꽂기" instead of a silent duplicate.
Book? findGiftDuplicate(Iterable<Book> shelf, String? bookId) {
  if (bookId == null) return null;
  return shelf.where((b) => b.id == bookId || b.giftBookId == bookId).firstOrNull;
}

/// Imports [file] as a new book with id [newId] under [booksRoot]: validated first, copied into a temp folder, moved
/// into place only when complete. The receiver's copy is unlocked, gifted, and keeps the giver's name.
Future<Book> importTbook({required File file, required Directory booksRoot, required String newId, void Function(double)? onProgress}) async {
  final r = readTbook(file);
  final book = r.book;
  final dest = Directory('${booksRoot.path}/$newId'), tmp = Directory('${booksRoot.path}/$newId.incoming');
  try {
    if (await tmp.exists()) await tmp.delete(recursive: true);
    var done = 0;
    for (final f in r.media) {
      onProgress?.call(done++ / (r.media.length + 1));
      final target = File('${tmp.path}/${f.name}'); // the name matched _mediaName: img/ or vid/ plus a plain file name
      await target.parent.create(recursive: true);
      // straight to disk (a gift of hundreds of MB never sits in memory); the size is checked on what was written
      final o = OutputFileStream(target.path);
      try {
        f.writeContent(o);
      } finally {
        await o.close();
      }
      if (await target.length() > _maxEntry) throw const TbookError('파일 안에 너무 큰 항목이 있어요');
      if (f.name.startsWith('vid/')) await target.copy('${tmp.path}/${f.name.replaceFirst('.mp4', '.orig.mp4')}'); // the source of later trims
    }
    final b = Book.fromJson({...book.toJson(), 'id': newId})
      ..giftFrom = r.giver
      ..giftBookId = r.bookId;
    await File('${tmp.path}/book.json').writeAsString(jsonEncode(b.toJson()), flush: true);
    await tmp.rename(dest.path);
    onProgress?.call(1);
    return b;
  } catch (e) {
    if (await tmp.exists()) await tmp.delete(recursive: true);
    if (e is TbookError) rethrow;
    throw const TbookError('책을 저장하지 못했어요. 저장 공간을 확인해 주세요');
  } finally {
    await r.close();
  }
}
