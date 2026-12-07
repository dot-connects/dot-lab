# 어디댔어 — 차 그림 + 위치 남기기 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 차마다 고른 투톤 차 그림(18모양 × 4색 = 72장)이 시작 화면·차 고르기·홈 카드·위젯(높이 2칸 이상)·지도에 나오고, 저장 순간 GPS 오차가 15m 이내면 위치를 남길지 묻고, 남긴 위치를 가족과 나눠 지도(내 위치·거리 포함)로 보여 준다.

**Architecture:** 차 그림은 APK 안 webp 72장(같은 캔버스로 크기 정규화). 차가 어떤 그림인지는 기존 `Car.color: Int` 칸에 0 이상 정수 `look id`(모양×16+색)로 담아 서버 변경 없이 동기화한다(옛 ARGB 색 = 음수 → 기본 그림). 위치는 `Park.geo`(lat, lng, acc) 로 Worker `cleanPark` 화이트리스트에 추가해 parks3 json 에 그대로 실어 보낸다(스키마 마이그레이션 없음). 지도는 osmdroid(OSM 타일, 키 없음).

**Tech Stack:** Kotlin, Jetpack Compose, RemoteViews 위젯(Faces/WidgetRenderer), android.location.LocationManager(Play 서비스 없음), osmdroid 6.1.x, Cloudflare Worker(JS, `worker/src/core.js`), Roborazzi 스크린샷 테스트.

**Spec:** 시안 v11 https://claude.ai/artifact/WMPVaxSxExokx3Z24PCz6a (`mockups/v11-car-toys/`), 시안 v10(위치 흐름·위젯) https://claude.ai/artifact/JX21o8SSuckVk8YRXs6Pji, `PRODUCT.md`, 이 대화의 운영자 결정(아래).

## 운영자 결정 (2026-12-06)

- 차 그림: v11 투톤 모형 스타일, 모양 18 × 색 4. 모양에 이름 없음. 고르기 = 모양 좌우로 넘기기(끝없이) + 색 동그라미 + 주사위(모양+색 무작위). 72장 크기를 모두 맞춘다.
- "전체 차" 갤러리는 시안 전용, 앱에 넣지 않는다.
- 시작 화면: 고급 차 줄이 왼쪽으로 계속 흐르고, 손으로 끌면 빨라지고 반대로 밀면 그 방향으로 흐른다.
- 위젯: 높이 2칸 이상이면 차 그림, 1칸은 지금처럼 글자만.
- 위치: 저장 순간 한 번 재서 오차 ≤ 15m 일 때만 "위치도 남길까요? (오차 약 Nm)" — 말의 뜻(지상/1층)이 아니라 폰이 주는 정확도로 판단. 안 누르면 버림.
- 위치는 **가족에게도 공유**. 지도는 **앱 안 지도** + 내 차 그림 핀 + 오차 원 + **지금 내 위치 + 차까지 거리** + [카카오맵 길찾기][네이버지도].

## Global Constraints

