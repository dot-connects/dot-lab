// App-screen design tokens, copied from mockups/shelf/r4-all.src.html :root and its classes.
import 'dart:io';
import 'dart:typed_data';
import 'dart:ui' show Codec, ImmutableBuffer;

import 'package:flutter/foundation.dart' show SynchronousFuture;

import 'package:material_ui/material_ui.dart';

class C {
  static const paper = Color(0xFFF4EFE7);
  static const ink = Color(0xFF2B2621);
  static const ink2 = Color(0xFF655C51); // r38 v3: 5:1 on the cream (was 7D7366)
  static const oak1 = Color(0xFFC69C6D);
  static const oak2 = Color(0xFF9A6F45);
  static const tint = Color(0xFFE7DCCB);
  static const line = Color(0xFFCCC7BC);
  static const body = Color(0xFF4D463E); // paragraph text
  static const card = Color(0xFFF9F5EE); // .alb, .add>div, .sg>div -- r28: lighter than the paper, with [cardEdge]
  static const cardEdge = Color(0x245A4630);
  static const cardOn = Color(0xFFE4D7C3); // .alb.sel, .add>div.fill
  static const warn = Color(0xFFEFDCC2); // delete confirm
  static const wallBottom = Color(0xFFEFE8DC);
  static const dash = Color(0xFFBBAA90);
  static const toggleOff = Color(0xFFD8CDBC);
  static const pickedBg = Color(0xFFD9C9B0);
  static const gridBg = Color(0xFFDDD3C4);
  static const zeroRing = Color(0xFFB9AE9E);
  static const subOnInk = Color(0xFFCFC6B9);
}

// App UI font. The mockup uses IBM Plex Sans KR, which is not bundled yet: Pretendard stands in until it is.
const fUi = 'Pretendard';
const fNum = 'InterTight';

/// UI text style (Pretendard).
TextStyle ui(double size, {FontWeight w = FontWeight.w400, Color color = C.ink, double? h}) =>
    TextStyle(fontFamily: fUi, fontSize: size, fontWeight: w, fontVariations: [FontVariation('wght', w.value.toDouble())], color: color, height: h);
// Pretendard is one variable font: the weight goes through the wght axis (as nm() does for Inter Tight).

/// The shelf's text: Pretendard at medium weights with its own tracking (operator 12-27).
TextStyle rd(double size, {FontWeight w = FontWeight.w500, Color color = C.ink, double? h, double? ls}) =>
    ui(size, w: w, color: color, h: h).copyWith(letterSpacing: ls);

/// Number text style (Inter Tight, a variable font: weight goes through the wght axis).
TextStyle nm(double size, {FontWeight w = FontWeight.w500, Color color = C.ink, double? h, double? ls}) => TextStyle(
      fontFamily: fNum,
      fontFamilyFallback: const [fUi],
      fontSize: size,
      fontWeight: w,
      fontVariations: [FontVariation('wght', w.value.toDouble())],
      color: color,
      height: h,
      letterSpacing: ls,
    );

/// CSS word-break:keep-all: glue the letters of each word so lines break only at spaces.
String kw(String s) => s.split(' ').map((w) => w.characters.join('⁠')).join(' ');

const weekdays = ['월', '화', '수', '목', '금', '토', '일']; // DateTime.weekday 1..7

String fmtInt(int n) => n.toString().replaceAllMapped(RegExp(r'\B(?=(\d{3})+(?!\d))'), (_) => ',');

String two(int n) => n.toString().padLeft(2, '0');

ThemeData appTheme() => ThemeData(
      fontFamily: fUi,
      scaffoldBackgroundColor: C.paper,
      colorScheme: ColorScheme.fromSeed(seedColor: C.ink, surface: C.paper),
      splashFactory: NoSplash.splashFactory,
    );

/// "assets/..." = bundled, `gallery:<id>` = a phone photo's thumbnail (via [galleryThumbs]) [long] px on its long
/// side, else a file.
ImageProvider imageOf(String path, {int long = 320}) => path.startsWith('assets/')
    ? AssetImage(path)
    : path.startsWith('gallery:')
        ? GalleryImage(path.substring(8), long: long)
        : FileImage(File(path));

/// Gallery thumbnail sizes: few steps, so a photo drawn at nearby sizes shares one cached thumbnail.
int thumbLong(int px) => px <= 320 ? 320 : px <= 640 ? 640 : px <= 1280 ? 1280 : 1600;

/// Decode at about the size it is drawn, not at the stored 1600-4000 px (shelf covers, photo tiles: memory, CPU, heat).
/// Fit in a square twice the box's long side, so a cover crop stays sharp for photos up to 2:1.
ImageProvider sizedImage(BuildContext context, String path, double? w, double? h) {
  final side = [w, h].whereType<double>().fold<double>(0, (a, b) => a > b ? a : b);
  if (side <= 0 || !side.isFinite) return imageOf(path);
  final px = (side * MediaQuery.devicePixelRatioOf(context) * 2).round();
  // the gallery thumbnail is asked at that size too (a fixed 320 px was stretched 3x on a big tile and looked blurry)
  return ResizeImage(imageOf(path, long: thumbLong(px)), width: px, height: px, policy: ResizeImagePolicy.fit);
}

/// Thumbnail loader for `gallery:<id>` images; set once at start-up (main.dart) to the phone source.
Future<Uint8List?> Function(String id, int long)? galleryThumbs;

class GalleryImage extends ImageProvider<GalleryImage> {
  final String id;
  final int long;
  const GalleryImage(this.id, {this.long = 320});

  @override
  Future<GalleryImage> obtainKey(ImageConfiguration configuration) => SynchronousFuture(this);

  @override
  ImageStreamCompleter loadImage(GalleryImage key, ImageDecoderCallback decode) =>
      MultiFrameImageStreamCompleter(codec: _load(decode), scale: 1);

  Future<Codec> _load(ImageDecoderCallback decode) async {
    final bytes = await galleryThumbs?.call(id, long);
    if (bytes == null) throw StateError('no thumbnail for $id');
    return decode(await ImmutableBuffer.fromUint8List(bytes));
  }

  @override
  bool operator ==(Object other) => other is GalleryImage && other.id == id && other.long == long;
  @override
  int get hashCode => Object.hash(id, long);
}

/// A card on the paper (r28): its fill, rounded, with a hairline edge so it reads as an object, not a stain.
BoxDecoration cardDeco({Color color = C.card, double r = 14}) =>
    BoxDecoration(color: color, borderRadius: BorderRadius.circular(r), border: Border.all(color: C.cardEdge, width: .8));
