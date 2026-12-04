// App settings kept in <app documents>/prefs.json (shared_preferences is not a dependency). Pure Dart + dart:io.
import 'dart:convert';
import 'dart:io';

class Prefs {
  final File file;
  String shelfView = 'display'; // display|year|one (ShelfView.name; 'timeline' = year, before 11-28)
  String quality = 'reduced'; // reduced|original — default for new books
  bool onboarded = false;
  bool? spread; // book view: two pages side by side; null = by the screen (wide screens open as spreads)
  String giverName = ''; // the name a gifted book carries (책 선물하기), optional
  int made = 0; // books this phone has made, as last heard from the server or counted here (never goes down)
  List<String> creditTokens = [];
  List<Map<String, String>> pendingRefunds = [];
  Map<String, String> pendingCharges = {};
  List<Map<String, String>> pendingConfirms = []; // [결제 확정] not yet told to the Worker (retried at start)
  List<String> refundLimited = []; // a queued refund of this book hit the month's limit: its next open says so, once
  int get credits => creditTokens.length;
  List<String> giftCodes = []; // gift codes already asked about from the clipboard, or made on this phone (newest last)
  Prefs(this.file);

  /// Reads [dir]/prefs.json; a missing or broken file gives the defaults.
  static Prefs load(Directory dir) {
    final p = Prefs(File('${dir.path}${Platform.pathSeparator}prefs.json'));
    try {
      final j = jsonDecode(p.file.readAsStringSync()) as Map<String, dynamic>;
      p.shelfView = j['shelfView'] as String? ?? p.shelfView;
      p.quality = j['quality'] as String? ?? p.quality;
      p.onboarded = j['onboarded'] as bool? ?? false;
      p.spread = j['spread'] as bool?;
      p.made = j['made'] as int? ?? 0;
      p.creditTokens = [for (final t in j['creditTokens'] as List? ?? const []) '$t'];
      p.pendingRefunds = [for (final r in j['pendingRefunds'] as List? ?? const []) (r as Map).cast<String, String>()];
      p.pendingCharges = (j['pendingCharges'] as Map? ?? const {}).cast<String, String>();
      p.pendingConfirms = [for (final r in j['pendingConfirms'] as List? ?? const []) (r as Map).cast<String, String>()];
      p.refundLimited = [for (final b in j['refundLimited'] as List? ?? const []) '$b'];
      p.giverName = j['giverName'] as String? ?? '';
      p.giftCodes = [for (final c in j['giftCodes'] as List? ?? const []) '$c'];
    } catch (_) {}
    return p;
  }

  void save() {
    final tmp = File('${file.path}.tmp')..writeAsStringSync(jsonEncode({'shelfView': shelfView, 'quality': quality, 'onboarded': onboarded, 'spread': spread, 'made': made, 'creditTokens': creditTokens, 'pendingRefunds': pendingRefunds, 'pendingCharges': pendingCharges, 'pendingConfirms': pendingConfirms, 'refundLimited': refundLimited, 'giverName': giverName,
      'giftCodes': giftCodes.length > 50 ? giftCodes.sublist(giftCodes.length - 50) : giftCodes}));
    tmp.renameSync(file.path);
  }
}
