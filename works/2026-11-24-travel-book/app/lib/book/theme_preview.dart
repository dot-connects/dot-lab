// 어떤 책으로 만들까요? (mockup r33 1A): a small sample book per theme (cover + 4 typical inner pages) made from the
// bundled sample travel photos (assets/samples, operator 12-02: never the person's own) and the mockup's sample words,
// rendered by the real book runtime to page images.
import 'dart:io';

import 'package:flutter/services.dart' show rootBundle;
import 'package:path_provider/path_provider.dart';

import '../core/book.dart';
import '../core/book_layout.dart' show monthsEn;
import '../core/default_cover.dart';
import '../core/models.dart' show LayoutDef, PageSpec;
import '../core/paginate.dart' show koPeriod, numPeriod;
import '../pipeline.dart' show fileId;
import '../ui/tokens.dart' show weekdays;
import 'exporter.dart';
import 'font_store.dart';

/// The bundled sample photos (assets/samples/SOURCES.md), best cover first.
const samplePhotoIds = ['s07', 's01', 's03', 's05', 's02', 's04', 's06', 's08', 's09', 's10'];

/// Asset path of a sample photo.
String samplePhotoAsset(String id) => 'assets/samples/$id.jpg';

/// Renders theme [theme]'s sample pages with [title] on the cover; page image paths, cover first.
typedef ThemeRender = Future<List<String>> Function(String theme, String title);

/// One sample page: layout id, its sample photos, words, what the page shows (under the page). The words were written
/// looking at these photos: the preview is where the app promises that the words follow the pictures.
typedef SamplePage = (String layout, List<String> ids, Map<String, String> text, String role);

String _md(DateTime t) => '${t.month}월 ${t.day}일';

