# 멍빌리지 real-time village (pulled forward from 12-19, operator 2026-12-05)

Spec + implementation plan in one file. Review round 1 (4 lenses, 7 High) is folded in; the log is in
`docs/archive`-style notes at the end.

## Goal and done-when

Other visitors walk, sit and react on my screen within a second, and "지금 N명" follows joins and leaves.
Done when, on the deployed site:
1. Two browsers see each other's character within 1 s of joining (CDP pages log send/receive `Date.now()`; assert < 1000 ms).
2. A walk target, a sit and a reaction from A show on B in < 1000 ms (same timestamps).
3. A chat line from A pops over A's character on B, with A's flag in the bubble.
4. The count goes 1 -> 2 on join and 2 -> 1 within 2 s of a clean close. The silent-phone sweep (no close frame) is
   proven by a room.js unit test with fake times: a socket silent for 90 s is gone at the next 30 s alarm (≤ 120 s).
5. With the Worker unreachable (`?api=` to a dead port locally) or `LIVE=0`, the village runs solo exactly as today.
6. The operator sees the phone + the Threads in-app browser together in one village.

## Decisions (operator 2026-12-05) — add to DECISIONS.md as D61-D65

| # | Decision |
|---|---|
| D61 | Look picked by the visitor (mockup C, design/mp-look): LOOKS below, a sheet before the first entry, changeable from the ... menu, kept in localStorage `mung.look`. **Supersedes D12/D19** (everyone else white, grey = me): people now look as they chose; villagers keep their own looks. |
| D62 | No flag over heads. The flag shows in a chat bubble and on the card when I tap a person. The flying "+1분" flag pills (`flags()`) stay. |
| D63 | Tap a person: a card with flag + their 멍 (fmtHours) + 👋 ❤️ ☃️ 🎄. The other screen: my character hops with the emoji over it + toast "🇰🇷 👋". Muted people (chat mute list) make no hop or toast. No 1:1 chat. |
| D64 | One village room = one SQLite-backed Durable Object (Workers Free), WebSocket Hibernation API. Phones send actions, never per-frame positions; each phone animates walks itself. Off-switch `LIVE="0"`. |
| D65 | People drawn: up to 24, nearest first; villagers hide one per drawn person (18 -> min 6). **Amends D37**: a chat line pops over its speaker when the speaker is in the village, else over a villager as today. |

LOOKS (looks.js, the picker and the drawing share it; index = what goes on the wire):

