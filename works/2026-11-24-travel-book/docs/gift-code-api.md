# 선물 코드 API (2026-12-04)

Gifts go by code instead of a .tbook file (operator 12-04, mockup `mockups/r48-gift-code-final/`). The app uploads the
packed .tbook to R2 through the Worker, gets a 6-character code, and shares one text message. The receiver types or pastes
the code, the app downloads the .tbook and opens it with the existing receive flow (peek, duplicate check, arrival screen).

All routes need the `x-app-token` header (same token as the other routes). JSON in and out unless noted.

| Route | In | Out |
|---|---|---|
| `POST /gift/start` | `{size, title, giver}` (size bytes ≤ 600 MB; title ≤ 40 chars; giver ≤ 20, may be "") | `{id, upload}` (R2 multipart upload) |
| `PUT /gift/part?id=&upload=&n=` | raw bytes, one part (5-16 MB, last may be smaller), n = 1.. | `{etag}` |
| `POST /gift/finish` | `{id, upload, parts: [{n, etag}]}` | `{code: "K7Q4MX", expires: "<ISO UTC>"}` |
| `POST /gift/abort` | `{id, upload}` | `{ok: true}` |
| `POST /gift/find` | `{code}` (any case, with or without `-`, spaces) | `{title, giver, size, expires}`; 404 `{error:"code"}`; 410 `{error:"expired"}` |
| `GET /gift/file?code=` | — | the .tbook bytes (`content-length` set); 404 / 410 as above |

- Code: 6 chars from `ABCDEFGHJKLMNPQRSTUVWXYZ23456789` (no 0 O 1 I). Shown as `K7Q-4MX`; stored without the dash.
- Kept 7 days from finish. After that the object is deleted by the cron; the row stays 60 days so `find` can say
  `expired` instead of `code`.
- Limits: `start` uses the existing 4/min per-IP limiter; `find` and `file` a new `GIFT_LIMIT` 20/min per IP (guessing codes).
- Storage: R2 bucket `dot-lab-travel-book-gifts`, binding `GIFTS`, key `g/<id>`. D1 table `gifts`.
