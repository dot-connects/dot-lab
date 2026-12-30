# 어디댔어 1.0.0 출시 메모

## 데이터 안전 양식 답

| 항목 | 답 |
|---|---|
| 수집·공유 데이터 | 앱 활동(주차 기록: 층·구역·번호·기둥, 누가 언제 주차·운전), 사용자 콘텐츠(말한 문장을 다듬은 메모 80자까지·차 이름·색·번호판(선택)), 사진(선택), 이름(그룹 표시 이름), **기기 또는 기타 ID**(앱이 만든 무작위 기기 번호·FCM 알림 토큰) — 전부 '앱 기능', 수집 필수(그룹 사용 시) (T-0203 11-26 추가) |
| 광고(AdMob, 1.5.0~) | Google 문서가 SDK 가 모은다고 적은 것 전부, **수집 + 공유**, 목적 = 광고·분석·부정 방지: 기기 또는 기타 ID(광고 ID·앱 세트 ID), 대략적인 위치(IP 추정), 앱 상호작용(광고 보기·누르기), 진단. 광고 버튼을 눌러야만 시작되므로 '사용자가 선택' |
| 광고 포함 | 예 (앱 콘텐츠 > 광고) |
| 광고 ID 사용 | 예 — 광고, 부정 방지 (출시 manifest 에 `AD_ID` 권한이 합쳐짐) |
| 정확/대략 위치 | 앱은 수집 안 함 (위치 권한 없음). 대략 위치는 위 광고 줄의 IP 추정만 |
| 음성·오디오 | 수집 안 함. 기기 안 인식기만 쓰고 전송 안 함 |
| 전송 암호화 | 예 (HTTPS) |
| 삭제 요청 | 예. 앱 설정 "내 데이터 지우기"(오프라인이면 거절), 그룹 나가기, 메일 요청 |
| 제3자 공유 | 광고 줄만 Google 과 공유. 주차 기록·사진·이름은 없음 (같은 그룹 구성원에게만 보임. Cloudflare·Firebase 는 처리 위탁) |
| 개인정보처리방침 URL | https://dot-connects.github.io/dot-lab/works/2026-11-02-parking-floor/privacy.html (11-26 갱신, 연락처 포함) |

## 출시 글 (1.6.2, Play Console "새로운 기능")

- 가족 초대 링크로 앱을 깔면 초대 화면이 먼저 열려요
- 설정에서 Play 스토어 평가를 남길 수 있어요

## 출시 글 (1.6.1, Play Console "새로운 기능")

- 신호가 없는 곳에서 저장한 자리를 되돌려도 바로 앞 자리가 그대로 남아요
- [그대로 있어요]를 누르고 바로 출발해도 가족에게 "운전 중"으로 보여요

## 출시 글 (1.6.0, Play Console "새로운 기능")

가족 모두 업데이트해 주세요. 그래야 고친 자리가 알림에도 바로 따라와요.
- 처음 시작이 짧아졌어요
- 자리를 고치거나 되돌리면 가족 폰의 알림도 같이 바뀌어요
- [가져갔어요]를 잘못 눌러도 되돌릴 수 있어요

## 권한

| 권한 | 이유 |
|---|---|
| RECORD_AUDIO | 위젯·앱에서 말로 주차 자리 입력 (기기 안 인식) |
| POST_NOTIFICATIONS | 주차 저장·차 연결 끊김 알림 |
| BLUETOOTH_CONNECT | 차 블루투스 연결 끊김 감지 |
| REQUEST_OBSERVE_COMPANION_DEVICE_PRESENCE | 차 블루투스가 가까이 있는지 백그라운드 감지 |
| INTERNET | 가족과 기록 동기화 |
| RECEIVE_BOOT_COMPLETED | 재부팅 뒤 차 감지·알림 복원 |
| 카메라 | 권한 없이 시스템 카메라 intent로만 사진 촬영 |
| 위치 | 쓰지 않음 |

## Play 출시 남은 일

1. AAB: `./gradlew :app:bundleRelease --max-workers=2` (업로드 키 서명, 키는 `~/.wherepark/`). 그 전에 `gradle.properties` 의
   `wherepark.admob.app`·`wherepark.admob.rewarded` 에 진짜 AdMob id 를 넣는다. 비었거나 Google 시험 id 면 `checkAdIds` 가 빌드를 멈춘다.
   debug·dev 는 늘 시험 id.
   우리 폰에 직접 까는 출시판은 `./gradlew :app:assembleRelease -PsampleAds` (업로드 키 + Google 시험 광고). 이 스위치를 켜면 AAB 는 만들어지지 않는다.
2. Play App Signing 지문을 Play Console에서 확인 -> Worker `ASSETLINKS_SHA256`에 쉼표로 이어 추가(업로드 키 지문 + Play 지문) -> Worker 배포 -> assetlinks 검증.
3. 비공개 테스트: 12명 x 14일, 다른 앱과 공용 테스터 그룹 사용.
4. LBS 간이 신고 판단: `C:\DC\DD\docs\archive\2026-11-03-parking-design\family-legal.md` 결론 참조 (신고 필요 가능성 높음, 사업 시작 1개월 안 간이 신고, 개인위치정보사업 등록은 해당 없음 가능성).
5. 푸시: Firebase 마법사 실행 후 `firebase.properties` 배치 (커밋 안 함).
6. privacy.html Pages 게시 URL을 Play Console에 입력.

## 실기기 확인

1. 위젯 마이크로 말하면 저장된다.
2. 비행기 모드에서도 인식된다.
3. 두 번째 폰이 합류하고 위젯이 갱신된다.
4. 차 블루투스가 끊기면 알림이 온다.
5. 카톡으로 받은 초대 링크가 앱에서 열린다.
6. 퀵 설정 타일, 바로가기, 위젯 고정(pin)이 동작한다.
7. 블루투스 기기 선택 화면에서 차를 고를 수 있다.
8. 기존 "주차층 0.4.1"은 지운다.
