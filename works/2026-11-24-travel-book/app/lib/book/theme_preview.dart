// 어떤 책으로 만들까요? (mockup r33 1A): a small sample book per theme (cover + 4 typical inner pages) made from the
// bundled sample travel photos (assets/samples, operator 12-02: never the person's own) and the mockup's sample words,
// rendered by the real book runtime to page images.
import 'dart:io';

import 'package:flutter/services.dart' show rootBundle;
import 'package:path_provider/path_provider.dart';

import '../core/models.dart' show PageSpec;
import '../pipeline.dart' show fileId;
import 'exporter.dart';
import 'font_store.dart';

/// The bundled sample photos (assets/samples/SOURCES.md), best cover first.
const samplePhotoIds = ['s07', 's01', 's03', 's05', 's02', 's04', 's06', 's08', 's09', 's10'];

/// Asset path of a sample photo.
String samplePhotoAsset(String id) => 'assets/samples/$id.jpg';

/// Renders theme [theme]'s sample pages with [photos] (ignored: the bundled samples are used) and [title]; page image paths, cover first.
typedef ThemeRender = Future<List<String>> Function(String theme, List<String> photos, String title);

/// One sample page: layout id, photo slots, words, what the page shows (under the page).
typedef SamplePage = (String layout, int slots, Map<String, String> text, String role);

const _p1 = '2026년 6월 12일 – 14일', _p2 = '2026. 6. 12 – 6. 14';

