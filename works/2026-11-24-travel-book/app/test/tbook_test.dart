// 책 선물하기: the .tbook round trip, what the importer refuses, and what a gifted book may not do.
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:archive/archive.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/book/shelf_of.dart';
import 'package:tripbook/core/book.dart';
import 'package:tripbook/core/edit.dart';
import 'package:tripbook/core/library.dart';
import 'package:tripbook/core/models.dart';
import 'package:tripbook/core/plan_check.dart';
import 'package:tripbook/core/tbook.dart';

Candidate _c(String id, {bool video = false}) => Candidate(
    Shot(id: id, utc: DateTime.utc(2026, 6, 12, 1), isVideo: video, durationMs: video ? 20000 : 0, w: 4, h: 3),
    sharp: 500, luma: 120, dhash: 1, local: DateTime(2026, 6, 12, 10));

Book _book({bool unlocked = true}) => Book(
    id: 'giver1', from: DateTime(2026, 6, 12), to: DateTime(2026, 6, 14), opts: BookOptions(), theme: 'a',
    pool: [_c('p1'), _c('p2'), _c('v1', video: true)], picks: [const Pick('p1', '', 90), const Pick('p2', '', 80), const Pick('v1', '', 70)],
    clips: [const Clip('v1', 4000, 8000)], title: '제주', cover: 'p1', stage: 'written', unlocked: unlocked, job: 'job-secret',
    pages: [
      PageSpec('a/c-bleed', ['p1'], text: {'title': '제주'}),
      PageSpec('a/strip3', ['p2', 'v1'], text: {'cap': '협재'}),
    ]);

Future<Directory> _dir(Book b) async {
  final root = await Directory.systemTemp.createTemp('tbook');
  final d = Directory('${root.path}/${b.id}');
  for (final id in ['p1', 'p2', 'v1']) {
    await File('${d.path}/img/$id.jpg').create(recursive: true).then((f) => f.writeAsBytes(List.filled(2000, 7)));
  }
  await File('${d.path}/vid/v1.mp4').create(recursive: true).then((f) => f.writeAsBytes(List.filled(3000, 9)));
  return d;
}

/// A zip with every entry stored (as a real gift is); [deflate] = true compresses them (a hostile or foreign one).
Future<File> _zip(Directory dir, List<(String, List<int>)> entries, {bool deflate = false}) async {
  final a = Archive();
  for (final (n, d) in entries) {
    a.addFile(ArchiveFile.bytes(n, d)..compression = deflate ? CompressionType.deflate : CompressionType.none);
  }
  final f = File('${dir.path}/x-${entries.length}-${entries.first.$1.hashCode}-$deflate.tbook');
  await f.writeAsBytes(ZipEncoder().encodeBytes(a, level: deflate ? DeflateLevel.defaultCompression : DeflateLevel.none));
  return f;
}

List<int> _j(Object o) => utf8.encode(jsonEncode(o));
Map<String, Object?> _manifest([int v = 1, String format = 'tbook']) => {'format': format, 'version': v};

