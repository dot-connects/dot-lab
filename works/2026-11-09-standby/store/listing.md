# Stand Screen — 스토어 등록정보 (Play Console → 스토어 등록정보 → 기본 스토어 등록정보)

2026-12-03 초안(운영자 확인 전, Play Console 에는 아직 안 넣음): 이름을 한글로, 시계 28가지·새 시계 4종·큰 날짜 달력·배터리 카드 반영.
그림 초안은 `mockups/promo-2026-12/v2/export/` — `feature-a/b-1024x500.png` (그래픽 이미지 2안), `shot-1` ~ `shot-8-1920x1080.png`
(휴대전화 스크린샷, 순서대로). 아이콘은 `store/icon-512.png` 그대로. 11-19 판 그림(`store/shot-*.png`, `feature-1024x500.png`)은
확정 전까지 남겨 둔다. 샷 속 사진은 Unsplash License (`app/standby/src/test/resources/fixtures/NOTICE.md`).

"광고 없음"은 쓰지 않는다 — 테스트 중 보상형 광고를 넣기로 한 결정(T-0191, 2026-11-22)이 살아 있다. 밤 화면의 색도 말하지 않는다.

## 앱 이름 (30자)

스탠드 스크린 - 충전 중 탁상시계

## 간단한 설명 (80자)

충전기에 꽂으면 폰이 탁상시계가 돼요. 시계 28가지에 날씨·일정·사진·수면 소리까지 한 화면에.

## 자세한 설명 (4000자)

충전기에 꽂아 두면 폰이 큰 탁상시계가 됩니다. 책상 위에서, 침대 옆에서, 부엌에서 — 폰을 세워 두기만 하면 돼요.
세워 두면 시계가 켜지는 스탠바이 모드를 안드로이드 폰에서 써 보세요.

■ 충전하면 저절로
- 충전기를 꽂고 화면이 꺼지면 스탠드 스크린이 켜져요. 무선 충전일 때만, 가로로 놓였을 때만 켜지게 할 수도 있어요.
- 옆 버튼으로 끄면 다음엔 평소처럼 잠금 화면이 나와요.
- 처음 켜면 시계와 분위기부터 고르고 바로 시작해요.

■ 시계 28가지
- 디지털, 플립, 아날로그, 문자 시계(한국어·영어), 전광판, 액정, 입체 시계 등.
- 새 시계 4종: 달력·날씨·시계를 한 장에 담은 모듈, 숫자가 은은하게 흐려지는 시계, 큰 숫자 아날로그, 내 사진 위의 유리 시계.
- 고른 시계들을 위아래로 넘겨 가며 봐요. 시계를 길게 누르면 색·글꼴·크기를 바꾸는 꾸미기가 열려요.

■ 카드로 만드는 내 화면
- 날씨, 오늘 일정, 달력, D-day, 집중 타이머, 미디어, 수면 소리, 알림, 알람, 배터리, 추억(N년 전 오늘), 앱 바로가기.
- 달력은 오늘 날짜를 크게 보여 주는 모양으로 바꿀 수 있어요.
- 페이지마다 카드를 골라 놓고 옆으로 넘겨요. 한 칸에 카드를 겹쳐 두고 위아래로 넘길 수도 있어요.

■ 밤에는 편하게
- 방이 어두워지면 화면도 저절로 어두운 밤 화면으로 바뀌어요.
- 빗소리·파도·장작불·백색소음 수면 소리, 꺼지는 시간 설정.

■ 알림과 알람
- 새 알림을 화면 위쪽에 잠깐 보여 주고, 밀어서 지울 수 있어요.
- 알람이 울리면 큰 시계와 끄기·다시 알림 버튼을 보여 줘요.

■ 테마
- 기본·종이·라디오·무드등·하늘·네온·터미널 7가지 테마, 배경·카드·글자를 직접 꾸미는 내 테마.
- 색·글꼴·크기 바꾸기, 내 테마, 새 페이지 추가는 광고 하나를 보면 30분 동안 열려요. 시계와 테마 고르기는 늘 무료예요.

