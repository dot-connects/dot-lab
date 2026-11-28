import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/book/phone_source.dart';

void main() {
  test('abroad: Hangul province beats a local-script locality', () {
    expect(
      placeName(['Kecamatan Denpasar Selatan', 'Kota Denpasar', null, '발리']),
      '발리',
    );
  });
  test('no Hangul anywhere: first name without its admin prefix', () {
    expect(
      placeName(['Kecamatan Kuta', 'Kabupaten Badung', '', 'Bali']),
      'Kuta',
    );
  });
  test('Korea: the locality stays', () {
    expect(placeName(['강릉시', null, '경포대', '강원특별자치도']), '강릉시');
  });
  test('nothing', () {
    expect(placeName([null, ' ', null, null]), isNull);
  });
}
