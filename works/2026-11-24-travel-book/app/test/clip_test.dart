import 'package:flutter_test/flutter_test.dart';
import 'package:tripbook/pipeline.dart';

void main() {
  test('clip keeps its length but never runs past the video', () {
    expect(clipEnd(2000, 4000, 30000), 6000);
    expect(clipEnd(28000, 4000, 30000), 30000);
  });
  test('clip length stays within 1-6 s', () {
    expect(clipEnd(0, 9000, 30000), 6000);
    expect(clipEnd(0, 200, 30000), 1000);
  });
}