■ 폴드도, 플립도
- 갤럭시 폴드·플립의 바깥 화면에 맞춰 그려요. 폴드를 펼치면 안쪽 화면을 무드등으로 쓸 수도 있어요.

■ 개인정보
- 계정이 없어요. 알림·일정·사진·앱 사용 기록은 폰 안에서만 읽고 밖으로 보내지 않아요.
- 날씨를 위해 고른 도시의 위도·경도만 Open-Meteo에 보내요 (기기 위치 아님).

Android 14 이상에서 동작해요.

## 분류 · 연락처

- 앱 카테고리: **도구** (Tools). 태그는 시계·위젯 쪽에서 3~5개.
- 이메일: 위자드 `DEV_EMAIL` (스토어에 공개). 웹사이트·전화: 비움.
- 개인정보처리방침 URL: `https://dot-connects.github.io/dot-lab/works/2026-11-09-standby/page/privacy.html`

---

# English (en-US) — 번역 등록정보 (Play Console → 스토어 등록정보 → 번역 관리 → 영어(미국))

2026-12-06 초안. 이름·문구는 앱 안 영어 문자열(`res/values/strings_*.xml`)과 같은 말을 쓴다 (테마 Default·Paper·Radio·
Mood light·Sky·Neon·Terminal, 카드 Countdown·Focus timer·Memories 등). 2026-12-09 Play 에 넣음: 영어(미국)를 **기본 언어**로(한국어는 번역), 아이콘 + 영어 대표 이미지 +
영어 샷 8장(`mockups/promo-2026-12/v3/store_en.py`, 앱 화면은 `-Pshot.locale=en` 렌더) → 검토 제출.
2026-12-26: 앱 0.8.4 화면으로 두 언어 그림을 다시 뽑음(날짜 "9일 (월)", 3번 그림 카드 이름 잘림 수정). 올릴 파일 = `mockups/promo-2026-12/v3/ko/`, `v3/en/`. Play 에는 아직 안 넣음.

## App name (30)

Stand Screen - Charging Clock

## Short description (80)

Charge your phone and it turns into a desk clock. 28 clocks, weather, photos.

## Full description (4000)

Put your phone on the charger and it becomes a big desk clock — on your desk, by your bed, in the kitchen. Just stand it up.

■ Starts by itself when charging
- Plug in, the screen goes off, and Stand Screen comes on. You can limit it to wireless charging or to landscape.
- Turn it off with the side button and next time you get your usual lock screen.
- On first launch, pick a clock and a look, and you're done.

■ 28 clocks
- Digital, flip, analog, word clock (English or Korean), LED board, LCD, 3D and more.
- A module with calendar, weather and clock on one card, a softly fading clock, big-number analog, a glass clock over your own photo.
- Swipe up and down through the clocks you picked. Long-press a clock to open its color, font and size settings.

■ Your screen, made of cards
- Weather, today's events, calendar, countdown, focus timer, media, sleep sounds, notifications, alarm, battery, memories (this day N years ago), app shortcuts.
- The calendar can show today's date big.
- Set cards on each page and swipe sideways between pages. Stack cards in one slot and swipe up and down through them.

■ Easy at night
- When the room gets dark, the screen switches to a dim night screen by itself.
- Rain, waves, fireplace and white-noise sleep sounds, with a sleep timer.

■ Notifications and alarms
- New notifications show briefly at the top; swipe to dismiss.
- When an alarm rings you get a big clock with Stop and Snooze.

■ Themes
- Seven themes — Default, Paper, Radio, Mood light, Sky, Neon, Terminal — plus your own theme with your background, cards and text.
- Changing colors, fonts and sizes, making your own theme and adding pages open for 30 minutes when you watch one ad. Picking clocks and themes is always free.

■ Fold and Flip
- Drawn for the cover screens of Galaxy Fold and Flip. Unfold a Fold and the inner screen can be a mood light.

■ Privacy
- No account. Notifications, events, photos and app usage are read on the phone only and never sent out.
- For weather, only the latitude and longitude of the city you chose go to Open-Meteo (not your device location). City search sends only the name you type.

Works on Android 14 and later.
