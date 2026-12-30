// 선물 코드 (docs/gift-code-api.md): 6 characters from [giftAlphabet], shown as K7Q-4MX, stored without the dash.
// Pure Dart: the field's formatting, the code in a pasted or copied text, and the one message that goes to the receiver.

const giftAlphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'; // no 0 O 1 I
const giftCodeTemplate = 'K7Q-4MX'; // the faded shape in the empty field
const reportUrl = 'mailto:dotconnects.lab@gmail.com?subject=%EC%97%AC%ED%96%89%20%ED%95%9C%20%EA%B6%8C%20%EB%AC%B8%EC%A0%9C%20%EC%8B%A0%EA%B3%A0';
const storeUrl = 'https://play.google.com/store/apps/details?id=kr.dot.tripbook';
const privacyUrl = 'https://dot-connects.github.io/dot-lab/works/2026-11-24-travel-book/page/privacy.html';
const playUrl = 'https://play.google.com/store/apps/details?id=kr.dot.tripbook&referrer=utm_source%3Dgift'; // in the gift message: which installs came from a gift

/// [s] as a code (any case, with or without the dash or spaces), or null when it is not 6 characters of [giftAlphabet].
String? normalizeGiftCode(String s) {
  final c = s.toUpperCase().replaceAll(RegExp(r'[\s-]'), '');
  return c.length == 6 && c.split('').every(giftAlphabet.contains) ? c : null;
}

/// K7Q4MX -> K7Q-4MX.
String showGiftCode(String code) => code.length == 6 ? '${code.substring(0, 3)}-${code.substring(3)}' : code;

/// What the code field shows for what was typed: upper case, letters and digits only, at most 6, and the dash once a
/// fourth character comes. 0 O 1 I stay (the server answers "not found" and the error says why).
String formatGiftInput(String raw) {
  final c = raw.toUpperCase().replaceAll(RegExp(r'[^A-Z0-9]'), '');
  final s = c.length > 6 ? c.substring(0, 6) : c;
  return s.length > 3 ? '${s.substring(0, 3)}-${s.substring(3)}' : s;
}

final _codeAfterLabel = RegExp(r'선물\s*코드\s*[:：]?\s*([A-Za-z0-9]{3})[\s-]?([A-Za-z0-9]{3})(?![A-Za-z0-9])');
final _dashed = RegExp(r'(?<![A-Za-z0-9])([A-Za-z0-9]{3})-([A-Za-z0-9]{3})(?![A-Za-z0-9])');

/// The code in [text]: after 「선물 코드」 (the message the app sends), or [text] itself being only a code. [loose] (the
/// paste button) also takes the first K7Q-4MX-shaped word anywhere; the clipboard check does not.
String? giftCodeIn(String text, {bool loose = false}) {
  final m = _codeAfterLabel.firstMatch(text);
  if (m != null) return normalizeGiftCode('${m[1]}${m[2]}');
  final whole = normalizeGiftCode(text.trim());
  if (whole != null || !loose) return whole;
  for (final d in _dashed.allMatches(text)) {
    final c = normalizeGiftCode('${d[1]}${d[2]}');
    if (c != null) return c;
  }
  return null;
}

/// 「12월 11일」: the last day the code works, in Korea's time (the server gives UTC).
String giftDeadline(DateTime expires) {
  final k = expires.toUtc().add(const Duration(hours: 9));
  return '${k.month}월 ${k.day}일';
}

/// The one text that goes to the receiver (mockup r48 m1): same words with or without the sender's name.
/// 을 after a final consonant (받침), 를 otherwise; a title not ending in Hangul gets 를.
String objectParticle(String word) {
  final c = word.isEmpty ? 0 : word.codeUnitAt(word.length - 1);
  return c >= 0xAC00 && c <= 0xD7A3 && (c - 0xAC00) % 28 != 0 ? '을' : '를';
}

String giftMessage({required String title, required String code, required DateTime expires}) => '여행 책 「$title」${objectParticle(title)} 선물해요.\n'
    '선물 코드: ${showGiftCode(code)}\n'
    '여행 한 권 앱의 [선물 받기]에 코드를 넣어 주세요. (${giftDeadline(expires)}까지)\n'
    '앱이 없다면 여기서 받아 주세요.\n'
    '$playUrl';
