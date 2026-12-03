# 멍빌리지 plan v3 — logo + reel (2026-12-03)

코드로 확인한 사실 (계획의 전제):
- **주인공은 개가 아니다.** 연회색 털 떡 캐릭터(`#cfcac3`, 빨간 목도리, 대시 눈) — `people.js:51`, `tteok3d.js`. "멍" = 멍때리기. logo 도 이 캐릭터로 간다. 개로 가려면 운영자 결정 필요.
- **눈싸움은 게임에 있다** (`main.js:435-466`, `snow.js`): `#snowBtn` → 탭한 곳에 던짐, 주민은 55 % 확률로 0.7~1.3 s 뒤 되던짐, 3~7 s 마다 11 m 안 주민이 먼저 던짐. `__dbg.setSnow(true)` 로 켠다. 가짜 연출 불필요.
- 털뭉치는 들판(`AT(120,15)` = 13, -7.5) ±4 m 에 6마리+, 주민 18명은 광장 무작위.

## A. logo

- **mark only 로 생성.** gpt-image 는 한글을 뭉갠다 → wordmark "멍빌리지" 는 코드에서 따로 얹는다 (`NotoSansKR-VF` 800, `#ffcd50`, reelcut 과 같은 글꼴). **프로필 사진 = mark 만.**
- 스크립트: `photo-booth/mockups/logo/gen_logo.py` 를 `design/logo/gen_logo.py` 로 복사, `COMMON`/`IDEAS` 만 교체, `DARK`·`split-dark` 분기 삭제.
- 판정: 1024 px 결과를 110 px 원형으로 줄여 4개 나란히 보고 고른다 (PIL 한 줄, 큰 그림으로 고르지 않는다).
- palette (게임 코드): 밤하늘 `#0f1830`→`#2a3560`, 눈 `#f7f5f1`, 몸 `#cfcac3`, 목도리 `#c2463b`, 트리 `#4f8f6c`, 별 `#f4c64e`, 불 `#ff8a3d`, 눈·입 선 `#3b3331`.

```
COMMON = ("Logo mark for 'Mung Village', a cosy 3D web game: a snowy Christmas village at night where everyone sits still, "
  "zones out by a campfire and together grows one giant Christmas tree. The mascot is NOT an animal: a chubby egg-shaped "
  "rice-cake creature covered in short soft felt fur, light warm grey #cfcac3, stubby little arms and feet, two short "
  "horizontal dash eyes in dark brown #3b3331, no nose, no ears, wearing a red knitted scarf #c2463b. "
  "Style: soft matte needle-felt 3D toy, rounded, gentle rim light, calm and sleepy mood, not glossy. "
  "Colours: deep night-blue background graded #0f1830 to #2a3560, snow white #f7f5f1, pine green #4f8f6c, star gold "
  "#f4c64e, campfire orange #ff8a3d as the only warm glow. A few soft out-of-focus snowflakes. "
  "It is used as a round profile picture at 110 pixels: ONE big silhouette, the whole subject inside the central circle "
  "(middle 70% of the canvas), nothing important in the corners, few shapes, strong light-on-dark contrast. "
  "Square 1:1 full-bleed: the background reaches all four edges; do NOT draw a circle, badge, border or rounded icon shape. "
  "No text, letters or numbers. No dog, cat or other animal, no humans, no existing brand logos.")
IDEAS = {
  "face": "Extreme close-up: the mascot's face and scarf fill the circle, eyes closed in a calm doze, a small cap of fresh snow piled on top of its head.",
  "fire": "The mascot sits facing us, seen whole, lit from below by a tiny campfire in front of it; its warm orange glow on the grey fur is the only light.",
  "star": "The mascot hugs a big glowing gold five-point star, as large as its own body, against its chest; the star lights its face.",
  "tree": "Back view: the mascot sits small-shouldered in the snow, scarf tail behind, looking up at one simple chunky pine tree with a gold star, the two shapes overlapping as one silhouette.",
}
```
추천 순서: `face`(110 px 에서 가장 잘 읽힘) > `star` > `fire` > `tree`(두 덩어리라 작게는 불리).

## B. reel v3

구조는 v2 그대로 (play 한 번에 찍기 + count take, 한 번의 dissolve). 바꾸는 것 5개. 자리를 모닥불 `AT(155,6)` 쪽으로 옮기면 1·3·4 가 한 번에 풀린다 — 들판(털뭉치)이 바로 옆이다.

| # | shot (mark) | 길이 | 자막 |
|---|---|---|---|
| 1 | wide → push → crowd | 1.6 + 3.0 + 1.7 = 6.3 | 그대로 |
| 2 | santa | 4.2 | 그대로 |
| 3 | hang | 4.0 | 그대로 |
| 4 | **snow** (신규) | 3.4 | "눈덩이를 던지면" / "주민들이 받아쳐요" |
| 5 | walk (주민+털뭉치 사이) | 3.4 | "주민들, 털뭉치들 사이를" / "천천히 걸어요" |
| 6 | count 10..1 | 10.2 | 그대로 |
| 7 | end card (logo) | 2.4 | — |
| | 합계 | **33.9 s** | |