/// The sample book of [theme] ([0] is the cover; its empty 'title' becomes the trip's), dated with the trip's own days.
List<SamplePage> samplePagesOf(String theme, {DateTime? from, DateTime? to}) {
  final s = from ?? DateTime(2026, 6, 12), e = to ?? (from == null ? DateTime(2026, 6, 14) : from);
  final d = e.isAfter(s) ? DateTime(s.year, s.month, s.day + 1) : s; // the day the inner pages tell
  final nth = e.isAfter(s) ? '둘째 날' : '첫째 날', wd = '${weekdays[d.weekday - 1]}요일', ko = koPeriod(s, e), num = numPeriod(s, e);
  return switch (theme) {
    'a' => [
        ('a/c-plate', ['s07'], {'title': '', 'period': ko}, '표지'),
        ('a/op-bleed', ['s10'], {'dayline': nth, 'day': '${_md(d)} $wd, 능선 걷기'}, '하루를 여는 쪽'),
        ('a/square', ['s06'], {'cap': '풀이 무릎까지 자란 언덕'}, '사진 한 장과 한 줄'),
        ('a/lead3', ['s05', 's04', 's08'], {'cap': '저녁 먹으러 나간 골목. 꼬치를 서서 먹고 걸어왔다.'}, '석 장'),
        ('a/plate-text', ['s02'], {'cap': '해 질 무렵, 전망 바위', 'body': '바위까지 한 시간 사십 분이 걸렸다. 올라온 사람은 우리뿐이었다. 해가 산 뒤로 넘어갈 때까지 내려오지 않았다.'}, '글이 있는 쪽'),
      ],
    'photo' => [
        ('photo/c1', ['s05'], {'title': '', 'period': num}, '표지'),
        ('photo/op', ['s01'], {'day': '섬, ${_md(d)}'}, '하루를 여는 쪽'),
        ('photo/top2', ['s03', 's08', 's07'], {}, '석 장을 맞붙여'),
        ('photo/seq3', ['s10', 's02', 's06'], {}, '걸어가며 석 장'),
        ('photo/n2', ['s04', 's05'], {}, '밤은 검은 쪽'),
      ],
    'album' => [
        ('album/cover-board', ['s06'], {'title': '', 'period': num, 'memo': '둘이서, 렌터카로'}, '표지'),
        ('album/day-road', ['s03', 's09'], {'dayline': '$nth · 구시가', 'stamp': '${monthsEn[d.month - 1]} ${d.day}', 'memo': '돌길. 운동화 신길 잘했다'}, '하루를 여는 쪽'),
        ('album/offset', ['s10', 's02'], {'memo': '올라갈 때, 해 질 때'}, '두 장을 비껴 붙여'),
        ('album/satellite', ['s05', 's08', 's04'], {'memo': '꼬치 다섯 개, 서서 먹음'}, '석 장과 메모'),
        ('album/pano', ['s01', 's07'], {'memo': '배로 십오 분. 발만 담그고 나옴'}, '가로로 길게'),
      ],
    'b' => [
        ('b/c-window', ['s10'], {'title': '', 'period': ko, 'count': '아홉 곳, 사진 서른한 장'}, '표지'),
        ('b/op-times', ['s09'], {'dayline': nth, 'day': '${_md(d)} $wd', 'times': '09:20  언덕길\n11:00  풀밭\n14:30  능선\n16:40  전망 바위'}, '하루를 여는 쪽'),
        ('b/e-wide', ['s01'], {'no': '01', 'place': '모래섬', 'meta': '${_md(s)} · 배로 십오 분', 'memo': '물이 맑아서 발만 담갔다. 돌아가는 배는 네 시.'}, '장소 한 곳'),
        ('b/e-two', ['s03', 's05'], {'no': '05', 'place': '구시가 골목', 'meta': '${_md(d)} · 저녁', 'memo': '돌길을 따라 한 바퀴. 해가 지니 간판에 불이 들어왔다.'}, '장소 한 곳, 두 장'),
        ('b/e-pair', ['s08', 's04'], {'no': '06', 'place': '야시장', 'meta': '${_md(d)} · 밤', 'memo': '숙소 가는 길에 들렀다. 꼬치 다섯 개를 사서 서서 먹었다.'}, '장소 한 곳, 세로 두 장'),
      ],
    'c' => [
        ('c/cover-kraft', [], {'title': '', 'period': num}, '표지'),
        ('c/day-route', ['s09'], {'date': '${_md(d)} $wd', 'dayline': '$nth · 언덕', 'times': '09:20\n11:00\n14:30\n16:40', 'stops': '언덕길\n풀밭\n능선\n전망 바위'}, '하루를 여는 쪽'),
        ('c/entry-big', ['s01'], {'date': _md(s), 'time': '14:20', 'no': '1', 'place': '모래섬', 'area': '배로 십오 분', 'note': '물이 맑아서 발만 담갔다.'}, '장소 한 곳'),
      ],
    'diary' => [
        ('diary/c-window', ['s02'], {'title': '', 'period': ko}, '표지'),
        ('diary/op-photo', ['s06'], {'date': '${_md(d)} $wd', 'place': '풀밭 언덕', 'body': '아침에 빵을 사 들고 언덕으로 갔다. 바람이 세서 풀이 한쪽으로 누웠다. 모자를 두 번 놓쳤다.'}, '하루를 여는 쪽'),
        ('diary/text-photo', ['s10'], {'body': '점심을 먹고 능선을 걸었다. 지도에는 한 시간이라고 나왔는데 두 시간이 걸렸다. 쉬는 곳마다 앉았기 때문이다.\n\n가방에 넣어 둔 귤이 두 개 남아 있었다. 하나는 올라가면서, 하나는 다 올라가서 먹었다.'}, '글이 이끄는 쪽'),
        ('diary/notes', ['s05'], {'w1': '저녁', 'b1': '골목 끝 가게에서 국수를 먹었다. 주인이 창가 자리를 내줬다.', 'w2': '밤', 'b2': '나오니 간판에 불이 다 들어와 있었다. 숙소까지 걸어서 이십 분, 한 번도 안 쉬고 걸었다.'}, '짧은 일기 둘'),
        ('diary/quote', ['s09'], {'line': '“조금만 더 가면 나온대.”'}, '기억에 남은 한 문장'),
      ],
    'mag' => [
        ('mag/c-mast', ['s08'], {'mast': 'TRAVEL', 'period': ko, 'title': '', 'lines': '구시가에서 하루\n능선까지 하루\n섬에서 반나절'}, '표지'),
        ('mag/op-spread', ['s07'], {'kicker': 'Part Two — Ridge', 'title': '능선까지', 'deck': '올라가는 데 두 시간, 내려오는 데 한 시간이 걸렸다', 'credit': '${_md(d)} $wd · 능선'}, '꼭지를 여는 쪽'),
        ('mag/wide-text', ['s05'], {'cap': '해가 진 뒤의 구시가', 'body': '두 시에 도착해서 밤 열 시까지 걸었습니다. 평일이라 골목에는 사람이 거의 없었고, 가게는 절반쯤 문을 닫았습니다.\n해가 지자 간판에 하나씩 불이 들어왔습니다. 야시장 쪽에서 연기가 올라와 그쪽으로 걸어갔습니다. 꼬치를 서서 먹고, 같은 집에서 세 번을 더 사 먹었습니다.'}, '기사 본문'),
        ('mag/pair-text', ['s08', 's07'], {'cap': '밤길과 다음 날의 능선', 'body': '숙소는 언덕 아래에 있었습니다. 가로등이 켜진 길을 이십 분쯤 걸으면 나옵니다. 차는 거의 지나가지 않았습니다.\n이튿날에는 그 길을 거꾸로 걸어 능선으로 올라갔습니다. 해가 낮아지면서 풀이 노랗게 보였습니다. 바람이 세서 오래 서 있지는 못했습니다.'}, '짝 두 장과 본문'),
        ('mag/grid4', ['s04', 's03', 's09', 's06'], {'head': '사흘의 작은 것들', 'cap1': '야시장 꼬치', 'cap2': '구시가 돌길', 'cap3': '언덕 가는 길', 'cap4': '풀밭'}, '번호 붙인 안내 지면'),
      ],
    _ => const [],
  };
}

