// D6 설정 (mockup §10): two defaults and a few lines to read.
import 'package:material_ui/material_ui.dart';

import '../core/library.dart';
import 'shelf.dart';
import 'tokens.dart';
import 'widgets.dart';

/// Two defaults saved only on [저장] (T-0214): the choices stay a draft until then; leaving with changes asks first.
class SettingsScreen extends StatefulWidget {
  final ShelfView view;
  final String quality; // reduced|original
  final int books, freeLeft;
  final String access; // "모두 허용 · 위치 읽기 켜짐"
  final String version;
  final void Function(ShelfView view, String quality) onSave;
  final VoidCallback onBack, onAccess;
  final VoidCallback? onTerms; // opens the privacy policy page
  final VoidCallback? onRate; // this app's Play page
  final VoidCallback? onReport; // 문제 신고: a wrong or harmful written line (report_dialog.dart)
  final VoidCallback? onLab; // test builds only: share the last pick's previews and numbers
  const SettingsScreen({
    super.key,
    required this.view,
    required this.quality,
    required this.books,
    required this.freeLeft,
    required this.access,
    required this.version,
    required this.onSave,
    required this.onBack,
    required this.onAccess,
    this.onTerms,
    this.onRate,
    this.onReport,
    this.onLab,
  });

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  late ShelfView view = widget.view;
  late String quality = widget.quality;
  bool get dirty => view != widget.view || quality != widget.quality;

  void _save() => widget.onSave(view, quality);

  /// [취소], the back glyph and the system back: leave at once when nothing changed, else ask.
  Future<void> _leave() async {
    if (!dirty) return widget.onBack();
    final save = await showDialog<bool>(context: context, builder: (c) => AlertDialog(
      title: const Text('저장하지 않고 나갈까요?'),
      content: const Text('바꾼 기본값이 사라져요.'),
      actions: [
        TextButton(onPressed: () => Navigator.of(c).pop(false), child: const Text('나가기')),
        TextButton(onPressed: () => Navigator.of(c).pop(true), child: const Text('저장')),
      ],
    ));
    if (save == null || !mounted) return;
    save ? _save() : widget.onBack();
  }

  @override
  Widget build(BuildContext context) {
    // one line of a group: title, a small line under it, the value (or a chevron when it opens something)
    Widget row(String t, String s, String? v, {VoidCallback? onTap, bool first = false}) => GestureDetector(
          onTap: onTap,
          behavior: HitTestBehavior.opaque,
          child: Container(
            padding: const EdgeInsets.fromLTRB(14, 13, 12, 13),
            decoration: first ? null : const BoxDecoration(border: Border(top: BorderSide(color: C.cardEdge))),
            child: Row(children: [
              Expanded(
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text(t, style: ui(14, w: FontWeight.w600)),
                  if (s.isNotEmpty) ...[
                    const SizedBox(height: 3),
                    Text(kw(s), style: ui(11.5, color: C.ink2, h: 1.4)),
                  ],
                ]),
              ),
              const SizedBox(width: 10),
              if (v != null) Text(v, style: nm(13, color: C.ink2)) else const Icon(Icons.chevron_right_rounded, size: 20, color: C.ink2),
            ]),
          ),
        );
    Widget group(List<Widget> rows) =>
        Container(decoration: cardDeco(), child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: rows));
    final w = widget, used = freeBooks - w.freeLeft;
    return PopScope(
      canPop: !dirty,
      onPopInvokedWithResult: (popped, _) {
        if (!popped) _leave();
      },
      child: NbScaffold(
      onBack: _leave,
      title: '설정',
      dot: dirty,
      right: Row(mainAxisSize: MainAxisSize.min, children: [
        GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTap: _leave,
          child: Padding(padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 8), child: Text('취소', style: ui(15, w: FontWeight.w500))),
        ),
        const SizedBox(width: 4),
        GestureDetector(
          onTap: dirty ? _save : null,
          child: Container(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 7),
            decoration: BoxDecoration(color: dirty ? C.ink : C.toggleOff, borderRadius: BorderRadius.circular(18)),
            child: Text('저장', style: ui(15, w: FontWeight.w700, color: dirty ? C.paper : C.ink2)),
          ),
        ),
      ]),
      body: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        const OptLabel('책장 기본 보기', top: 0),
        Sg([for (final v in ShelfView.values) SgItem(v, v.label)], view, (v) => setState(() => view = v)),
        const OptLabel('화질 기본값', note: '책마다 바꿀 수 있어요'),
        Sg(const [SgItem('reduced', '조금 낮추기'), SgItem('original', '원본 그대로')], quality, (q) => setState(() => quality = q)),
        const OptLabel('내 책', top: 22),
        group([
          row('만든 책', freeBooks == 0 ? '1권 1,500원' : w.freeLeft == 0 ? '무료 $freeBooks권 중 $used권 씀 · 다음 책부터 1권 1,500원' : '무료 $freeBooks권 중 $used권 씀', '${w.books}권', first: true),
          row('사진 접근', w.access, null, onTap: w.onAccess),
        ]),
        const OptLabel('정보', top: 22),
        group([
          row('개인정보처리방침', '원본은 폰에만. 작은 미리보기만 AI로 보내고 작업이 끝나면 지워요', null, onTap: w.onTerms, first: true),
          if (w.onReport != null) row('문제 신고', '책에 쓰인 글이 이상하거나 불편하면 알려 주세요', null, onTap: w.onReport),
          if (w.onRate != null) row('Play에서 평가하기', '', null, onTap: w.onRate),
          if (w.onLab != null) row('실험용 기록 보내기', '마지막 사진 고르기의 미리보기·숫자 (시험판에만)', null, onTap: w.onLab),
          row('버전', '', w.version),
        ]),
      ]),
      ),
    );
  }
}
