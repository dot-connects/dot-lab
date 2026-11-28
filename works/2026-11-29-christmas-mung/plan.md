# 떡마을 크리스마스 — plan for the 12-05 opening

Decisions: `DECISIONS.md` (D1-D34). Look: mockup `mockups/r3-big-village.html` (village A felt, 썰떡 C fur with a
hair-thin line). This plan covers the 12-05 opening only (D33). 12-12 photo trees, real-time multiplayer (by 12-19)
and market games get their own short plans later.

## What a visitor gets on 12-05

1. Opens the link (or the blog page later). No sign-up. A light-grey 썰떡 with a red scarf (me) stands in front of
   떡 집들; the giant tree is ahead. First screen in < 2 s on a mid phone (three.js from CDN, no big assets).
2. Tap the ground to walk; a far tap runs. No map (D30). 3 s with no input = sit, face the nearest campfire or the
   tree, the camera lifts a little (D10, D34). A "멍 0:12" pill counts; tapping stands me up.
3. While I sit, my seconds go to the village total. The tree's height = log of that total (D31), live:
   "트리 9.6m · 55시간" on screen. My best sit is kept on the device.
4. Ornaments (D11, D20): every 30 min of 멍, Santa once a day, a friend's first visit via my link. An ornament =
   random shape (ball, star, bell, candy cane, mini 떡, mini 털뭉치) + tier (흔함/드묾/아주 드묾). I paint its pattern
   with my finger (6 felt colours), pick one of 8 preset phrases, then drag it onto the tree; it stays. The drawn-shape
   item (1 per invited friend, D32) lets me draw the outline itself. Tap anyone's ornament: country flag + phrase in
   my language (D19, D25). 3 reports hide it.
5. Other people: white 썰떡 (accessories: ribbon, glasses, santa hat, none) replaying recent visitors' walks
   (ghosts), plus "지금 N명" (D9). Strangers sometimes sit at fires.
6. 털뭉치 들판 booth (D17, D24, D28): camera -> on-device cut-out of a dog / cat / person -> a fur creature coloured
   from the photo -> released; it roams the field as an NPC for everyone. Only the spec (colours, kind) is stored.
   Without camera permission the booth offers a random one of the 16 cast creatures.
