// 선물 코드: the field's formatting, the code found in a pasted / copied text, the deadline in Korea's time, the message.
import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/core/gift_code.dart';

void main() {
  const msg = '여행 책 「캐나다」를 선물해요.\n선물 코드: K7Q-4MX\n여행 한 권 앱의 [선물 받기]에 코드를 넣어 주세요. (12월 11일까지)\n'
      '앱이 없다면 여기서 받아 주세요.\nhttps://play.google.com/store/apps/details?id=kr.dot.tripbook&referrer=utm_source%3Dgift';

  test('normalize: any case, dash or spaces; exactly 6 characters of the alphabet', () {
    expect(normalizeGiftCode('K7Q-4MX'), 'K7Q4MX');
    expect(normalizeGiftCode('k7q4mx'), 'K7Q4MX');
    expect(normalizeGiftCode(' k7q 4mx '), 'K7Q4MX');
    expect(normalizeGiftCode('K7Q-4M'), isNull);
    expect(normalizeGiftCode('K7Q-4MXA'), isNull);
    for (final bad in ['K7Q-4M0', 'K7Q-4MO', 'K7Q-4M1', 'K7Q-4MI']) {
      expect(normalizeGiftCode(bad), isNull, reason: bad); // 0 O 1 I are never in a code
    }
    expect(showGiftCode('K7Q4MX'), 'K7Q-4MX');
  });

  test('the field: upper case, the dash comes with the fourth character, at most 6, stray characters dropped', () {
    expect(formatGiftInput('k'), 'K');
    expect(formatGiftInput('k7q'), 'K7Q');
    expect(formatGiftInput('k7q4'), 'K7Q-4');
    expect(formatGiftInput('K7Q-'), 'K7Q'); // backspace over the 4th leaves no dangling dash
    expect(formatGiftInput('K7Q-4MX'), 'K7Q-4MX');
    expect(formatGiftInput('K7Q4MX'), 'K7Q-4MX');
    expect(formatGiftInput('K7Q-4MXZZ'), 'K7Q-4MX');
    expect(formatGiftInput('k7 q-4m.x'), 'K7Q-4MX');
    expect(formatGiftInput('가K7Q'), 'K7Q');
    expect(formatGiftInput('K7Q-4M0'), 'K7Q-4M0'); // kept: the look-up says why it fails
  });

  test('the code in a text: the whole message, a bare code, and nothing else (the clipboard check)', () {
    expect(giftCodeIn(msg), 'K7Q4MX');
    expect(giftCodeIn('선물 코드:K7Q4MX'), 'K7Q4MX');
    expect(giftCodeIn('선물코드 k7q-4mx'), 'K7Q4MX');
    expect(giftCodeIn('  K7Q-4MX\n'), 'K7Q4MX');
    expect(giftCodeIn('k7q4mx'), 'K7Q4MX');
    expect(giftCodeIn('내일 ABC-DEF 에서 만나'), isNull); // not loose: a dashed word in a chat is not asked about
    expect(giftCodeIn('PLEASE'), 'PLEASE'); // a bare 6-letter word is a code shape: asked once at most
    expect(giftCodeIn('https://play.google.com/store/apps/details?id=kr.dot.tripbook'), isNull);
    expect(giftCodeIn('선물 코드: K7Q-4M0'), isNull);
    expect(giftCodeIn(''), isNull);
  });

  test('the paste button (loose) also takes a K7Q-4MX-shaped word anywhere', () {
    expect(giftCodeIn('민지가 보냄 → K7Q-4MX 넣어 봐', loose: true), 'K7Q4MX');
    expect(giftCodeIn('AB0-CDE 그리고 K7Q-4MX', loose: true), 'K7Q4MX'); // the first one that can be a code
    expect(giftCodeIn('K7Q4MX를 넣어', loose: true), isNull); // undashed inside a sentence: too likely a word
    expect(giftCodeIn(msg, loose: true), 'K7Q4MX');
  });

  test('deadline: the day in Korea (UTC+9), not the phone or UTC day', () {
    expect(giftDeadline(DateTime.utc(2026, 12, 11, 5)), '12월 11일');
    expect(giftDeadline(DateTime.utc(2026, 12, 10, 15, 30)), '12월 11일'); // 00:30 KST
    expect(giftDeadline(DateTime.utc(2026, 12, 31, 14, 59)), '12월 31일');
    expect(giftDeadline(DateTime.parse('2026-12-11T05:00:00.000Z')), '12월 11일');
  });

  test('the message is the mockup m1 text, word for word', () {
    expect(objectParticle('여행 한 권'), '을');
    expect(objectParticle('캐나다'), '를');
    expect(objectParticle('Paris 2026'), '를');
    expect(giftMessage(title: '캐나다', code: 'K7Q4MX', expires: DateTime.utc(2026, 12, 11, 5)), msg);
  });
}
