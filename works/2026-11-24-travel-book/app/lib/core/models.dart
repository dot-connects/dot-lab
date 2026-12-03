// Shared plain types for the book pipeline. No Flutter or plugin imports: the pure core is tested on the VM.

class Shot {
  final String id;
  final DateTime utc;
  final DateTime? wall; // EXIF DateTimeOriginal: what the camera clock showed
  final Duration? exifOffset; // EXIF OffsetTimeOriginal
  final bool isVideo;
  final int durationMs;
  final double? lat, lng;
  final String relPath;
  final int w, h;
  const Shot({
    required this.id,
    required this.utc,
    this.wall,
    this.exifOffset,
    this.isVideo = false,
    this.durationMs = 0,
    this.lat,
    this.lng,
    this.relPath = '',
    this.w = 0,
    this.h = 0,
  });
  bool get portrait => h > w;

  Map<String, dynamic> toJson() => {
        'id': id, 'utc': utc.toIso8601String(), 'wall': wall?.toIso8601String(), 'off': exifOffset?.inMinutes,
        'v': isVideo, 'dur': durationMs, 'lat': lat, 'lng': lng, 'rel': relPath, 'w': w, 'h': h,
      };
  factory Shot.fromJson(Map<String, dynamic> j) => Shot(
        id: j['id'] as String,
        utc: DateTime.parse(j['utc'] as String),
        wall: j['wall'] == null ? null : DateTime.parse(j['wall'] as String),
        exifOffset: j['off'] == null ? null : Duration(minutes: j['off'] as int),
        isVideo: j['v'] as bool,
        durationMs: j['dur'] as int,
        lat: (j['lat'] as num?)?.toDouble(),
        lng: (j['lng'] as num?)?.toDouble(),
        relPath: j['rel'] as String,
        w: j['w'] as int,
        h: j['h'] as int,
      );
}

class Candidate {
  final Shot shot;
  final double sharp, luma;
  final int dhash;
  final String? place;
  final DateTime local;
  const Candidate(this.shot, {required this.sharp, required this.luma, required this.dhash, this.place, required this.local});
  String get id => shot.id;
  Candidate withPlace(String? p) => Candidate(shot, sharp: sharp, luma: luma, dhash: dhash, place: p, local: local);
  Map<String, dynamic> toJson() =>
      {'shot': shot.toJson(), 'sharp': sharp, 'luma': luma, 'dhash': dhash, 'place': place, 'local': local.toIso8601String()};
  factory Candidate.fromJson(Map<String, dynamic> j) => Candidate(Shot.fromJson(j['shot'] as Map<String, dynamic>),
      sharp: (j['sharp'] as num).toDouble(), luma: (j['luma'] as num).toDouble(), dhash: j['dhash'] as int,
      place: j['place'] as String?, local: DateTime.parse(j['local'] as String));
}

class Pick {
  final String id;
  final String caption;
  final int score; // 0..100
  final String kind; // /pick's look at the photo: 풍경|사람|음식|실내|이동|물건|기타 ('' = unknown)
  final String what; // what the photo shows, a short noun phrase ('' = unknown)
  const Pick(this.id, this.caption, this.score, {this.kind = '', this.what = ''});
  Map<String, dynamic> toJson() => {'id': id, 'caption': caption, 'score': score, if (kind.isNotEmpty) 'kind': kind, if (what.isNotEmpty) 'what': what};
  factory Pick.fromJson(Map<String, dynamic> j) => Pick(j['id'] as String, j['caption'] as String, j['score'] as int,
      kind: j['kind'] as String? ?? '', what: j['what'] as String? ?? '');
}

class Clip {
  final String id;
  final int startMs, endMs;
  final String? file;
  const Clip(this.id, this.startMs, this.endMs, [this.file]);
  Map<String, dynamic> toJson() => {'id': id, 'startMs': startMs, 'endMs': endMs, 'file': file};
  factory Clip.fromJson(Map<String, dynamic> j) =>
      Clip(j['id'] as String, j['startMs'] as int, j['endMs'] as int, j['file'] as String?);
}

class BookOptions {
  String length = 'normal'; // short|normal|long
  String? theme; // null = recommended
  String textAmount = 'caption_essay'; // photos|caption|caption_essay
  String tone = 'auto'; // auto|diary|kind|humor
  String chapterBy = 'day'; // day|place
  String people = 'mix'; // mix|scenery|people
  Set<String> extras = {'map', 'essay', 'video'}; // 'numbers' is gone: no theme has a numbers page
  String format = 'phone'; // phone|a5|square
  String quality = 'reduced'; // reduced|original
  bool toneMatch = false;
  String? who; // 혼자|연인·부부|친구|가족|부모님 or the user's own words; null = skipped
  String about = ''; // one free line: what kind of trip it was

  Map<String, dynamic> toJson() => {
        'length': length, 'theme': theme, 'textAmount': textAmount, 'tone': tone, 'chapterBy': chapterBy,
        'people': people, 'extras': extras.toList(), 'format': format, 'quality': quality,
        'toneMatch': toneMatch, 'who': who, 'about': about,
      };
  static BookOptions fromJson(Map<String, dynamic> j) => BookOptions()
    ..length = j['length'] as String
    ..theme = j['theme'] as String?
    ..textAmount = j['textAmount'] as String
    ..tone = j['tone'] as String
    ..chapterBy = j['chapterBy'] as String
    ..people = j['people'] as String
    ..extras = ((j['extras'] as List).cast<String>().toSet()..remove('numbers')) // older books saved it; it never did anything
    ..format = j['format'] as String
    ..quality = j['quality'] as String
    ..toneMatch = j['toneMatch'] as bool
    ..who = j['who'] as String?
    ..about = j['about'] as String? ?? '';
}