7. Santa (D13, D29): alternates by the clock — walks round the plaza (tap = today's gift) / flies a reindeer sleigh
   (while I sit, a parachute gift lands next to me). One gift a day either way.
8. Day / night by the visitor's own clock: 19:00-06:00 night (tree lights, windows, stars). 12-25 local: lit all day
   + fireworks all day (D26).
9. Districts (D22, mockup r3 layout): 트리 광장 with 3 fires, 떡 집들 (start), 마켓 거리 (booths, "곧 열려요"),
   털뭉치 들판 (open), 언덕 · 하늘 멍, 심은 나무 숲 ("12-12 오픈" sign), 꽁꽁 호수 (a 4th fire).
10. Sound off until the first tap on a 🔈 button: fire crackle + music-box carol (D14). Languages ko/en/ja/zh-Hans/
    es/pt from the browser (D25).
11. Share: "내 링크로 초대" copies `?from=<my id>`; the friend's first visit gives me an ornament + a drawn-shape item.

## Pieces

```
site/ (GitHub Pages, works/2026-11-29-christmas-mung/site/)
  index.html        canvas + small HUD (pills, 🔈, 초대, 장식함), i18n strings
  js/main.js        loop, camera, input (tap, 3 s sit), day/night, quality tier
  js/world.js       felt village build (from mockup r3), groundY, districts, fires, tree (height from total)
  js/tteok3d.js     썰떡 body (mockup r2/r3), fur LOD: fur near me, toon line far
  js/people.js      ghosts (replay paths), my path recorder, NPC sitting
  js/santa.js       walk / fly alternation, gift
  js/ornaments.js   inventory UI, paint pad, shape pad, drag onto tree, tree sockets, tap -> flag + phrase
  js/booth.js       camera + seg-worker + fluffify (copied from catch, not imported), release
  js/creatures.js   copied from catch site/js (renderer, 16 specs)
  js/net.js         Worker calls, offline fallback (the village still works with no network)
  js/i18n.js        6 languages, 8 phrases
worker/ (Cloudflare Worker "dot-lab-mung" + D1)
```

## Worker API (all JSON; id = random device id in localStorage; country = request.cf.country)

| Route | In | Out / effect |
|---|---|---|
| `POST /hello` | `{id, from?}` | first sight of id: if `from` is a known other id, grant `from` an ornament + a shape item (once per new id, not self, not same IP twice a day). Returns `{inventory, santaToday, total, live}` |
| `GET /state` | — | `{total_hours, live, ornaments: [...latest N + tree page], creatures: [...latest 40], ghosts: [...latest 30 paths]}`; cached 15 s at the edge |
| `POST /beat` | `{id, sitting, path?}` every 20 s | live count (seen in last 60 s); if sitting, add min(real seconds since last beat, 25) to the total; every 1800 s of credited 멍 grants an ornament. `path` = my last walk (<= 60 points) for ghosts |
| `POST /gift` | `{id}` | Santa: one ornament per id per local day (day from the client's tz offset, clamped) |
| `POST /ornament` | `{id, item, pos:[u,v] on the tree, pattern (64x64 PNG, data URL, <= 12 KB) or shape (polygon <= 64 pts), phrase:0-7}` | spends the item; stores; returns the saved ornament |
| `POST /report` | `{id, ornament}` | one report per id per ornament; 3 hides it |
| `POST /creature` | `{id, spec}` | spec validated (kind, colours as hex, numbers in range); 3 a day per id |

Storage: D1 tables `devices(id, first_at, ip_day, from_id)`, `items(id, device, kind, tier, shape, used)`,
`ornaments(id, device, country, item, u, v, pattern, phrase, reports, hidden, at)`, `creatures`, `ghosts`,
`totals(k, n)`. Rate limit binding as in catch (10/min/IP on writes). No personal data: no photos, names or emails.

Tree placement: the client maps a drop to (u = angle 0-1, v = height 0-1 of the current tree); the server keeps
(u, v), so the ornament rides the tree as it grows. Capacity rises with height; the client shows the newest ~400 +
all of mine (draw cost).

## Phone budget

- Target 30+ fps on a mid Android in Threads' in-app browser. Quality tiers by first-second fps: shadows off, pixel
  ratio 1, fewer fur shells, fewer people.
- Fur shells only on the 4 nearest 썰떡 (incl. me); others toon + thin line. 12 ghosts + 6 creatures on screen max.
- Ornaments: one InstancedMesh per shape; painted patterns packed into one atlas texture.

## Verification (each step, by running)

- Headless Chrome 430x932 + CDP touch: tap-walk, 3 s sit, 멍 pill, drag an ornament onto the tree, paint pad strokes
  (down-drag must not scroll), booth without camera (random creature), zero console errors, first frame < 2 s.
- Worker: `node --test` on the pure parts (grant rules, beat crediting cap, validation, report hiding) — these are
  the "expensive if wrong" bits (abuse, double grants). Then `wrangler dev` + the site against it.
- Contrast of HUD text measured. Operator plays on the phone before 12-05.

## Order (each ends runnable and committed)

1. site skeleton from mockup r3: felt village, me, tap/sit, day/night, Santa, ghosts from a local fake — offline.
2. Worker + D1 + tests; net.js; live total -> tree height; /beat, /hello, /gift.
3. Ornaments: inventory, paint pad, shape pad, drag onto tree, reports.
4. Booth (copied catch code) + /creature + roaming NPCs.
5. i18n, sound, invite link, quality tiers, phone checks, deploy Worker, push site (live but unlinked until 12-05;
   index tile + manifest on 12-05).

Out of scope for 12-05: real-time multiplayer, photo trees, market games, the blog page (operator's theme, later).

## Changes after the Fable review (2026-11-29, adopted)

Worker
- `/beat` every 60 s, body as text/plain (no CORS preflight), credit = one atomic UPDATE capped at 70 s since the
  last beat (>= 5 s apart), stops while the tab is hidden; the reply carries `{total, live}`. Per-ipKey cap on
  credited 멍 a day (48 h). Workers Paid ($5/month) needed once traffic is real — operator to confirm.
- The device id is a secret; invites use a separate public `code` (`?from=<code>`).
- Day caps per ipKey (HMAC of the IPv6 /64 or IPv4): new devices 30, ornaments 30, gifts 10, creatures 10, reports 20.
  Santa gift needs >= 60 s credited 멍; client sends its local date, accepted within 1 day of UTC, >= 12 h apart.
  멍 ornaments capped at 6 a day per device (config; tweak to D11 — ask the operator).
- Invite grant when the friend reaches 60 s of credited 멍, 5 a day per inviter, not same ipKey.
- Pattern = 4096 digits 0-6 (64x64, 0 = empty, 1-6 = felt colours), shape = <= 64 integer points; 20 KB body cap.
- Reports count only from devices >= 10 min old with >= 60 s 멍, one per (ornament, ipKey); 3 hide; the owner still
  sees it; 2 hidden ornaments hide all of that device's and refuse new ones.
- Spends and grants atomic (`UPDATE ... WHERE used = 0 RETURNING`, `UNIQUE(item)`); client keeps drafts until saved.
- Creature = `{kind, main, second, top, bottom, bald}` only, spec built on the client; ghosts = 30-row ring of <= 60
  clamped integer points. No server string through innerHTML.
- `/state` memo 15 s in the isolate + `Cache-Control: max-age=15`, polled once a minute; index on ornaments(hidden, at);
  <= 3 ornaments per device in the shared page; my own come with `/hello`.
- Own rate-limit namespaces (beats 60/min/IP, writes 20/min/IP) as flood guards. Off-switch vars as in catch.

Phone
- Static village merged per material (done), fur shells in one draw per part (done), shells 6-8 on phones; creatures
  get a shells option. Gate: `renderer.info.render.calls` < 250 in the headless check.
- Default tier: Lambert felt, glow discs for fire light, blob shadows, pixel ratio <= 1.5. High tier (sheen, shadow map,
  point lights) only after a 3 s median frame time < 20 ms measured from second 2.
- Tree grows mostly in height; width capped ~1.2x; walk radius from the width.
- webglcontextlost handled; the booth pauses the village and is loaded by dynamic import.

Ship
- Booth main path = `<input type=file accept=image/*>` (one photo), camera second; copy seg, seg-worker, blob, geom,
  refine, fluffify.
- One bundle `app.js?v=N` (esbuild, three external) against the Pages 10-min cache.
- README touch rules on a scrollable body (fixed canvas), back links "‹ 시켜본 것들", plain-HTML first screen,
  preconnect jsdelivr, measured with CDP 4x CPU throttle.
- Push the unlinked site on day 1, deploy the Worker on day 2; operator opens it in Threads daily.
- Cut order if behind: fireworks/all-day lights -> fur on others -> carol -> tiers -> tier visuals -> (ask) shape pad
  -> (ask) real ghost paths. Never cut report-hiding, ip caps, the public invite code.
