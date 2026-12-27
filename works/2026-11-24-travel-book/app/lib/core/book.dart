// One book as saved on the phone (books/<id>/book.json). It is written after every step, so a crash or a restart
// resumes where it stopped: "picked" = photos chosen, waiting for the user's review and /write; "written" = done.
import 'models.dart';
import 'plan_check.dart';

class Book {
  final String id;
  String stage; // picked | written
  String title;
  final DateTime from, to; // trip days (local)
  BookOptions opts;
  String theme;
  final List<Candidate> pool; // every candidate (swap / [+] / write labels need them after a restart)
  List<Pick> picks;
  List<Clip> clips;
  Map<String, String> pickLines; // chapter lines from /pick
  Set<String> mustInclude;
  Map<String, WriteResult> texts; // text shape -> what /write produced
  int rewrites;
  String? cover; // photo id on the cover
  final int coverType; // the cover's lettering: 2 = printed-book type (books made since 12-27), 0 = as before; never changes for a made book
  String? coverColor; // 다듬기: "#rrggbb" behind the cover's words; null = the theme's own paper
  String? pageColor; // 다듬기: "#rrggbb" behind every inner page (not the cover); null = the theme's own paper
  String? font; // 다듬기: a CSS family from themeFonts; null = the theme's own
  String textSize; // 다듬기: s|m|l for captions and body text
  int weight; // 다듬기: -1 가늘게 | 0 보통 | 1 굵게, every text of the book (book.js weightText)
  List<PageSpec> pages;
  List<PageSpec> original;
  List<String> spare;
  String? job; // the AI editor's server job while it runs (survives the app being closed); null when idle
  bool jobFix; // the saved job is the second layout answer
  String? aiError; // bounded failure reason for diagnostics
  bool aiPickPending;
  bool aiLayoutPending;
  bool unlocked; // missing in older books: they remain unlocked
  bool paid; // charged at the start of the picking (a free book is not): the refund wording and the unlock follow it
  String? purchaseToken;
  bool editOnce; // confirmed in the new flow, nothing saved in 다듬기 yet
  bool editLocked; // 다듬기 has been saved once after confirming: the AI rewrite (it costs money) is closed
  bool gifted; // a book received as a gift (.tbook): unlocked, not counted, no theme change / photo swap
  String? giftFrom; // the giver's name, when they gave one
  String? giftBookId; // the id the giver's phone gave this book (the .tbook manifest's bookId): a second import of it is spotted
  bool provisionalEdited;
  String? pickJob;
  List<String> pickSentIds;
  List<Pick>? aiPicksReady;
  List<PageSpec>? aiPagesReady;
  int pendingAttempts;
  DateTime? nextPendingAt;
  List<(String kind, List<String> ids)> groups; // /pick's page groups (연속 · 음식), handed to the layout editor
  // 다닌 길: route.dart's routeOf + the Worker's maps (base, legs[i].map), fetched once before the layout;
  // {} = this trip has no route; null = not asked yet (or the map could not be fetched: asked again next time)
  Map<String, dynamic>? map;

  Book({
    required this.id,
    required this.from,
    required this.to,
    required this.opts,
    required this.theme,
    required this.pool,
    required this.picks,
    this.stage = 'picked',
    this.title = '',
    this.clips = const [],
    this.pickLines = const {},
    Set<String>? mustInclude,
    Map<String, WriteResult>? texts,
    this.rewrites = 0,
    this.cover,
    this.coverType = 0,
    this.coverColor,
    this.pageColor,
    this.font,
    this.textSize = 'm',
    this.weight = 0,
    this.pages = const [],
    this.original = const [],
    this.spare = const [],
    this.job,
    this.jobFix = false,
    this.aiError,
    this.aiPickPending = false,
    this.aiLayoutPending = false,
    this.unlocked = false,
    this.paid = false,
    this.purchaseToken,
    this.editOnce = false,
    this.editLocked = false,
    this.gifted = false,
    this.giftFrom,
    this.giftBookId,
    this.provisionalEdited = false,
    this.pickJob,
    this.pickSentIds = const [],
    this.aiPicksReady,
    this.aiPagesReady,
    this.pendingAttempts = 0,
    this.nextPendingAt,
    this.groups = const [],
    this.map,
  })  : mustInclude = mustInclude ?? {},
        texts = texts ?? {};

  bool get written => stage == 'written';

  /// 다듬기 runs in the limited mode (no photo swap/add/remove): gifted books only. A confirmed book keeps every edit made on
  /// the phone, as often as wanted (operator 12-26, was: until the first save).
  bool get editLimited => gifted;

  /// [글 다시 쓰기] calls the paid AI: open until the first save after confirming.
  bool get rewriteClosed => gifted || editLocked;

