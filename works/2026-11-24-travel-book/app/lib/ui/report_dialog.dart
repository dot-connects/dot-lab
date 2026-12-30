// 설정 > 문제 신고: a wrong or hurtful line the AI wrote is reported inside the app (Play's AI-content rule), the same shape as
// the refund popup. Someone who wants an answer writes an email instead: a report carries nothing to answer to.
import 'package:material_ui/material_ui.dart';

import 'tokens.dart';

/// Key sent to the Worker (REPORT_REASONS) and what the chip says.
const reportReasons = [('harmful', '글이 불편해요'), ('wrong', '글이 사실과 달라요'), ('photo', '사진이 이상해요'), ('other', '그 밖의 문제')];

class ReportDialog extends StatefulWidget {
  /// Sends the report; false = it did not arrive (the dialog stays, nothing typed is lost).
  final Future<bool> Function(String reason, String text) send;
  final VoidCallback onMail;
  const ReportDialog({super.key, required this.send, required this.onMail});
  @override
  State<ReportDialog> createState() => _ReportDialogState();
}

class _ReportDialogState extends State<ReportDialog> {
  final _text = TextEditingController();
  String? _reason;
  bool _busy = false, _failed = false;

  @override
  void dispose() {
    _text.dispose();
    super.dispose();
  }

  Future<void> _send() async {
    setState(() => _busy = true);
    final ok = await widget.send(_reason!, _text.text.trim());
    if (!mounted) return;
    if (ok) return Navigator.of(context).pop(true);
    setState(() {
      _busy = false;
      _failed = true;
    });
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        backgroundColor: C.paper,
        title: Text('어떤 문제가 있나요?', style: ui(17, w: FontWeight.w800)),
        content: SingleChildScrollView(
          child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('고른 이유와 적은 글만 보내요. 책과 사진은 보내지 않아요. 답을 받고 싶거나 환불 문의라면 메일로 알려 주세요.', style: ui(13, color: C.body, h: 1.45)),
            const SizedBox(height: 10),
            Wrap(spacing: 8, runSpacing: 8, children: [
              for (final (k, label) in reportReasons)
                ChoiceChip(
                  key: ValueKey('report-$k'),
                  label: Text(label, style: ui(12.5, w: FontWeight.w600, color: _reason == k ? C.paper : C.ink)),
                  selected: _reason == k,
                  selectedColor: C.ink,
                  backgroundColor: C.card,
                  showCheckmark: false,
                  side: BorderSide.none,
                  onSelected: (_) => setState(() => _reason = k),
                ),
            ]),
            const SizedBox(height: 12),
            TextField(
              key: const ValueKey('report-text'),
              controller: _text,
              maxLength: 500,
              maxLines: 4,
              decoration: const InputDecoration(border: OutlineInputBorder(), hintText: '이상한 글을 옮겨 적어 주시면 고치기 쉬워요'),
            ),
            if (_failed) Text('보내지 못했어요. 잠시 뒤에 다시 누르거나 메일로 알려 주세요.', style: ui(12.5, color: C.ink, h: 1.4)),
          ]),
        ),
        actions: [
          TextButton(key: const ValueKey('report-mail'), onPressed: _busy ? null : widget.onMail, child: const Text('메일로 문의')),
          TextButton(key: const ValueKey('report-send'), onPressed: _busy || _reason == null ? null : _send, child: Text(_busy ? '보내는 중' : '보내기')),
        ],
      );
}