/// The mockup's pages per theme ([0] is the cover; its 'title' becomes the person's place).
const samplePages = <String, List<SamplePage>>{
  'a': [
    ('a/c-bleed', 1, {'title': '', 'period': _p1}, '표지'),
    ('a/op-bleed', 1, {'dayline': '둘째 날', 'day': '6월 13일 토요일, 섬으로 가는 배'}, '하루를 여는 쪽'),
    ('a/square', 1, {'cap': '돌담 너머 밭. 구름이 낮게 지나갔다.'}, '사진 한 장과 한 줄'),
    ('a/lead3', 3, {'cap': '바닷가. 물이 빠지면 조개가 손에 잡힌다.'}, '석 장'),
    ('a/plate-text', 1, {'cap': '항구 앞 작은 식당', 'body': '가게 앞에서 주인 아주머니가 그물을 손질하고 있었다. 오늘은 고기가 잘 잡혔다고, 묻지도 않았는데 먼저 웃으며 말해 주셨다.'}, '글이 있는 쪽'),
  ],
  'photo': [
    ('photo/c1', 1, {'title': '', 'period': _p2}, '표지'),
    ('photo/op', 1, {'day': '둘째 날, 6월 13일'}, '하루를 여는 쪽'),
    ('photo/top2', 3, {}, '석 장을 맞붙여'),
    ('photo/seq3', 3, {}, '같은 장면 석 장'),
    ('photo/n2', 2, {}, '밤은 검은 쪽'),
  ],
  'album': [
    ('album/cover-board', 1, {'title': '', 'period': _p2, 'memo': '셋이서, 렌터카로'}, '표지'),
    ('album/day-road', 2, {'dayline': '둘째 날 · 섬', 'stamp': "'26 6 13", 'memo': '첫 배로 들어감. 갈매기가 과자를 안다.'}, '하루를 여는 쪽'),
    ('album/offset', 2, {'memo': '바닷길을 따라 옆 마을까지 걸었다'}, '두 장을 비껴 붙여'),
    ('album/satellite', 3, {'memo': '생선구이 한 접시, 귤은 덤'}, '석 장과 메모'),
    ('album/note', 1, {'dayline': '둘째 날 밤', 'body': '섬에서 나오는 배를 놓칠 뻔했다. 아이스크림 줄이 그렇게 길 줄 몰랐다. 셋이 뛰어서 겨우 탔고, 갑판에서 한참 웃었다.\n\n숙소 앞 카페 창가에 앉아 오늘 찍은 사진을 같이 넘겨 봤다.'}, '길게 쓴 메모'),
  ],
  'b': [
    ('b/c-window', 1, {'title': '', 'period': _p1, 'count': '아홉 곳, 스물네 쪽의 기록'}, '표지'),
    ('b/op-times', 1, {'dayline': '둘째 날', 'day': '6월 13일 토요일', 'times': '08:30  항구\n09:10  섬 선착장\n11:00  모래 해변\n13:20  등대 언덕\n16:40  항구 앞 식당'}, '하루를 여는 쪽'),
    ('b/e-wide', 1, {'no': '01', 'place': '모래 해변', 'meta': '6월 12일 금 · 14:20 · 바닷가 마을', 'memo': '물이 빠져 앞의 작은 섬까지 걸어갈 수 있을 것 같았다.'}, '장소 한 곳'),
    ('b/e-two', 2, {'no': '05', 'place': '항구 앞 식당', 'meta': '6월 13일 토 · 16:40 · 항구 마을', 'memo': '생선구이와 죽. 주인 아주머니가 옆에서 그물을 손질했다.'}, '장소 한 곳, 두 장'),
    ('b/e-pair', 2, {'no': '06', 'place': '등대 언덕', 'meta': '6월 13일 토 · 13:20 · 섬 북쪽', 'memo': '언덕 끝 등대까지 걸어 올라갔다. 바람이 세서 모자를 손에 들고 걸었다.'}, '장소 한 곳, 세로 두 장'),
  ],
  'c': [
    ('c/cover-kraft', 0, {'title': '', 'period': _p2}, '표지'),
    ('c/day-route', 1, {'date': '2026. 6. 13 토', 'dayline': '둘째 날 · 섬', 'times': '08:30\n09:10\n11:00\n13:20\n16:40', 'stops': '항구에서 첫 배\n섬 선착장\n모래 해변\n등대 언덕, 아이스크림\n항구 앞 식당'}, '하루를 여는 쪽'),
    ('c/entry-big', 1, {'date': '2026. 6. 12 금', 'time': '14:20', 'no': '1', 'place': '모래 해변', 'area': '바닷가 마을', 'note': '물이 빠져서 멀리까지 걸어 나갔다.\n앞의 섬이 손에 잡힐 듯.'}, '장소 한 곳'),
    ('c/eat', 2, {'date': '2026. 6. 13 토', 'time': '16:40', 'no': '5', 'place': '항구 앞 식당', 'area': '항구 마을', 'eats': '전복죽  12,000\n생선구이  20,000\n미역국  9,000\n맥주 한 병  5,000'}, '먹은 것'),
    ('c/note-page', 1, {'date': '2026. 6. 14 일', 'dayline': '걷다가 받은 당근', 'body': '돌담길을 걸었다. 지도에는 십오 분이라고 나왔는데 한 시간이 걸렸다. 돌담마다 서서 사진을 찍었기 때문이다. 밭에서 일하던 할머니가 어디서 왔느냐고 물으셨다. 서울이라고 하니 멀리서 왔다며 당근 두 개를 쥐여 주셨다.'}, '길게 쓴 메모'),
  ],
  'diary': [
    ('diary/c-window', 1, {'title': '', 'period': _p1}, '표지'),
    ('diary/op-photo', 1, {'date': '6월 13일 토요일', 'place': '항구, 섬', 'body': '첫 배를 타려고 여섯 시에 일어났다. 갑판에 서 있으니 갈매기들이 배를 따라왔다. 누가 과자를 꺼내자 하늘이 금세 하얘졌다.'}, '하루를 여는 쪽'),
    ('diary/text-photo', 1, {'body': '섬에서 나와 바닷길을 따라 천천히 걸었다. 지도에는 십오 분이라고 나왔는데 한 시간이 걸렸다. 돌담마다 서서 사진을 찍었기 때문이다.\n\n밭에서 일하던 할머니가 어디서 왔느냐고 물으셨다. 서울이라고 하니 멀리서 왔다며 당근 두 개를 쥐여 주셨다.'}, '글이 이끄는 쪽'),
    ('diary/notes', 1, {'w1': '낮', 'b1': '항구 앞 식당에서 죽을 먹었다. 주인 아주머니가 옆에서 그물을 손질하고 있었다.', 'w2': '저녁', 'b2': '숙소로 돌아오는 길에 해가 졌다. 차를 세우고 풍차가 도는 것을 한참 보았다.'}, '짧은 일기 둘'),
    ('diary/quote', 1, {'line': '“내일도 오늘만 같으면 좋겠다.”'}, '기억에 남은 한 문장'),
  ],
  'mag': [
    ('mag/c-mast', 1, {'mast': 'TRAVEL', 'period': '2026 여름\n6. 12 – 6. 14', 'title': '', 'lines': '섬으로 가는 첫 배\n항구의 점심\n밭 사잇길'}, '표지'),
    ('mag/op-spread', 1, {'kicker': 'The First Ferry', 'title': '섬으로 첫 배', 'deck': '여섯 시에 일어난 사람만 볼 수 있는 바다가 있다', 'credit': '6월 13일 토요일 · 항구에서'}, '꼭지를 여는 쪽'),
    ('mag/wide-text', 1, {'cap': '항구 앞 식당, 그물을 손질하던 오후', 'body': '주인 아주머니가 가게 앞에서 그물을 손질하고 있었다. 오늘은 고기가 잘 잡혔다고, 묻지도 않았는데 먼저 웃으며 말해 주셨다. 우리는 죽 두 그릇과 생선구이 한 접시를 시켰다.\n바다에서 막 올라온 것들은 양념이 필요 없었다. 창밖으로는 바다가 보였고, 바람이 불 때마다 처마 끝의 풍경이 흔들렸다. 사흘 중 가장 오래 앉아 있던 식탁이었다.'}, '기사 본문'),
    ('mag/pair-text', 2, {'cap': '섬의 돌담길과 밭', 'body': '섬에서 나와 바닷길을 따라 천천히 걸었다. 지도에는 십오 분이라고 나왔는데 한 시간이 걸렸다. 돌담마다 서서 사진을 찍었기 때문이다.\n밭에서 일하던 할머니가 어디서 왔느냐고 물으셨다. 서울이라고 하니 멀리서 왔다며 당근 두 개를 쥐여 주셨다.'}, '짝 두 장과 본문'),
    ('mag/grid4', 4, {'head': '사흘의 작은 것들', 'cap1': '시장의 귤', 'cap2': '바닷가 조개', 'cap3': '해변 커피', 'cap4': '창이 좋은 카페'}, '번호 붙인 안내 지면'),
  ],
};