void main() {
  late Directory tmp;
  setUp(() async => tmp = await Directory.systemTemp.createTemp('tbt'));
  tearDown(() async {
    if (await tmp.exists()) await tmp.delete(recursive: true);
  });

  test('a book packs, opens as a gifted copy, and keeps its media, text, clips and the giver\'s name', () async {
    final b = _book(), d = await _dir(b);
    final out = await packTbook(book: b, bookDir: d, out: File('${tmp.path}/g.tbook'), giver: ' 민지 ');
    final root = Directory('${tmp.path}/me')..createSync();
    final got = await importTbook(file: out, booksRoot: root, newId: 'recv9');
    expect(got.id, 'recv9');
    expect((got.gifted, got.unlocked, got.giftFrom, got.written), (true, true, '민지', true));
    expect(got.pages[1].text['cap'], '협재');
    expect(got.job, isNull); // nothing of the giver's AI job travels
    expect(got.pool.firstWhere((c) => c.id == 'v1').shot.durationMs, 4000); // the clip is all the receiver has
    expect((got.clips.single.startMs, got.clips.single.endMs), (0, 4000));
    final dest = '${root.path}/recv9';
    for (final n in ['img/p1.jpg', 'img/p2.jpg', 'vid/v1.mp4', 'vid/v1.orig.mp4', 'book.json']) {
      expect(File('$dest/$n').existsSync(), isTrue, reason: n);
    }
    expect(Book.fromJson(jsonDecode(File('$dest/book.json').readAsStringSync()) as Map<String, dynamic>).gifted, isTrue);
    expect(Directory('${root.path}/recv9.incoming').existsSync(), isFalse);
    expect(await tbookSize(b, d), 2000 * 3 + 3000);
  });

  test('privacy: a photo or video taken out of the book does not travel, and neither do places or the giver\'s notes', () async {
    final b = _book()
      ..map = {'pts': [[33.1, 126.1]]}
      ..mustInclude = {'gone'}
      ..texts = {'short': const WriteResult(['제주'], {'gone': '뺀 사진 글'}, {'2026-06-12': '첫날'}, '일기')}
      ..clips = [const Clip('v1', 4000, 8000), const Clip('gone', 0, 3000)];
    b.opts
      ..who = '연인·부부'
      ..about = '기념일 여행';
    b.pool.addAll([
      Candidate(Shot(id: 'gone', utc: DateTime.utc(2026, 6, 12, 2), lat: 33.123456, lng: 126.123456, relPath: 'DCIM/Secret/'), sharp: 1, luma: 1, dhash: 1, local: DateTime(2026, 6, 12, 11)),
      Candidate(Shot(id: 'p3', utc: DateTime.utc(2026, 6, 12, 3), lat: 33.654321, lng: 126.654321, relPath: 'DCIM/Secret/'), sharp: 1, luma: 1, dhash: 1, place: '우리 동네', local: DateTime(2026, 6, 12, 12)),
    ]);
    b.pages.last.ids.add('p3');
    b.cover = 'gone'; // the cover photo was swapped
    final d = await _dir(b);
    for (final n in ['img/gone.jpg', 'vid/gone.mp4', 'img/p3.jpg']) {
      await File('${d.path}/$n').create(recursive: true).then((f) => f.writeAsBytes(List.filled(50, 1)));
    }
    final r = readTbook(await packTbook(book: b, bookDir: d, out: File('${tmp.path}/p.tbook')));
    await r.close();
    expect([for (final f in r.media) f.name], ['img/p1.jpg', 'img/p2.jpg', 'img/p3.jpg', 'img/v1.jpg', 'vid/v1.mp4']);
    expect(r.book.cover, 'p1');
    final raw = jsonEncode(giftJson(b));
    for (final s in ['gone', 'Secret', '33.', '126.', '뺀 사진 글', '일기', '기념일', '연인', '우리 동네']) {
      expect(raw.contains(s), isFalse, reason: s);
    }
    b.pages.last.text['cap'] = '우리 동네 저녁'; // the page prints it: the name may travel
    expect(jsonEncode(giftJson(b)['pool']).contains('우리 동네'), isTrue);
    // a book with a 다닌 길 page shows the route: its places travel, still only for photos the book has
    b.pages = [b.pages.first, PageSpec('a/route', b.pages.last.ids)];
    b.map = {
      'pts': [[33.65432, 126.65432], [33.12346, 126.12346]], // p3's, and the one left out
      'stops': [{'n': 1, 'lat': 33.6, 'lng': 126.6, 'label': 'x'}, {'n': 2, 'lat': 33.2, 'lng': 126.2, 'label': 'y'}],
      'legs': [{'n': 1, 'pts': [[33.65432, 126.65432], [33.12346, 126.12346]]}, {'n': 2, 'pts': [[33.12346, 126.12346]]}],
      'from': [37.56654, 126.97796],
    };
    final m = giftJson(b)['map'] as Map;
    expect(m['pts'], [[33.6, 126.6], [33.2, 126.2]], reason: 'one shown photo is no line: the printed stops stand in');
    expect([for (final l in m['legs'] as List) l['pts']], [[[33.65432, 126.65432]], [[33.2, 126.2]]]);
    expect(m['from'], [38, 127], reason: 'home stays rough');
    expect((b.map!['from'] as List).first, 37.56654, reason: "the giver's book is untouched");
    final shown = jsonEncode(giftJson(b));
    expect((shown.contains('33.654321'), shown.contains('33.123456'), shown.contains('"pts"')), (true, false, true));
  });

  test('privacy: the place inside a clip is blanked, the rest of the file stays', () async {
    final place = ascii.encode('+33.4500+126.5600/');
    List<int> box(List<int> type, List<int> body) => [...(ByteData(4)..setUint32(0, 8 + body.length)).buffer.asUint8List(), ...type, ...body];
    final xyz = box([0xA9, 0x78, 0x79, 0x7A], [0, place.length, 0x15, 0xC7, ...place]);
    final head = box(ascii.encode('ftyp'), ascii.encode('isom')), tail = box(ascii.encode('mdat'), [0xA9, 0x78, 0x79, 0x7A, 1, 2, 3, 4, 5, 6, 7, 8, 9, 9]);
    final b = _book(), d = await _dir(b);
    await File('${d.path}/vid/v1.mp4').writeAsBytes([...head, ...xyz, ...tail]);
    final r = readTbook(await packTbook(book: b, bookDir: d, out: File('${tmp.path}/v.tbook')));
    final got = r.media.firstWhere((f) => f.name == 'vid/v1.mp4').content;
    await r.close();
    expect(got, [...head, 0, 0, 0, xyz.length, ...ascii.encode('free'), ...List.filled(xyz.length - 8, 0), ...tail]);
    expect(await File('${d.path}/vid/v1.mp4').readAsBytes(), [...head, ...xyz, ...tail], reason: 'the giver\'s own clip is untouched');
  });

  test('a locked preview or a gifted book cannot be gifted', () async {
    final locked = _book(unlocked: false), d = await _dir(locked);
    await expectLater(packTbook(book: locked, bookDir: d, out: File('${tmp.path}/a.tbook')), throwsA(isA<TbookError>()));
    final gifted = _book()..gifted = true;
    await expectLater(packTbook(book: gifted, bookDir: d, out: File('${tmp.path}/b.tbook')), throwsA(isA<TbookError>()));
    expect(File('${tmp.path}/a.tbook').existsSync(), isFalse);
  });

  Future<void> refused(File f, [String? part]) async {
    final root = Directory('${tmp.path}/root')..createSync(recursive: true);
    await expectLater(importTbook(file: f, booksRoot: root, newId: 'n1'), throwsA(isA<TbookError>().having((e) => e.message, 'message', contains(part ?? ''))));
    expect(root.listSync(), isEmpty, reason: 'nothing is left behind');
  }

  final good = giftJson(_book());
  final media = [('img/p1.jpg', [1, 2, 3]), ('img/p2.jpg', [1, 2, 3]), ('vid/v1.mp4', [1])];

  test('import: a path out of the folder is refused and nothing is written (zip-slip)', () async {
    for (final bad in ['../evil.jpg', 'img/../../evil.jpg', '/abs/evil.jpg', 'img/..\\x.jpg', 'img/.hidden', 'other/p1.jpg', 'img/a b.jpg']) {
      await refused(await _zip(tmp, [('manifest.json', _j(_manifest())), ('book.json', _j(good)), ...media, (bad, [1])]), '이상해요');
    }
    expect(File('${tmp.path}/evil.jpg').existsSync(), isFalse);
  });

  test('import: not a tbook, bad JSON, a newer version, a book with missing photos, a foreign book', () async {
    final notZip = File('${tmp.path}/n.tbook')..writeAsBytesSync(List.filled(500, 3));
    await refused(notZip, '책 파일이 아니에요');
    await refused(File('${tmp.path}/none.tbook'), '열 수 없어요');
    await refused(await _zip(tmp, [('manifest.json', _j(_manifest())), ('book.json', utf8.encode('{not json')), ...media]), '읽을 수 없어요');
    await refused(await _zip(tmp, [('manifest.json', _j(_manifest(9))), ('book.json', _j(good)), ...media]), '업데이트');
    await refused(await _zip(tmp, [('manifest.json', _j(_manifest(1, 'other'))), ('book.json', _j(good)), ...media]), '책 파일이 아니에요');
    await refused(await _zip(tmp, [('manifest.json', _j(_manifest())), ('book.json', _j(good)), media.first]), '빠져');
    await refused(await _zip(tmp, [('manifest.json', _j(_manifest())), ('book.json', _j({...good, 'gifted': false})), ...media]), '선물용');
    await refused(await _zip(tmp, [('book.json', _j(good)), ...media]), '책 파일이 아니에요');
  });

  test('import: a compressed entry (it may unpack to far more than it says) and an oversized json are refused', () async {
    await refused(await _zip(tmp, [('manifest.json', _j(_manifest())), ('book.json', _j(good)), ...media], deflate: true), '압축');
    final bigJson = Uint8List(2 * 1024 * 1024 + 10);
    await refused(await _zip(tmp, [('manifest.json', _j(_manifest())), ('book.json', bigJson), ...media]), '너무 큰');
  });

  test('import: an entry over the size limit is refused', () async {
    final big = Uint8List(81 * 1024 * 1024);
    await refused(await _zip(tmp, [('manifest.json', _j(_manifest())), ('book.json', _j(good)), ('img/p1.jpg', big), ...media.skip(1)]), '너무 큰');
  }, timeout: const Timeout(Duration(minutes: 3))); // an 81 MB entry: slow on a loaded PC

  test('a gifted book keeps its photos (no swap, add or remove) but its size, text and clips stay editable; it is never counted', () async {
    final g = _book()..gifted = true;
    final e = BookEdit(g, const []);
    e.swap(1, 0, 'p1');
    expect(e.b.pages[1].ids, ['p2', 'v1']);
    expect(e.remove(1, 0, ['p1']), RemoveResult.kept);
    expect(e.b.pages[1].ids, ['p2', 'v1']);
    e.setCrop(1, 0, '20% 30% 2.00');
    expect(e.b.pages[1].crop[0], '20% 30% 2.00');
    e.setText(1, 'cap', '바다');
    expect(e.setTrim('v1', 500, 2500, movedStart: true)!.endMs, 2500);
    final shelf = shelfOf(g, tmp.path);
    expect(shelf.gifted, isTrue);
    expect(freeLeft([shelf, shelf]), 2); // two gifts use none of the free books
    expect(canStartPreview([shelf, shelf, shelf]), isTrue); // and are no locked previews
  });

  test('the sender name and the book id travel in the manifest; the receiver keeps both, and a second import is spotted', () async {
    final b = _book(), d = await _dir(b);
    final out = await packTbook(book: b, bookDir: d, out: File('${tmp.path}/g2.tbook'), giver: ' 민지 ');
    final info = await peekTbook(out);
    expect((info.title, info.giver, info.bookId, info.pages), ('제주', '민지', 'giver1', 2));
    final root = Directory('${tmp.path}/me2')..createSync();
    final got = await importTbook(file: out, booksRoot: root, newId: 'recv1');
    expect((got.giftFrom, got.giftBookId), ('민지', 'giver1'));
    // survives a save and load
    expect(Book.fromJson(jsonDecode(File('${root.path}/recv1/book.json').readAsStringSync()) as Map<String, dynamic>).giftBookId, 'giver1');
    expect(findGiftDuplicate([got], info.bookId)?.id, 'recv1');
    expect(findGiftDuplicate([got], 'other'), isNull);
    expect(findGiftDuplicate([got], null), isNull);
    expect(findGiftDuplicate([_book()], 'giver1'), isNotNull); // the giver's own phone has it too
    // no name given: none shown
    final anon = await packTbook(book: b, bookDir: d, out: File('${tmp.path}/g3.tbook'));
    expect((await peekTbook(anon)).giver, isNull);
  });
}