class Chapter {
  final String day; // yyyy-MM-dd, local
  final String? place;
  final List<Candidate> items;
  const Chapter(this.day, this.place, this.items);
}

class BookPlan {
  final List<String> titles;
  final String theme;
  final List<Pick> picks;
  final List<(String, String)> ask;
  final Map<String, String> chapterLines; // yyyy-MM-dd -> line
  final String essay;
  final List<Clip> clips;
  final bool aiText;
  final List<(String kind, List<String> ids)> groups; // /pick: "연속" pose series, "음식" food — one page each
  final List<String> covers; // /pick: cover candidates, best first
  const BookPlan({
    required this.titles,
    required this.theme,
    required this.picks,
    this.ask = const [],
    this.chapterLines = const {},
    this.essay = '',
    this.clips = const [],
    this.aiText = false,
    this.groups = const [],
    this.covers = const [],
  });
}

class LayoutDef {
  final String id, kind; // kind: cover|chapter|photo|text|end|video (older themes: numbers|map|essay|back)
  final List<String> slots; // P|L|S|A|V
  final List<String> texts;
  final Map<String, int> limits; // text key -> max characters (designer layouts, r11)
  final String when; // when the editor should use it (read by the model)
  final List<String> formats;
  /// Kept so books made with it still render (r46), never chosen for a new book or a page closing up.
  final bool retired;
  const LayoutDef(this.id, this.kind, this.slots,
      {this.texts = const [], this.limits = const {}, this.when = '', this.formats = const ['phone', 'a5', 'square'], this.retired = false});
  factory LayoutDef.fromJson(Map<String, dynamic> j) {
    final t = j['texts'];
    final limits = t is Map ? {for (final e in t.entries) e.key as String: (e.value as num).toInt()} : <String, int>{};
    return LayoutDef(
      j['id'] as String,
      j['kind'] as String,
      (j['slots'] as List).cast<String>(),
      texts: t is Map ? limits.keys.toList() : (t as List? ?? const []).cast<String>(),
      limits: limits,
      when: j['when'] as String? ?? '',
      formats: (j['formats'] as List? ?? const ['phone', 'a5', 'square']).cast<String>(),
      retired: j['retired'] == true,
    );
  }
}

/// A frame placed by hand (자유 다듬기, r42), in page units: the page is 100 wide (cqw), [x]/[y] = the top-left of the
/// unrotated box, [r] degrees, [z] = stacking (higher on top). A photo frame has [h]; a text frame's height follows its
/// words ([h] null) and [k] scales its letters.
class FreeFrame {
  final double x, y, w, r;
  final double? h, k;
  final int z;
  const FreeFrame({required this.x, required this.y, required this.w, this.h, this.r = 0, this.z = 0, this.k});

  Map<String, dynamic> toJson() => {'x': x, 'y': y, 'w': w, if (h != null) 'h': h, 'r': r, 'z': z, if (k != null) 'k': k};

  /// Throws on anything that is not a frame (the runtime's numbers, or a gifted file).
  factory FreeFrame.fromJson(Map<String, dynamic> j) {
    double n(Object? v) {
      final d = (v as num).toDouble();
      if (!d.isFinite || d.abs() > 1e4) throw const FormatException('frame number');
      return d;
    }

    final f = FreeFrame(
        x: n(j['x']), y: n(j['y']), w: n(j['w']), h: j['h'] == null ? null : n(j['h']), r: j['r'] == null ? 0 : n(j['r']),
        z: j['z'] == null ? 0 : n(j['z']).round(), k: j['k'] == null ? null : n(j['k']));
    if (f.w <= 0 || (f.h ?? 1) <= 0 || (f.k ?? 1) <= 0) throw const FormatException('frame size');
    return f;
  }

  @override
  bool operator ==(Object other) => other is FreeFrame && other.x == x && other.y == y && other.w == w && other.h == h && other.r == r && other.z == z && other.k == k;
  @override
  int get hashCode => Object.hash(x, y, w, h, r, z, k);
}

class PageSpec {
  final String layout;
  final List<String> ids;
  final List<String> crop;
  final Map<String, String> text;
  /// Frames placed by hand: `s<slot>` = a photo frame, `t:<text key>` = a text frame. Empty = the theme's own layout.
  final Map<String, FreeFrame> free;
  PageSpec(this.layout, this.ids, {List<String>? crop, Map<String, String>? text, Map<String, FreeFrame>? free})
      : crop = crop ?? List.filled(ids.length, '50% 50%'),
        text = text ?? {},
        free = free ?? {};
  Map<String, dynamic> toJson() =>
      {'layout': layout, 'ids': ids, 'crop': crop, 'text': text, if (free.isNotEmpty) 'free': {for (final e in free.entries) e.key: e.value.toJson()}};
  factory PageSpec.fromJson(Map<String, dynamic> j) => PageSpec(j['layout'] as String, (j['ids'] as List).cast<String>(),
      crop: (j['crop'] as List).cast<String>(), text: (j['text'] as Map).cast<String, String>(),
      free: {for (final e in (j['free'] as Map? ?? const {}).entries) e.key as String: FreeFrame.fromJson((e.value as Map).cast<String, dynamic>())});
}

String ymd(DateTime d) =>
    '${d.year.toString().padLeft(4, '0')}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';