  Map<String, dynamic> toJson() => {
        'v': 1, 'id': id, 'stage': stage, 'title': title, 'from': ymd(from), 'to': ymd(to), 'opts': opts.toJson(),
        'theme': theme, 'pool': [for (final c in pool) c.toJson()], 'picks': [for (final p in picks) p.toJson()],
        'clips': [for (final c in clips) c.toJson()], 'pickLines': pickLines, 'must': mustInclude.toList(),
        'texts': {for (final e in texts.entries) e.key: e.value.toJson()}, 'rewrites': rewrites, 'cover': cover,
          if (coverType != 0) 'coverType': coverType, 'coverColor': coverColor, 'pageColor': pageColor, 'font': font, 'size': textSize, if (weight != 0) 'weight': weight, 'pages': [for (final p in pages) p.toJson()],
        'original': [for (final p in original) p.toJson()], 'spare': spare, 'job': job, 'jobFix': jobFix, 'aiError': aiError,
        'aiPickPending': aiPickPending, 'aiLayoutPending': aiLayoutPending, 'unlocked': unlocked, if (paid) 'paid': true, if (purchaseToken != null) 'purchaseToken': purchaseToken, if (editOnce) 'editOnce': true, if (editLocked) 'editLocked': true, if (gifted) 'gifted': true, if (giftFrom != null) 'giftFrom': giftFrom, if (giftBookId != null) 'giftBookId': giftBookId,
        'provisionalEdited': provisionalEdited, 'pickJob': pickJob, 'pickSentIds': pickSentIds,
        if (aiPicksReady != null) 'aiPicksReady': [for (final p in aiPicksReady!) p.toJson()],
        if (aiPagesReady != null) 'aiPagesReady': [for (final p in aiPagesReady!) p.toJson()],
        'pendingAttempts': pendingAttempts, 'nextPendingAt': nextPendingAt?.toIso8601String(),
        'groups': [for (final (k, ids) in groups) {'kind': k, 'ids': ids}],
        if (map != null) 'map': map,
      };

  factory Book.fromJson(Map<String, dynamic> j) => Book(
        id: j['id'] as String,
        stage: j['stage'] as String,
        title: j['title'] as String? ?? '',
        from: DateTime.parse(j['from'] as String),
        to: DateTime.parse(j['to'] as String),
        opts: BookOptions.fromJson(j['opts'] as Map<String, dynamic>),
        theme: j['theme'] as String,
        pool: [for (final c in j['pool'] as List) Candidate.fromJson(c as Map<String, dynamic>)],
        picks: [for (final p in j['picks'] as List) Pick.fromJson(p as Map<String, dynamic>)],
        clips: [for (final c in j['clips'] as List) Clip.fromJson(c as Map<String, dynamic>)],
        pickLines: (j['pickLines'] as Map).cast<String, String>(),
        mustInclude: (j['must'] as List).cast<String>().toSet(),
        texts: {
          for (final e in (j['texts'] as Map).entries) e.key as String: WriteResult.fromJson(e.value as Map<String, dynamic>),
        },
        rewrites: j['rewrites'] as int,
        cover: j['cover'] as String?,
        coverType: j['coverType'] as int? ?? 0,
        coverColor: j['coverColor'] as String?,
        pageColor: j['pageColor'] as String?,
        font: j['font'] as String?,
        textSize: j['size'] as String? ?? 'm',
        weight: j['weight'] as int? ?? 0,
        pages: [for (final p in j['pages'] as List) PageSpec.fromJson(p as Map<String, dynamic>)],
        original: [for (final p in j['original'] as List) PageSpec.fromJson(p as Map<String, dynamic>)],
        spare: (j['spare'] as List).cast<String>(),
        job: j['job'] as String?,
        jobFix: j['jobFix'] as bool? ?? false,
        aiError: j['aiError'] as String?,
        aiPickPending: j['aiPickPending'] as bool? ?? false,
        aiLayoutPending: j['aiLayoutPending'] as bool? ?? false,
        unlocked: j['unlocked'] as bool? ?? true,
        paid: j['paid'] as bool? ?? false,
        purchaseToken: j['purchaseToken'] as String?,
        editOnce: j['editOnce'] as bool? ?? false,
        editLocked: j['editLocked'] as bool? ?? false,
        gifted: j['gifted'] as bool? ?? false,
        giftFrom: j['giftFrom'] as String?,
        giftBookId: j['giftBookId'] as String?,
        provisionalEdited: j['provisionalEdited'] as bool? ?? false,
        pickJob: j['pickJob'] as String?,
        pickSentIds: (j['pickSentIds'] as List? ?? const []).cast<String>(),
        aiPicksReady: j['aiPicksReady'] is List ? [for (final p in j['aiPicksReady'] as List) Pick.fromJson(p as Map<String, dynamic>)] : null,
        aiPagesReady: j['aiPagesReady'] is List ? [for (final p in j['aiPagesReady'] as List) PageSpec.fromJson(p as Map<String, dynamic>)] : null,
        pendingAttempts: j['pendingAttempts'] as int? ?? 0,
        nextPendingAt: DateTime.tryParse(j['nextPendingAt'] as String? ?? ''),
        map: j['map'] as Map<String, dynamic>?,
        groups: [
          for (final g in (j['groups'] as List? ?? const []))
            if (g is Map) (g['kind'] as String, (g['ids'] as List).cast<String>()),
        ],
      );
}