좌표: `PA=AT(140,8)`=(5.1,-6.1), `PB=AT(125,12)`=(9.8,-6.9), `PC=AT(100,12.5)`=(12.3,-2.2).

**reelcap.mjs (play)**
1. **첫 샷.** 앉는 자리 `(2.6,7.4)` → `AT(155,7.6)`=(3.2,-6.9). 녹화 전(off record) 정리: 나에게서 2.5 m 안, 그리고 나보다 바깥쪽(카메라 쪽) ±25° 6 m 안의 주민은 불 건너편(트리 쪽)으로 `root.position` 을 옮긴다 (`target=null; wait=20`). 산타는 `wide` 시점에 95° 에 있도록 `walkT` 설정(지금은 내 앞을 지나며 나를 가림) → `crowd` 때 화면에 들어온다. v2 가 이미 나·산타를 이렇게 놓는다 — 배치일 뿐 동작은 게임 그대로.
2. **산타.** `to({ s: 0.5, back: 2.6, side: -3.2 })` → `{ s: 0.5, back: 6.8, side: -1.6, h: 2.4, ly: 0.9 }`. 통과 기준(선물 버튼 누른 프레임): 나·산타 둘 다 화면 x 20~80 % 안, 산타 모자 끝이 자막 아래(y > 620/1920). `scr()` 로 찍어 로그.
3. **눈싸움.** hang 뒤 `walkTo(PA)`, 도착하면 `__dbg.setSnow(true)`. rig `{ w:1, back: 6.5, side: 2.5, h: 2.6, ly: 0.8 }`. off record 에서 주민 2명을 PA 의 트리 쪽 3~4 m, 좌우 ±40° 에 세워 둔다. `tap(scr(머리 위치))` 를 0 / 0.6 / 1.2 s 에 (A, B, A), 3.4 s 녹화, `setSnow(false)`. `mark("snow")`. 되던진 공 수를 로그.
4. **걷기.** `walkTo(PB, PC)`, rig `{ ...WALK, back: 5.5, side: -3.5, h: 2.4 }` (넓게: 양옆이 보이게). off record: 주민 4~5명을 PA→PB 양옆 1.5~2.5 m 에, PB 5 m 안 털뭉치가 3 미만이면 `roam` 몇 마리를 PB 근처로. 옛 `WA/WB/WC` 는 삭제.
5. 길이 맞춤: wide 1.8→1.6, push 3.6→3.0.

**reelcap.mjs (count)** — 같은 길 끝에서 만나야 dissolve 가 맞는다: 시작 위치 PB 에서 PC 쪽 1.9 m, `walkTo(PC)`, 앉는 곳 PC. 걷기 시작을 `left(15)` → `left(11)` 로 늦춰 10·9·8 이 걷는 중에 뜨게 한다(2.4 s 절약, 이것 없이는 35 s 를 넘는다).

**reelcut.py** — `caps` 에 `pm["snow"]` 줄 추가 + walk 문구 교체, `WALK_S` 2.4 → 2.8 (PB 지나 2 m). end card: `caption([...])` 위에 `design/logo/mark.png` 를 원형 mask 300 px, 중심 y 620 으로 붙이고 wordmark 는 y 820 부터(120 px), 주소·한 줄은 그대로. **0 초 title card 는 넣지 않는다** — 첫 프레임은 "멍" hook 그대로. logo 는 끝 2.4 s 한 번.

**위험**
- 되던지기는 확률(공 3개에 한 번도 안 올 확률 약 9 %) → 안 오면 다시 찍는다. `Math.random` 을 건드리지 않는다.
- 새 자리 미검증: 155° 쪽 wide 에서 카메라가 언덕(0,-15)·가판대에 걸리는지, PC 에서 트리가 가리는 것 없이 보이는지 → `stride 6` 미리보기로 먼저 본다. 막히면 대안 자리 `AT(275,7.6)`.
- count take 는 23:50 부터 주민이 트리로 모인다 → 주민 무리는 play 의 PA→PB 구간에만 나오고 dissolve 는 PB 뒤라 안 겹친다. 털뭉치 위치는 take 마다 달라 dissolve 14 프레임 동안 겹쳐 보일 수 있다.
- 10·9·8 숫자가 걷는 나를 가리면: count 는 `left(15)` 로 되돌리고 hang 4.0→3.2, walk 3.4→2.6 으로 줄인다.
- 눈 맞을 때의 화면 번쩍(`#splat`)은 UI 숨김 CSS 에 같이 가려진다 — 그대로 둔다.
- logo 가 아직 없으면 end card 는 v2 모양으로 먼저 낸다(reel 이 logo 를 기다리지 않게).