/// The sample book of [theme] in bookJs shape (pipeline.dart bookJs), photo ids taken in turn from [ids].
Map<String, Object?> sampleBookJs(String theme, List<String> ids, String title, {String base = '/books/_preview'}) {
  var at = 0;
  final pages = [
    for (final (layout, slots, text, _) in samplePages[theme]!)
      PageSpec(layout, [for (var k = 0; k < slots; k++) ids[at++ % ids.length]], text: {...text, if (text.containsKey('title') && text['title']!.isEmpty) 'title': title}),
  ];
  final used = {for (final p in pages) ...p.ids};
  return {
    'id': '_preview',
    'theme': theme,
    'format': 'phone',
    'toneMatch': false,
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
ThemeRender themeRenderer(String booksDir) => (theme, photos, title) async {
      if (samplePages[theme] == null) return const [];
      // each theme starts at its own photo, so the seven covers do not all show the same picture
      final shift = samplePages.keys.toList().indexOf(theme) * 3 % samplePhotoIds.length;
      final ids = [...samplePhotoIds.skip(shift), ...samplePhotoIds.take(shift)];
      // the theme's CSS is in the key: an app update that restyles the theme does not show the old render
      final css = await rootBundle.loadString('assets/book/themes/$theme/theme.css').catchError((_) => '');
      final n = samplePages[theme]!.length, id = 'preview-$theme-${_key('$title|${ids.join('|')}|$css|samples2|${fontStore?.has('Yeon Sung')}|${fontStore?.has('Gaegu')}')}';
      final out = '${(await getTemporaryDirectory()).path}/preview/$id';
      final cached = [for (var k = 1; k <= n; k++) '$out/p$k.jpg'];
      if (cached.every((p) => File(p).existsSync())) return cached;
      final js = sampleBookJs(theme, ids, title);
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
