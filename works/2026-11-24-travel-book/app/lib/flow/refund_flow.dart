// 취소하고 환불받기 (operator 12-02): two questions, the feedback, the refund, one short end screen. The first popup offers
// 다듬기 once more; the second asks what was wrong (quick chips and a note, neither needed: the money does not wait for a reason); [책 그대로 두기] in either only
// closes the popup. The book is deleted at the end; a refunded book counts as neither free nor paid.
import 'package:material_ui/material_ui.dart';

import '../core/book.dart';
import '../device/making_channel.dart' show deviceId;
import '../pipeline.dart' show kDevFree;
import '../ui/price_sheet.dart' show bookPrice;
import '../ui/tokens.dart';
import '../ui/widgets.dart';
import 'app.dart';

/// Quick chips of the feedback popup: (key sent to the Worker, label).
const refundChips = [
  ('photos', '사진을 잘못 골랐어요'),
  ('text', '글이 어색해요'),
  ('design', '디자인이 별로예요'),
  ('pages', '생각보다 쪽이 적어요'),
  ('other', '기타'),
];

/// 지우기 on the shelf. A paid book not confirmed yet goes through the refund first: its token lives only in the book, so
/// deleting it straight away kept the person's money. False = the book is still there.
Future<bool> deleteFromShelf(BuildContext context, App app, Book b) async {
  if (b.purchaseToken != null && !b.unlocked && !b.gifted) {
    if (app.refundPending(b.id)) {
      toast(context, '환불하고 있어요. 끝나면 이 책은 저절로 지워져요');
      return false;
    }
    if (app.making.contains(b.id) || app.writes.containsKey(b.id)) {
      toast(context, '만드는 중이에요. 다 만들면 환불받고 지울 수 있어요');
      return false;
    }
    await refundBook(context, app, b, fromShelf: true);
    return await app.store.load(b.id) == null;
  }
  await app.store.delete(b.id);
  return true;
}

/// [fromShelf]: asked by 지우기 on the shelf (nothing to replace under the end screen, and a payment the Worker does not
/// hold for this phone must not keep the book undeletable).
Future<void> refundBook(BuildContext context, App app, Book b, {bool fromShelf = false}) async {
  final paid = b.paid || b.purchaseToken != null, word = paid ? '환불' : '삭제';
  final go = await showDialog<bool>(
    context: context,
    builder: (c) => AlertDialog(
      backgroundColor: C.paper,
      title: Text(paid ? '환불받을까요?' : '이 책을 지울까요?', style: ui(17, w: FontWeight.w800)),
      content: Text(paid ? '결제를 확정하면 다듬기로 글·사진·표지를 고칠 수 있어요. 환불하면 이 책은 지워져요.' : '확정하면 다듬기로 글·사진·표지를 고칠 수 있어요. 지우면 이 책은 사라져요.',
          style: ui(13.5, color: C.body, h: 1.45)),
      actions: [
        TextButton(key: const ValueKey('refund-cancel-1'), onPressed: () => Navigator.of(c).pop(false), child: const Text('책 그대로 두기')),
        TextButton(key: const ValueKey('refund-go-1'), onPressed: () => Navigator.of(c).pop(true), child: Text(paid ? '그래도 환불받기' : '그래도 지우기')),
      ],
    ),
  );
  if (go != true || !context.mounted) return;
  final fb = await showDialog<({List<String> chips, String text})>(context: context, builder: (c) => _FeedbackDialog(word: word));
  if (fb == null || !context.mounted) return;
  // a write that started while the popups were open: its answer comes first
  if (app.making.contains(b.id) || app.writes.containsKey(b.id)) {
    toast(context, '만드는 중이에요. 다 만들면 다시 해 주세요');
    return;
  }
  app.refunding.add(b.id);
  try {
    await _refund(context, app, b, fb, paid: paid, fromShelf: fromShelf);
  } finally {
    app.refunding.remove(b.id);
  }
}