- minSdk 33, targetSdk 36 유지. 새 권한: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` (포그라운드만, 백그라운드 위치 없음).
- 앱 문구는 해요체, "AI" 단어 금지(PRODUCT.md).
- 상표: 실제 차 모델 이름·로고·그릴을 쓰지 않는다(Jeep 7칸·롤스로이스 그릴은 v11에서 이미 교체).
- APK 30 MiB 전달 한도 안(차 그림 72장 webp ≈ 2 MB 목표).
- `dot-lab` repo 는 dot-dev 세션(스탠드 스크린)과 같이 쓴다 → **git worktree** 에서 작업, 같은 파일 동시 편집 금지. Gradle 은 `docs/procedures/heavy-jobs.md` 빌드 칸을 잡고 `--max-workers=2`.
- Worker 는 앱보다 먼저 배포(운영자, `wrangler deploy`). 옛 앱은 `geo` 를 무시해도 안전해야 한다.

## ⚠ 출시 전 확인 (코드와 별개, 운영자 결정 필요)

- 위치정보법: 사용자가 누른 차 좌표를 서버로 받아 가족에게 보여 주는 게 **위치기반서비스사업 신고** 대상인지 확인한다(Task 9). 신고 대상이면 신고 전까지 출시판에서는 `geo` 공유를 끄고(내 폰에만) 낸다 — 스위치 하나로(`BuildConfig.GEO_SHARE`).
- 처리방침·Play 데이터 안전 양식에 "위치(대략·정확), 사용자가 남길 때만, 그룹과 공유" 추가.

---

## File Structure

| 파일 | 책임 |
|---|---|
| `mockups/v11-car-toys/tools/export_looks.py` (신규) | 72장 → 같은 캔버스(640×400, 바닥선 맞춤)로 정규화해 `app/src/main/res/drawable-nodpi/car_<shape>_<paint>.webp` 로 내보냄 |
| `core/Look.kt` (신규) | `Look(shape, paint)`, `Look.id`/`fromColor(Int)`, 모양·색 목록, `random()`, 그림 리소스 이름 |
| `ui/CarPicker.kt` (신규) | 모양 끝없는 슬라이더 + 색 동그라미 + 주사위 Composable |
| `ui/Parade.kt` (신규) | 시작 화면 흐르는 차 줄(드래그·플링·방향 전환) |
| `ui/Onboarding.kt`, `ui/CarScreens.kt` (수정) | Step1 에 Parade, StepCar·CarEditScreen 에 CarPicker |
| `ui/Home.kt` (수정) | HomeCard 오른쪽 차 그림, 위치 있으면 [지도 · Nm] 알약 |
| `widget/WidgetRenderer.kt`, `widget/Faces.kt` (수정) | 높이 ≥ 2칸이면 차 그림, 위치 있으면 핀 표시 |
| `core/Car.kt`, `data/Prefs.kt` (수정) | `Park.geo: Geo?` + 직렬화 |
| `car/GeoProbe.kt` (신규) | 한 번 위치 재기(5초 제한), 정확도 판정 `shouldOffer(acc)` |
| `ui/ListenModel.kt`, `ui/ListenSheet.kt` (수정) | 저장 직후 GeoProbe → 15m 이하면 "위치도 남길까요?" 줄, [남기기] 시 park 갱신·동기화 |
| `ui/MapActivity.kt` (신규) | osmdroid 지도: 차 핀(그림)·오차 원·내 위치·거리·외부 지도 버튼 |
| `worker/src/core.js` (수정) + `worker/test/` | `cleanPark` 가 `geo` 통과(범위 검사) |
| `privacy.html`, `store/listing.md` (수정) | 위치 문구 |

---

### Task 1: 차 그림 72장 크기 맞춰 내보내기

**Files:** Create `mockups/v11-car-toys/tools/export_looks.py`; Output `app-v2/app/src/main/res/drawable-nodpi/car_*.webp`

**Interfaces:** Produces 리소스 이름 `car_<shape>_<paint>` (shape ∈ Look.SHAPES, paint ∈ Look.PAINTS), 모두 640×400, 투명 배경, 바퀴 바닥이 y=372 에 정렬.

- [ ] **Step 1:** 스크립트 작성 — 각 원본 png 에서 배경 제거(v11 `prep.py` 와 같은 가장자리 연결 + 임계 7), bbox 자르기, 캔버스 640×400 안 여백 6%로 `scale = min(W_avail/w, H_avail/h)`, 가로 가운데·바닥 정렬, webp q=88.

```python
CANVAS, BASE, PAD = (640, 400), 372, 0.06
def place(img):
    w, h = img.size
    s = min(CANVAS[0]*(1-2*PAD)/w, (BASE-CANVAS[1]*PAD)/h)
    img = img.resize((round(w*s), round(h*s)), Image.LANCZOS)
    out = Image.new("RGBA", CANVAS, (0,0,0,0))
    out.alpha_composite(img, ((CANVAS[0]-img.width)//2, BASE-img.height))
    return out
```

- [ ] **Step 2:** 실행 후 72장 접촉 시트를 만들어 눈으로 확인 — 같은 모양 4색 크기 동일, 흰 컨버터블 포함. 오토바이·스쿠터는 높이 제한으로 작게 나오는 게 정상.
- [ ] **Step 3:** 총 용량 확인(`du -ch`), 3 MB 넘으면 q 낮춤.
- [ ] **Step 4:** Commit `feat(wherepark): 72 normalised car looks`

### Task 2: Look 모델 + Car.color 호환 (TDD)

**Files:** Create `core/Look.kt`; Test `test/.../LookTest.kt`

**Interfaces:** Produces
```kotlin
data class Look(val shape: Int, val paint: Int) {
    val id: Int get() = shape * 16 + paint          // >= 0
    val res: String get() = "car_${SHAPES[shape]}_${PAINTS_OF[shape][paint]}"
    companion object {
        val SHAPES: List<String>                    // 18, v11 ORDER
        val PAINTS_OF: List<List<String>>           // 모양별 4색
        val DEFAULT = Look(SHAPES.indexOf("sedan"), 0)
        fun fromColor(color: Int): Look             // 음수(옛 ARGB)나 범위 밖 → DEFAULT
        fun random(rnd: kotlin.random.Random, notId: Int? = null): Look
    }
}
```
- [ ] **Step 1: 실패 테스트** — `fromColor(Look(3,2).id) == Look(3,2)`; `fromColor(0xFFF4F1EA.toInt()) == DEFAULT`; `fromColor(18*16) == DEFAULT`; `fromColor(Look(0,7).id)`(색 범위 밖) `== DEFAULT`; `random(Random(1), notId = x).id != x` 100회.
- [ ] **Step 2:** `./gradlew :app:testDebugUnitTest --tests '*LookTest*'` → FAIL
- [ ] **Step 3:** 구현. 모든 `res` 이름이 Task 1 리소스에 실제 있는지 확인하는 테스트 하나(리소스 id ≠ 0, Robolectric 없이 `R.drawable::class.java.getField(res)`).
- [ ] **Step 4:** PASS 확인 → Commit `feat(wherepark): Look id stored in Car.color`

### Task 3: 차 고르기 (CarPicker) + 온보딩·차 추가에 붙이기

**Files:** Create `ui/CarPicker.kt`; Modify `ui/Onboarding.kt:114-137`(StepCar), `ui/CarScreens.kt:166`(CarEditScreen), `MainActivity.kt:346-376`(새 차 기본값·저장 시 `color = look.id`)

**Interfaces:** Consumes `Look`. Produces `@Composable fun CarPicker(look: Look, onChange: (Look) -> Unit, modifier: Modifier = Modifier)`.

- [ ] **Step 1:** CarPicker — `HorizontalPager(pageCount = Int.MAX_VALUE, initialPage = MAX/2 - (MAX/2 % 18) + look.shape)` 로 끝없이; 페이지 = `page % 18`. 그림은 현재 모양의 선택 색. 아래 왼쪽 색 동그라미 4개(위 44% 지붕색·아래 차체색, Look 색 표에서), 오른쪽 56dp 주사위(차콜 둥근 사각, 흰 주사위 아이콘 `Icons.kt` 에 추가). 주사위 = `Look.random` 후 pager `animateScrollToPage`. ‹ › 화살표 32dp. 쪽 수 점 표시 없음.
- [ ] **Step 2:** StepCar 맨 위 `Head` 아래에 CarPicker, CarEditScreen 맨 위(내 차일 때만)에 CarPicker. 남의 차는 그림만 보임.
- [ ] **Step 3:** 새 차 기본 look = `Look.random`(내 다른 차와 다른 id). 기존 `Wp.CAR_COLORS` 기본값 경로 제거.
- [ ] **Step 4:** Roborazzi 스크린샷 테스트 `CarPickerShotTest`(기본·주사위 후 2장) 기록 → 눈으로 v11 과 비교.
- [ ] **Step 5:** Commit `feat(wherepark): car picker (endless shapes, paints, dice)`

### Task 4: 시작 화면 흐르는 차 줄 (Parade)

**Files:** Create `ui/Parade.kt`; Modify `ui/Onboarding.kt:100-111`(Step1 의 `Brand` 자리)

**Interfaces:** `@Composable fun Parade(looks: List<Look>, modifier: Modifier = Modifier)`

- [ ] **Step 1:** `withFrameNanos` 루프: `x += v*dt`, 손 안 댈 때 `v → dir*CRUISE(34dp/s)` 로 지수 수렴(1.6/s), `pointerInput` 의 `detectHorizontalDragGestures` 로 x 직접 이동 + `VelocityTracker` → 놓으면 `v = clamp(vel, ±1600dp/s)`, `|v|>20` 이면 `dir = sign(v)`. 줄 = looks 2번 반복, x 를 한 벌 폭으로 감싸기. 양 끝 12% 페이드(`drawWithContent` + `BlendMode.DstIn` 그라데이션). 시스템 애니메이션 꺼짐(`Settings.Global.ANIMATOR_DURATION_SCALE == 0`)이면 멈춤.
- [ ] **Step 2:** looks = luxury-ink, supercar-orange, offroad-cream, sports-grey, coupesuv-sage, ev-white, convertible-butter. 높이 66dp.
- [ ] **Step 3:** 실기기에서 끌기·플링·반대 방향 확인(스크린샷으로는 못 봄 — 운영자 폰 확인 항목에 올림).
- [ ] **Step 4:** Commit `feat(wherepark): drag-able car parade on the start screen`

### Task 5: 홈 카드 · 위젯에 차 그림

**Files:** Modify `ui/Home.kt:212`(HomeCard), `widget/WidgetRenderer.kt`, `widget/Faces.kt`; Test 기존 `widget/` 스크린샷 테스트 갱신

**Interfaces:** Consumes `Look.fromColor(car.color).res`.

- [ ] **Step 1:** HomeCard 오른쪽 위에 그림(가로 124dp, 높이 84dp, `ContentScale.Fit`), 층 글자와 겹치지 않게 텍스트 영역 오른쪽 여백 확보.
- [ ] **Step 2:** 위젯: `WidgetRenderer` 가 셀 높이 ≥ 2 일 때 차 비트맵을 오른쪽 아래(폭 54%, 높이 ≤ 62%)에 그림. 1칸은 변화 없음. 비트맵은 `BitmapFactory` 로 해당 크기로 다운샘플해 RemoteViews 크기 한도 안.
- [ ] **Step 3:** 위젯 크기별 스크린샷(1x1~5x2) 재기록 후 눈으로 확인 — 글자 가독성(투명 배경) 유지.
- [ ] **Step 4:** Commit `feat(wherepark): car looks on home cards and 2-row widgets`

### Task 6: Park.geo 모델 + Worker 통과 (TDD)

**Files:** Modify `core/Car.kt`(Park), `data/Prefs.kt`(Wire), `data/Merge.kt` 필요 시; `worker/src/core.js:cleanPark`; Test `test/.../data/WireGeoTest.kt`, `worker/test/geo.test.js`

**Interfaces:** Produces `data class Geo(val lat: Double, val lng: Double, val acc: Float)`; `Park.geo: Geo? = null`.

- [ ] **Step 1: 실패 테스트(Kotlin)** — Park(geo=Geo(37.51,127.12,8f)) → JSON → Park 왕복 동일; geo 없는 옛 JSON 읽으면 null.
- [ ] **Step 2: 실패 테스트(Worker)** — `cleanPark` 가 `geo:{lat:37.5,lng:127.1,acc:8}` 를 남김; lat ∉ [-90,90], lng ∉ [-180,180], acc ∉ (0,100], 숫자 아님 → `geo` 만 빼고 park 는 통과(거절하지 않음); geo 없는 park 는 지금과 동일.
- [ ] **Step 3:** 구현 — core.js `cleanPark` 끝에 `if (validGeo(p.geo)) out.geo = {lat, lng, acc}` (소수 6자리 반올림).
- [ ] **Step 4:** `npm test`(worker) + Kotlin 단위 테스트 PASS.
- [ ] **Step 5:** Commit `feat(wherepark): optional park geo through the worker`. **배포는 운영자**(`! cd .../worker && npx wrangler@4 deploy`), 앱 배포 전에.

### Task 7: 저장 순간 위치 재기 + "위치도 남길까요?"

**Files:** Create `car/GeoProbe.kt`; Modify `ui/ListenModel.kt:263-290`(save/commit), `ui/ListenSheet.kt`, `AndroidManifest.xml`(권한), `ui/Onboarding.kt`(권한 안내 한 줄); Test `test/.../car/GeoProbeTest.kt`

**Interfaces:** Produces
```kotlin
object GeoProbe {
    const val MAX_ACC_M = 15f
    fun shouldOffer(acc: Float?, ageMs: Long): Boolean = acc != null && acc <= MAX_ACC_M && ageMs <= 30_000
    suspend fun once(ctx: Context, timeoutMs: Long = 5_000): Location?   // 권한 없으면 null
}
```
- [ ] **Step 1: 실패 테스트** — `shouldOffer(8f, 1000)`=true, `(15f,0)`=true, `(15.1f,0)`=false, `(null,0)`=false, `(5f, 60_000)`=false.
- [ ] **Step 2:** 구현 — `LocationManager.getCurrentLocation(GPS_PROVIDER)`(없으면 FUSED/NETWORK) + `withTimeoutOrNull`. 위치 권한 없으면 아무것도 안 함(묻지 않음).
- [ ] **Step 3:** ListenModel: 저장 직후 백그라운드로 `once()` → `shouldOffer` 면 시트에 줄 표시 "위치가 잘 잡혀요 · 오차 약 {acc}m · 지도로도 남길까요? [남기기]". [남기기] → `park.copy(geo=…)` 로 ParkStore.save + 동기화. 안 누르고 시트가 닫히면 좌표는 버림. 되돌리기 창(8초)과 독립.
- [ ] **Step 4:** 권한: 온보딩 3단계(StepCar) 아래 "지상에 대면 지도로도 남길 수 있어요 [허용]" 줄 → `ACCESS_FINE_LOCATION` 요청. 거절해도 다른 흐름 그대로. 설정 화면에 같은 줄.
- [ ] **Step 5:** 단위 테스트 PASS, 에뮬레이터에서 가짜 위치(acc 8m / 40m)로 시트 표시·미표시 확인.
- [ ] **Step 6:** Commit `feat(wherepark): offer to keep the spot on a map when GPS is good`

### Task 8: 지도 화면 + 카드·위젯 진입

**Files:** Create `ui/MapActivity.kt`; Modify `build.gradle.kts`(`implementation("org.osmdroid:osmdroid-android:6.1.20")`), `AndroidManifest.xml`, `ui/Home.kt`(알약), `widget/WidgetRenderer.kt`(핀 + 위젯 탭 → 지도), `ui/CarScreens.kt`(차 상세 지도 줄)

**Interfaces:** `MapActivity.intent(ctx, carId: String): Intent`

- [ ] **Step 1:** osmdroid `MapView`(사용자 에이전트 = 앱 패키지, 타일 캐시 앱 내부): 차 마커 = 흰 둥근 말풍선 안 차 그림, 오차 원(주황 16% 채움), 줌 18 로 차 중심.
- [ ] **Step 2:** 지도 화면에서만 내 위치를 켬(`MyLocationNewOverlay`, 포그라운드) → 아래 카드에 "차까지 약 {d}m"(`Location.distanceBetween`, 1km 넘으면 "1.2km"). 권한 없으면 거리 줄 숨김.
- [ ] **Step 3:** 아래 카드: 차 이름·누가·언제, 층(큰 글자), 메모, "위치 오차 약 Nm · 주차 칸은 메모와 사진을 봐 주세요", [카카오맵 길찾기](`kakaomap://route?ep=lat,lng&by=FOOT`, 앱 없으면 웹 `https://map.kakao.com/link/to/…`) [네이버지도](`nmap://route/walk?dlat=…&dlng=…&appname=kr.dot.wherepark`). 지도 출처 "© OpenStreetMap" 표시.
- [ ] **Step 4:** 진입: HomeCard 알약 [지도 · Nm](geo 있을 때만), 위젯은 geo 있으면 층 옆 핀 + 위젯 탭 → 지도, 차 상세에 지도 줄.
- [ ] **Step 5:** APK 크기 증가 확인(목표 +1.5MB 이하), 에뮬레이터 실행 확인.
- [ ] **Step 6:** Commit `feat(wherepark): in-app map with my location and distance`

### Task 9: 출시 준비 — 위치정보법 확인 · 문구 · 버전

**Files:** `privacy.html`, `store/listing.md`, `app-v2/app/build.gradle.kts`(1.2.0, vc12), `RELEASE.md`; 조사 메모 `docs/research/2026-12-xx-location-law.md`

- [ ] **Step 1:** 위치정보법 확인(`research` 스킬, 1차 출처: 법제처 위치정보법·방통위 안내): 차 좌표를 사용자가 눌러 그룹에 공유하는 것이 개인위치정보 처리/위치기반서비스사업 신고 대상인지. 결과를 운영자에게 보고하고 결정 받기(신고 / geo 공유 끄고 출시).
- [ ] **Step 2:** 처리방침: 위치(정확·대략), 남기기를 눌렀을 때만, 그룹 공유, 지우기 방법. listing.md "위치 권한을 쓰지 않아요" → "위치는 남기기를 눌렀을 때만 저장돼요". 데이터 안전 양식 변경 항목을 RELEASE.md 에 적음(입력은 운영자).
- [ ] **Step 3:** 1.2.0(vc12), 전체 단위·스크린샷 테스트, `/done` 독립 리뷰 1회(위치·권한·Worker = 중요 변경).
- [ ] **Step 4:** Commit + push, APK 운영자 전달.

---

## 운영자 확인 (코드로 못 봄)

1. 시작 화면 차 줄 손맛(끌기·플링·방향 전환).
2. 실외 주차장에서 위치 묻기가 뜨는지, 지하에서 안 뜨는지(실제 GPS).
3. 두 폰: 한 폰이 남긴 위치가 가족 폰 지도에 뜨는지.
4. 위젯 2칸 이상에서 차 그림이 배경화면 위에서 잘 보이는지.
