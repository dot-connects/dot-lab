# 리얼뽑기 발열·용량·배터리 검토 (2026-11-28, T-0204 Phase F, 0.7.0 / 700)

측정: release APK `assembleRelease` 변경 전/후, `unzip`/zipfile 항목 크기. 기기 실측(전류·온도)은 이 PC에 기기가 없어 못 했다 — 아래 "효과"의 기기 쪽 수치는 코드에서 센 호출 횟수다.

## 고친 것

| 발견 | 고침 | 효과 |
|---|---|---|
| CameraX `RGBA_8888` 분석: 변환(YUV→RGBA, 720p)은 분석기에 넘기기 **전에** 매 프레임 일어난다(camera-core 1.4.0 `ImageAnalysisAbstractAnalyzer.analyzeImage` → `convertYUVToRGB`, javap 확인). 우리 분석기는 250 ms 안의 프레임을 바로 버렸지만 변환은 이미 끝난 뒤 → 초당 ~30회 변환, 4회만 사용 | `FrameSource.onFrame` 이 쓴 프레임을 220 ms 붙잡고 닫는다. 그동안 새 프레임은 변환 없이 대기(`KEEP_ONLY_LATEST` 캐시), 닫으면 가장 새 프레임 하나만 변환 | 변환 ~30/s → ~4/s (코드상). 세그 루프 300 ms 라 프레임 신선도는 그대로 |
| 뽑은 뒤 자랑 카드(`[계속 뽑기]` 누를 때까지 떠 있음)·사람 동의창이 화면을 덮어도 DeepLab 루프가 300/600 ms 로 계속 돎 | `Segmenter.idle` — 카드/동의창이 떠 있는 동안 모델을 안 돌림 | 카드가 떠 있는 동안 모델 호출 0 |
| 펫 오버레이: 화면은 켜졌지만 잠금화면(알림으로 깨어남 등)일 때도 15–20 fps 로 그림. `TYPE_APPLICATION_OVERLAY` 는 잠금화면 위에 안 보임 | 잠금 중엔 숨은 펫처럼 1 s 간격 대기, `USER_PRESENT` 에 바로 재개 | 잠금화면 동안 그리기 0, tick 20/s → 1/s |
| release 에 `shrinkResources` 꺼짐, 라이브러리의 80여 개 언어 문자열 포함 | `isShrinkResources = true`, `resourceConfigurations = ko, en` | `resources.arsc` 813 KB → 89 KB, res/ 531 → 479 KB, 항목 956 → 822, **APK 45.95 MB → 45.16 MB** |

## 확인했고 그대로 둔 것 (이미 괜찮음)

| 항목 | 상태 |
|---|---|
| 세그 루프 | 300 ms, 2 s 아무것도 없으면 600 ms, 박스 검출 격회, 작은 펫 4회에 1번, 얼굴 1 s 캐시, 홈/화면 꺼짐에 정지 (11-13/11-15 검토분) |
| 카메라 해상도 | 1280×720 목표, 분석용 축소 320 px |
| 캐치 화면 프레임 루프 | 한가할 때 ~30 fps, 움직일 때 ~60 fps 상한. Compose 프레임 시계는 ON_STOP 에 멈춤 |
| 펠트 월드 파노라마 | 3980×1000 RGB_565 (8 MB), 카메라 끈 월드에서만 로드. 화면엔 한 바퀴 ≈ 12,000 px 로 확대돼 그려져 축소할 여지 없음 |
| felt_* webp | claw 384×494, button 416×391, cap 344×368, tex 320² — 표시 크기(96–104 dp × ~3.5) 와 비슷. 합계 75 KB |
| 회전 벡터 센서 | `SENSOR_DELAY_GAME`, ON_STOP 에 해제. 스무딩이 이벤트 단위라 주기를 바꾸면 손맛이 바뀜 → 유지 |
| PetService | wake lock 없음, 화면 꺼지면 tick 정지, 잠/한가할 때 5/15 fps, 숨으면 1/s, 앱 사용 이벤트는 ~2회/s 만 읽음 |
| 날씨 WorkManager | 3 h 주기, 네트워크 + 배터리 부족 아님 조건. 프레임 zip 은 Wi-Fi 에서만 |
| 위젯 | 30 분(허용 최소) 갱신, 시간대 표정 때문에 필요 |
| 무한 애니메이션 | `Wobble`(부화 중만), `HatchTile`(부화 중만, 그리기 단계만 다시 그림) |

## 안 한 것 (크다 — 결정 필요)

| 후보 | 측정 | 비고 |
|---|---|---|
| APK 대부분은 압축 안 된 채 저장 (AGP 기본: `.so`·dex·`.tflite` 를 mmap 하려고 무압축) | mediapipe `.so` 14.3 MB → zip 5.6 MB, dex 5.8 → 2.4 MB | `useLegacyPackaging=true` 면 사이드로드 APK ~37 MB 대신 설치 후 용량 증가·설치 시 압축 해제. Play(AAB)는 전송 시 알아서 압축 — AAB 33.6 MB |
| 모델 22 MB (efficientdet 7.3, magic_touch 6.2, efficientnet int8 5.4, deeplab 2.8) | 전부 코드에서 사용 중 | **11-29 0.7.3: efficientnet 첫 실행 다운로드로 뺌 (AAB 33.7 → 29.2 MB, 운영자 '중간안')**. 남은 후보: efficientdet int8 판(~4.4 MB)으로 교체 → −2.9 MB, 정확도 재검증 필요. 누끼 모델은 APK 에 유지 |
| proguard `-keep com.google.mediapipe.** / protobuf.**` 통째 | dex 5.8 MB | 좁히면 줄지만 네이티브 콜백·리플렉션 위험 |