/// The sample book [samples] in bookJs shape (pipeline.dart bookJs).
Map<String, Object?> sampleBookJs(String theme, List<SamplePage> samples, String title, {String base = '/books/_preview'}) {
  final pages = [
    for (final (layout, ids, text, _) in samples) PageSpec(layout, ids, text: {...text, if (text['title'] == '') 'title': title}),
  ];
  final used = {for (final p in pages) ...p.ids};
  return {
    'id': '_preview',
    'theme': theme,
    'format': 'phone',
    'toneMatch': false,
    'coverType': 2, // a book made now gets this lettering
    'pages': [for (final p in pages) p.toJson()],
    'style': {'font': null, 'size': 1.0, 'cover': null},
    'media': {for (final id in used) id: {'src': '$base/img/${fileId(id)}.jpg'}},
  };
}

/// FNV-1a: a cache key that stays the same across app runs (String.hashCode is not promised to).
String _key(String s) {
  var h = 0x811c9dc5;
  for (final c in s.codeUnits) {
    h = ((h ^ c) * 0x01000193) & 0xffffffff;
  }
  return h.toRadixString(16);
}

/// The real renderer: photos copied to `<books>/_preview/img/` (the runtime only reads under /books/), pages rendered
/// once per theme + photos + title and kept in `<temp>/preview/preview-<theme>-<key>/`
/// (not under export/, which every start empties; [cleanPreviewCache] drops entries older than 7 days).
ThemeRender themeRenderer(String booksDir, {required DateTime from, required DateTime to}) => (theme, title) async {
      final samples = samplePagesOf(theme, from: from, to: to);
      if (samples.isEmpty) return const [];
      // the theme's CSS is in the key: an app update that restyles the theme does not show the old render
      final css = await rootBundle.loadString('assets/book/themes/$theme/theme.css').catchError((_) => '');
      final n = samples.length, id = 'preview-$theme-${_key('$title|$samples|$css|samples4|${fontStore?.has('Yeon Sung')}|${fontStore?.has('Gaegu')}')}';
      final out = '${(await getTemporaryDirectory()).path}/preview/$id';
      final cached = [for (var k = 1; k <= n; k++) '$out/p$k.jpg'];
      if (cached.every((p) => File(p).existsSync())) return cached;
      final js = sampleBookJs(theme, samples, title);
      for (final pid in (js['media'] as Map).keys.cast<String>()) {
        final f = File('$booksDir/_preview/img/${fileId(pid)}.jpg');
        if (f.existsSync()) continue;
        final bytes = (await rootBundle.load(samplePhotoAsset(pid))).buffer.asUint8List();
        f.parent.createSync(recursive: true);
        // write then rename: a kill mid-write must not leave a half JPEG that "exists" forever
        final tmp = File('${f.path}.part')..writeAsBytesSync(bytes, flush: true);
        tmp.renameSync(f.path);
      }
      return [await for (final (_, path) in BookExporter(booksDir).render(id, js, n, dir: 'preview')) path];
    };

/// The cover of [b] as it will be (its theme's cover design, its own cover photo), drawn while the book is still being
/// made: the making screen shows this and not a drawing of its own. Null when it could not be drawn.
Future<String?> renderMakingCover(String booksDir, Book b, List<LayoutDef> defs, String title, Future<List<int>?> Function(String id, int long) jpeg) async {
  final c = b.pool.where((x) => x.id == b.cover).firstOrNull;
  if (c == null) return null;
  final page = themeCoverPage(b.theme, defs, c.shot, title, b.from, b.to);
  final bytes = page == null ? null : await jpeg(c.id, 1280);
  if (page == null || bytes == null) return null;
  final name = 'making-${fileId(c.id)}.jpg';
  File('$booksDir/_preview/img/$name')
    ..parent.createSync(recursive: true)
    ..writeAsBytesSync(bytes, flush: true);
  final js = {
    'id': '_preview', 'theme': b.theme, 'format': b.opts.format, 'toneMatch': b.opts.toneMatch, 'coverType': b.coverType, 'pages': [page.toJson()],
    'style': {'font': null, 'size': 1.0, 'cover': null},
    'media': {c.id: {'src': '/books/_preview/img/$name'}},
  };
  await for (final (_, path) in BookExporter(booksDir).render('making-${b.id}', js, 1, dir: 'preview')) {
    return path;
  }
  return null;
}

/// At app start: preview renders older than 7 days go, and `<books>/_preview` (1280 px photo copies) is emptied.
Future<void> cleanPreviewCache(String booksDir) async {
  try {
    final old = DateTime.now().subtract(const Duration(days: 7));
    final dir = Directory('${(await getTemporaryDirectory()).path}/preview');
    if (await dir.exists()) {
      await for (final e in dir.list()) {
        if ((await e.stat()).modified.isBefore(old)) await e.delete(recursive: true);
      }
    }
    final photos = Directory('$booksDir/_preview');
    if (await photos.exists()) await photos.delete(recursive: true);
  } catch (_) {}
}
