# Google Play Billing API (2026-12-05)

The app sells one consumable product, `book_1`. Play Console sets its price to 1,500 KRW. The app starts the purchase before photo picking, verifies it with the Worker, and stores the purchase token on the new book. The preview can be refunded under the existing monthly refund limit; confirmation unlocks the book and its first full edit.

Tester builds use `--dart-define=FREE_BOOKS=2` (also the default). Production builds use `--dart-define=FREE_BOOKS=0`. `DEV_FREE=true` bypasses billing. Free books use the existing flow without a purchase.

All routes require `x-app-token`. Requests and responses are JSON.

| Route | In | Out |
|---|---|---|
| `POST /purchase` | `{device, book, token, product:"book_1"}` | `{ok:true, order:<Google order id>}` |
| `POST /purchase/refund` | `{device, book, token, reason:"user"\|"auto"\|"lost"}` | `{ok:true}` |
| `POST /purchase/confirm` | `{device, book, token}` | `{ok:true}` |

- `device` is the Android ID; D1 stores only its SHA-256 hash. `book` is a local book ID or the reserved value `credit`.
- `/purchase` verifies the token against Google Android Publisher and accepts only `purchaseState == 0`. An unpaid or unknown token gives HTTP 402 `{error:"unpaid"}`; verification outage gives HTTP 503 `{error:"verify"}`. The app does not consume a purchase after either response. If Google reports `acknowledgementState == 0`, the Worker acknowledges the purchase (an error there, such as 400 "already acknowledged", does not fail the request).
- A repeated token for the same device and book returns the same order. A token registered for `credit` can move once to a real book on the same device. Another device's token gives HTTP 409 `{error:"used"}`. This device's token already spent on another book, or refunded, gives HTTP 409 `{error:"used", known:true, book, refundable}` (`book` = the book the token is bound to; `refundable` = still paid and unconfirmed): the app consumes it so it never blocks the next purchase. If `refundable` and that book was never saved on the phone (a 200 lost on its way back), the app first queues an automatic refund for it.
- `/purchase/refund` requires the matching token, device and real book, and refuses a confirmed purchase (HTTP 409 `{error:"confirmed"}`). It calls Google's order refund with `revoke=false` and marks the row refunded with its `reason`. Repeats return `{ok:true}`. An order Google already refunded counts as refunded; one it refuses for good (4xx other than 401/408/409/429) answers `{ok:true, manual:true}`, stays `refunding` with reason `stuck:<reason>` and is counted in GET /usage `refundStuck`: the operator refunds it in Play Console and the cron marks it. Monthly caps (HTTP 429 `{error:"limit"}`):
  - `reason:"user"` (취소하고 환불받기): the device's rows in `refunds` for this KST month must not exceed `REFUND_MONTH`. The app calls `/refund` (which records the row and the feedback) first, so the current refund is already counted.
  - `reason:"auto"` (pick failure, AI month ceiling, a charged book that was never saved): at most `AUTO_MONTH` (default 10) a KST month per device, higher than the person's own limit because each one is our failure, counted from `purchases` rows refunded with reason `auto` (by purchase time).
  - `reason:"lost"` (a paid, unconfirmed book that is no longer on the phone): at most `LOST_MONTH` (default 3) a KST month per device by refund time, kept in `refunds` under `lost|<month>` so it never uses up the person's own refunds.
- `POST /purchase/open` `{device}` gives `{open:[{book, token}]}`: this device's paid, unconfirmed purchases. The app asks once per start; `credit` rows become credits again, rows whose book is gone are refunded as `lost`, and an unlocked book is confirmed again.
- `/purchase/confirm` marks the purchase confirmed (`[결제 확정]`) so it can no longer be refunded. It needs the matching token, device and book and an unrefunded row, else HTTP 409.
- The app records the charge in prefs (`pendingCharges`) before it asks `/purchase`; on the next start, a charge whose book was never saved is refunded with `reason:"auto"`. No payment starts while GET /usage does not answer or says `capHit` (also true for 1-2 h after OpenAI refused for good, `aiDown`). Any `/purchase` answer other than 200, 402 or 409 means "charged, not confirmed": the purchase stays unconsumed and the app restores it as a credit.
- Purchased but unconsumed `book_1` transactions are verified under `credit` on app start or from the purchase stream, then consumed and added to local credit tokens. A credit is transferred to the new book before another Play purchase is started; a credit the Worker refuses (402/409) is dropped. Pending refunds and pending confirmations are stored in prefs and retried at app start.
- A user refund deletes the book only after the Worker refunded it. At the limit (429) the book is kept. When the Worker cannot be reached, the refund is queued (`deleteAfter`) and the book stays, locked (no confirming), with the status line 「환불을 기다리는 중이에요」; a later 200 deletes it. A later 429 drops the queued refund, keeps the book and tells the person on its next open; a later 409 drops it and keeps the book.
- All `/purchase*` routes use the `PURCHASE_LIMIT` binding (20 a minute, keyed by the hashed device, not the IP). The Worker needs the secret `GOOGLE_SA_JSON` (service account JSON, set with `wrangler secret put GOOGLE_SA_JSON`) and `PACKAGE = "kr.dot.tripbook"` in `wrangler.toml`. Never commit the key.

Play Console setup remains: create and activate `book_1` at 1,500 KRW, grant the service account Android Publisher access, and add license testers. Apply `migrations/0006_purchases.sql` before deploying the Worker.