Future<void> _refund(BuildContext context, App app, Book b, ({List<String> chips, String text}) fb, {required bool paid, required bool fromShelf}) async {
  // the feedback and the refund count go to the Worker (a failure never blocks the refund: the payment is the person's)
  final id = kDevFree ? null : (await deviceId())?.toLowerCase();
  if (id != null) {
    try {
      await app.pipe.ai.refund(id, b.id, fb.chips, fb.text).timeout(const Duration(seconds: 8));
    } catch (_) {}
  }
  // the money first, the book after: a refused refund keeps the book (it was paid for)
  final status = await app.refundByUser(b);
  if (status == 429 || status == 409 && !fromShelf) {
    if (context.mounted) toast(context, status == 429 ? '이번 달 환불을 다 썼어요. 책은 그대로 있어요' : '환불하지 못했어요. 책은 그대로 있어요');
    return;
  }
  if (status == 409) { // fromShelf: the Worker holds no refundable payment for this book (another phone's, say); never delete it unasked
    if (!context.mounted) return;
    final anyway = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        backgroundColor: C.paper,
        title: Text('환불할 결제를 찾지 못했어요', style: ui(17, w: FontWeight.w800)),
        content: Text('책을 지우면 환불받지 못해요. 설정의 문제 신고에서 메일로 알려 주시면 확인해 드려요.', style: ui(13.5, color: C.body, h: 1.45)),
        actions: [
          TextButton(onPressed: () => Navigator.of(c).pop(false), child: const Text('책 그대로 두기')),
          TextButton(key: const ValueKey('delete-anyway'), onPressed: () => Navigator.of(c).pop(true), child: const Text('그래도 지우기')),
        ],
      ),
    );
    if (anyway == true) {
      await app.store.delete(b.id);
      app.shelfChanged.value++;
    }
    return;
  }
  if (status != 200) {
    // queued: the book stays (locked) until the refund goes through, then it is deleted
    app.shelfChanged.value++;
    if (context.mounted) toast(context, '인터넷에 연결되면 환불돼요. 그때 이 책은 지워져요');
    return;
  }
  await app.store.delete(b.id);
  app.shelfChanged.value++;
  if (!context.mounted) return;
  final done = MaterialPageRoute<void>(builder: (_) => RefundDoneScreen(paid: paid));
  await (fromShelf ? Navigator.of(context).push(done) : Navigator.of(context).pushReplacement(done));
}

class _FeedbackDialog extends StatefulWidget {
  final String word;
  const _FeedbackDialog({required this.word});
  @override
  State<_FeedbackDialog> createState() => _FeedbackDialogState();
}

class _FeedbackDialogState extends State<_FeedbackDialog> {
  final _text = TextEditingController();
  final _chips = <String>{};

  @override
  void dispose() {
    _text.dispose();
    super.dispose();
  }

  bool get _ready => _chips.isNotEmpty || _text.text.trim().isNotEmpty;

  @override
  Widget build(BuildContext context) => AlertDialog(
        backgroundColor: C.paper,
        title: Text('어떤 점이 마음에 안 들었나요?', style: ui(17, w: FontWeight.w800)),
        content: SingleChildScrollView(
          child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('안 적어도 돼요. 적어 주시면 책을 더 잘 만드는 데 써요.', style: ui(13, color: C.body, h: 1.45)),
            const SizedBox(height: 10),
            Wrap(spacing: 8, runSpacing: 8, children: [
              for (final (k, label) in refundChips)
                ChoiceChip(
                  key: ValueKey('chip-$k'),
                  label: Text(label, style: ui(12.5, w: FontWeight.w600, color: _chips.contains(k) ? C.paper : C.ink)),
                  selected: _chips.contains(k),
                  selectedColor: C.ink,
                  backgroundColor: C.card,
                  showCheckmark: false,
                  side: BorderSide.none,
                  onSelected: (on) => setState(() => on ? _chips.add(k) : _chips.remove(k)),
                ),
            ]),
            const SizedBox(height: 12),
            TextField(
              key: const ValueKey('feedback-text'),
              controller: _text,
              maxLength: 300,
              maxLines: 4,
              onChanged: (_) => setState(() {}),
              decoration: const InputDecoration(border: OutlineInputBorder(), hintText: '직접 적어 주세요'),
            ),
          ]),
        ),
        actions: [
          TextButton(key: const ValueKey('refund-cancel-2'), onPressed: () => Navigator.of(context).pop(), child: const Text('책 그대로 두기')),
          TextButton(
            key: const ValueKey('refund-submit'),
            onPressed: () => Navigator.of(context).pop((chips: _chips.toList(), text: _text.text.trim())),
            child: Text('${_ready ? '보내고' : '건너뛰고'} ${widget.word}받기'.replaceFirst('삭제받기', '지우기')),
          ),
        ],
      );
}

/// 환불했어요: a check, one line on where the money goes, [책장으로].
class RefundDoneScreen extends StatelessWidget {
  final bool paid;
  const RefundDoneScreen({super.key, required this.paid});
  @override
  Widget build(BuildContext context) => Scaffold(
        backgroundColor: C.paper,
        body: SafeArea(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
            child: Column(children: [
              const Spacer(),
              Container(width: 64, height: 64, decoration: const BoxDecoration(color: C.ink, shape: BoxShape.circle), child: const Icon(Icons.check, color: Colors.white, size: 32)),
              const SizedBox(height: 22),
              Text(paid ? '환불했어요' : '지웠어요', style: ui(22, w: FontWeight.w800)),
              const SizedBox(height: 10),
              Text(paid ? '$bookPrice은 결제한 수단으로 돌아가요.\n카드는 보통 3~5일 걸려요.' : '무료 책이라 돌려받을 돈은 없어요.\n무료 권은 그대로 남아 있어요.',
                  textAlign: TextAlign.center, style: ui(13.5, color: C.body, h: 1.55)),
              const Spacer(),
              Btn('책장으로', key: const ValueKey('to-shelf'), onTap: () => Navigator.of(context).popUntil((r) => r.isFirst)),
            ]),
          ),
        ),
      );
}
