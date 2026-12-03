// The runtime's frame math (assets/book/free.js) is tested in node (test/js/free_test.js); this runs it with the Dart tests.
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

void main() {
  test('free.js: clamp, magnets, angle snap, resize, cover scale (node)', () async {
    final ProcessResult r;
    try {
      r = await Process.run('node', ['test/js/free_test.js'], runInShell: true);
    } on ProcessException {
      markTestSkipped('node is not installed');
      return;
    }
    expect(r.exitCode, 0, reason: '${r.stdout}\n${r.stderr}');
  });
}