| c | colour | | a | accessory acc string |
|---|---|---|---|---|
| 0 | `#f3c9d3` pink | | 0 | `scarf` (red, today's me) |
| 1 | `#cfe5c6` green | | 1 | `beanie:#5b84c4` |
| 2 | `#f6e3a6` yellow | | 2 | `earmuffs:#e48fb0` |
| 3 | `#c9d7f0` blue | | 3 | `bowtie:#c2463b` |
| 4 | `#e6d3f2` lilac | | 4 | `flower:#e48fb0` |
| 5 | `#cfcac3` grey (today's me) | | | |

Default (no look sent, bad value, or storage blocked) = `{c:5, a:0}`.

## Architecture

```
phone: new WebSocket(WS_API + "/live", ["mung", "id." + deviceId])        (no ticket round trip)
Worker /live (GET, routed before the "POST only" 404 in handle()):
  LIVE off or no env.VILLAGE -> 503.  Upgrade header missing -> 426.
  device must exist (else 409 "hello first", same as /beat); banned -> 403
  per-network: count of open sockets is checked in the DO (header x-ipk)
  forward to env.VILLAGE.get(idFromName("v1")) with headers upgrade: websocket (required, or no socket comes
  back), x-who, x-cc, x-mung, x-ipk (Worker-computed; the client's own headers are dropped by building a new Request)
DO Village (village.js, imports cloudflare:workers; app.js never imports it):
  fetch: new WebSocketPair, ctx.acceptWebSocket(server), attachment {who, cc, ipk, mung, look:null, at: now}
         response 101 with "Sec-WebSocket-Protocol: mung" (the browser requires the echo)
  setWebSocketAutoResponse("p" -> "q") in the constructor: pings never wake the DO
  webSocketMessage -> room.step(); webSocketClose/Error -> step({t:"bye"}); alarm (see Liveness)
room.js: pure, no Cloudflare imports, unit-tested in node.
```

`who` = the chat tag `hmac(IP_SALT, "who|" + id).slice(0, 8)`, so chat lines and characters share one key.
`cc` may be null -> sent as "", shown as no flag. `mung` = devices.credited seconds at connect (the card shows it; stale is fine).

### Wire protocol (JSON text frames, times in ms)

| from phone | fields | rule |
|---|---|---|
| `hi` | look {c,a}, x, z, p ("stand"/"sit") | first message; joins the room. Socket without `hi` in 10 s is closed (alarm). |
| `st` | x, z, tx, tz (target or null), p | merged walk + pose. Client sends only when the target moves > 1 m or the pose changes, at most every 400 ms. |
| `look` | look | changes my look |
| `emo` | to (who), e 0-3 | `to` must be in the room; one per sender per 3 s |
| `p` | — | ping (auto-answered "q" without waking the DO) |

| from room | fields |
|---|---|
| `snap` | you (who), n, ps: [Player] (everyone who sent `hi`, not me) |
| `join` | p: Player |
| `st` / `look` | who + the fields |
| `emo` | from, to, e, cc |
| `left` | who |
| `n` | n (distinct people who sent `hi`) — after every join/left |
| `chat` | m {id, who, text, at, cc} |
| `bye` | code — before a server close: "replaced" (4001), "full" (4002), "off" (4003) |

Player = `{who, cc, mung, look, x, z, tx, tz, p}`.

### room.js

`makeRoom()` -> `{step(sock, msg, now) -> [{to: sock | "all" | "others", msg}], players(), n()}`.
Each `sock` carries its attachment object; room.js reads/writes it, village.js persists it with serializeAttachment
after every accepted `hi`/`st`/`look`. Rate state (token bucket 6/s burst 12, emo times) lives on the in-memory
sock object only: it resets when the DO hibernates, which only happens after everyone has been quiet (acceptable).
- Validation: look ints in range else default; x, z, tx, tz finite numbers clamped to radius `R - 2` (world.js
  R, copied as a constant into room.js with a comment) and rounded to 0.01; bad -> message dropped.
- Over the bucket -> drop. 40 messages inside one second -> `bye` + close(1008).
- One socket per `who`: a new `hi` from a `who` already present closes the old socket with `bye` replaced (4001);
  the client never reconnects after 4001 (that tab shows the solo village). n counts distinct `who`.
  A close/bye removes the person only if the closing socket is the person's current socket (the replaced socket's
  own close must not remove the new one); rebuild on wake skips sockets that are not OPEN and keeps the newest
  `at` per `who`. Unit test: replace, then the old close arrives -> person still present, n unchanged.
- `look` at most once per 5 s per socket (each change rebuilds a body on every screen).
- Per network: at most 30 sockets with the same ipk (Korean carriers share IPv4 behind NAT); the 31st gets `bye` full (4002).
- Room cap 200 people; beyond -> `bye` full (4002).
- On wake (constructor): rebuild from `ctx.getWebSockets()` + `deserializeAttachment()`.

### Liveness (abrupt disconnects)

- Client: sends the literal text `p` every 25 s (auto-response matches the exact string; a JSON ping would wake the
  DO) and checks for the literal `q` before JSON.parse; no `q` for 60 s -> close that socket and reconnect.
- Hidden tab: close 30 s after `visibilitychange` hidden (Android keeps pinging hidden tabs, which would stay
  counted forever); reopen on visible and on `pageshow` (Back restores from bfcache). `pagehide` closes at once.
- live.js keeps one current socket; events from any older socket are ignored, and the old one is closed before a
  new one opens (so a reconnect's own 4001 never stops the tab).
- DO alarm every 30 s while any socket is open: close sockets whose last activity (max of attachment `at` and
  `getWebSocketAutoResponseTimestamp`, which is null before the first ping) is older than 90 s, and sockets without
  `hi` after 10 s; broadcast `left` + `n`. No sockets -> no alarm. `webSocketClose` calls `ws.close()` to finish the
  handshake.
- Reconnect: 2, 4, 8 ... 60 s with ±50% jitter, reset to 2 s after a socket stays open 30 s. Not after 4001.

### Chat

`/say` keeps every check. After the insert: `env.VILLAGE?.get(...).fetch("https://v/chat", {method:"POST", body})`
with the line + `cc(req)`, inside try/catch (a failed broadcast is logged; the line is saved and the poll still
delivers it). The client keeps the existing /chat poll unchanged (dedup by id already in `show()`); socket lines go
through the same `show()`. `holder(who)` prefers the drawn person with that `who`, else today's villager hash.
Muted `who` = no bubble, no hop, no reaction toast.

### Count

`S.live` = room `n` while the socket is open and `snap` arrived; otherwise the `/state` value. `net.absorb()` keeps
writing `state.live`; main.js reads `live.connected() ? live.n() : S.live`. `/state` polls every 60 s while connected,
20 s when solo.

## Client

- `site/js/live.js`: `start({onSnap, onJoin, onSt, onLook, onEmo, onLeft, onN, onChat})`, `send(msg)` (drops while
  closed), `connected()`, `n()`. WS URL from net.js `API` (`https:` -> `wss:`). `?live=0`, and any `?now=` preview,
  disable it (reel takes stay out of the real room). All handlers wrapped in try/catch.
- `site/js/looks.js`: LOOKS table + `lookAcc(look)` -> {color, acc}.
- `people.js`: export `walk` and a slot factory `makeBody(look, shells)` -> {fur, toon} pair built the same way the
  villagers are, plus `setLook(holder, look)` which rebuilds the body inside the existing root group and replaces
  `holder.P` (and fur/toon refs) so `animate()` drives the new parts; keeps `root.scale`. Only per-character
  accessory geometry is disposed (tteok3d shares geometries/materials through its caches).
- `site/js/players.js`: people in **their own list**, never inside `strangers.list` (villager code reads `s.v`,
  welcome lines, snowball throw-back and the 23:50 gather; none of that may touch a real person). Each person:
  `{who, cc, mung, look, root, P pair, tx, tz, p, hopT}`, walked with `walk` at me's speeds (> 8 m run 4.8, else 2.4),
  a remote `st` more than 3 m off snaps. Nearest 24 drawn, chosen every 2 s with hysteresis (a drawn person leaves
  the set only beyond rank 28); builds at most 2 per frame.
- Shared budget and hooks: the furN LOD pick in main.js runs over villagers + people together; `apart()` includes
  people; `findNear` (main.js ~432) gets a people branch with its own label (flag + "같이 멍 중"), never `s.v`.
- Villagers: `strangers.villagers()` = list minus `s.hidden`; every loop in main.js and chat.js that means villagers
  (findNear, near taps, arrive, snowLife/throwBack, gather, holder, apart) uses it. hidden = min(drawn people, 12).
- Picker sheet (D61) via openSheet: colour swatches, accessory chips, live preview = `me.setLook`, button
  "이 모습으로 들어가기". Shown before the intro sheet when `mung.look` is missing (me.noSit while open); storage
  blocked -> shown once per page load. "내 모습 바꾸기" in the ... menu. Then `live.start()`.
- Me: main.js sends `st` from a small hook in the frame loop (compare target/pose with the last sent; > 1 m or pose
  change, ≥ 400 ms) — no changes inside `walkToMeet`.
- Tap: the people branch of `findNear` opens an openSheet card: flag + "멍 " + fmtHours(mung/3600) + four buttons
  -> `live.send({t:"emo", to, e})` + a mute button (the same mute list as chat).
- chat.js: `myWho` is also set from `snap.you`; `holder(who)` = the drawn person with that who, else a villager from
  `villagers()`.
- Strings in all six languages (ko/en/ja/zh/es/pt), like every UI key.

## Steps

1. `worker/src/room.js` + `worker/test/room.test.js` (snap/join on hi, n by distinct who, replaced 4001, per-ipk and
   room full, clamping, bucket + 1008, emo throttle and unknown target, look default). `node --test`.
2. `worker/src/village.js` (DO), `index.js` exports `Village`, app.js `/live` route (before the POST-only 404, tolerant
   of a missing `env.VILLAGE` so the node tests run) and the /say broadcast; `wrangler.toml`: `LIVE = "1"`,
   `[[durable_objects.bindings]] name = "VILLAGE", class_name = "Village"`, `[[migrations]] tag = "v1",
   new_sqlite_classes = ["Village"]`. Worker tests for /live: no upgrade 426, unknown id 409, LIVE=0 503.
3. looks.js, people.js changes, picker sheet, strings.
4. live.js + main.js wiring (count, st hook, tap card, reactions, chat holder), `?live=0`.
5. Local check (claim a render slot first: ListAgents -> message dot-dev/dot-dev2, "끝" after; not 15:20-16:20):
   wrangler dev + two headless Chromes with CDP touch; the six done-when checks with timestamps; kill one Chrome
   process for check 4; the picker, a look change seen on the other page, the card, villagers 18 -> 17.
6. Deploy: `npx wrangler@4 deploy` first (the old client ignores /live), then build.sh + publish.sh; wait for Pages
   (~10 min cache), repeat checks 1-4 against the live site from two headless Chromes, then the operator's phone +
   the Threads in-app browser (check 6).
7. Wrap-up: DECISIONS D61-D65, T-0206 (12-19 multiplayer done early), ROADMAP Recent.

## Free-plan budget (watch, not a blocker)

DO duration: a room awake around the clock is ~11k GB-s/day of the free 13k; hibernation between messages keeps it
well below at today's traffic.
Per connected visitor: 1 DO request per connection + 1 per 20 incoming frames (pings ~2.4/min, st ~3/min) ≈ 0.3
requests/min, plus Worker `/state` + `/beat` ≈ 2/min. 100k Worker requests/day ≈ 35 people connected around the
clock. Today's traffic is far below; if the Cloudflare dashboard shows > 70k/day, the operator decides on the $5 plan.

## Review log (round 1, 2026-12-05)

Zoom out, naive implementer, failure, rules lenses. Changes: no ticket (device id as a WebSocket subprotocol,
Worker-computed headers); people reuse stranger slots (LOD, taps, apart, bubbles); one socket per who + per-network
cap; ping auto-response + alarm sweep for dead phones; LOOKS table fixed; six languages; LIVE off-switch; measured
done-when; jittered reconnect; chat poll kept; D12/D19 superseded and D37 amended explicitly; heavy-job slot; `?live=0`.
Round 2 (opus): people in their own list (villager code reads `s.v`), replace-close race guarded + tested, upgrade
header on the forward, 30 s alarm + unit-tested sweep, setLook replaces P, no shared-cache dispose, hidden-tab
close + pageshow reopen, stale-socket events ignored, card mute, look throttle, myWho from snap, literal p/q, per-ipk 30,
nearest-24 hysteresis.
Round 3 (opus): High fixed: `snap` replaces the whole people list (drops any who not in ps), `join` upserts by who,
people fade out while the socket is closed (a deploy restarts the room and sends no `left`). Mediums/Lows: tap goes
through onTap (a people branch before villagers), throwAt/placeBlobs see people, setLook swaps every root child (feet
live on the root), the st hook's last-sent resets on reconnect, two-browser checks use separate Chrome profiles.
Villagers are hidden by taking them out of `strangers.list` (and putting them back), so no loop needs a filter.
