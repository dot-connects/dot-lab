# R45 글꼴 열 개 · 처음 6쪽 · 쪽 틀 전부 (2026-12-03, 2차)

r44 의견 반영. 시안 `index.html` (`build.py` → `shot.py` → `shot_index.py`), app/ 무변경. 굵기 3단·「여행 한 권」 글꼴 띠·60~70장 쪽 수 규칙은 `../r44-type-layout/PLAN.md` 2~5절 그대로다(아래에서 바뀐 것만).

## 1. 글꼴 10개 (여기서 6개쯤 고르기)
빠짐: 수트(프리텐다드와 비슷), 본명조(마루부리와 비슷). 수트는 앨범 테마의 자체 글꼴로만 남는다.

| # | 글꼴 | 성격 | 굵기 | woff2 | 라이선스 확인한 곳 |
|---|---|---|---|---|---|
| 1 | 프리텐다드 | 기본 고딕 | 가변 | 426 KB | OFL — pretendard repo LICENSE |
| 2 | 마루부리 | 부드러운 명조 | 4 | 681 KB | OFL — hangeul.naver.com/font |
| 3 | 나눔손글씨 펜 | 펜 손글씨 | 1 | 474 KB | OFL — google/fonts ofl/nanumpenscript |
| 4 | 개구 | 또박또박 손글씨 | 3 | 491 KB | OFL — google/fonts ofl/gaegu |
| 5 | 디필레이아 Diphylleia | 가늘고 또렷한 제목 명조 | 1 | 197 KB | OFL — google/fonts ofl/diphylleia |
| 6 | 나눔스퀘어 네오 | 네모 반듯한 고딕 | 5 (4개 사용) | 447 KB | 네이버 나눔 글꼴 라이선스(OFL) — hangeul.naver.com/font. **전용 라이선스 문서는 zip 에 없음** |
| 7 | 라인 시드 LINE Seed KR | 둥글고 기하학적인 고딕 | 3 | 411 KB | OFL — github.com/line/seed OFL.txt, 파일은 seed.line.me |
| 8 | 해바라기 Sunflower | 좁은 포스터풍 제목 | 3 | 160 KB | OFL — google/fonts ofl/sunflower |
| 9 | 오르빗 Orbit | 타자기풍, 고른 획 | 1 | 106 KB | OFL — google/fonts ofl/orbit |
| 10 | 연성 Yeon Sung | 가벼운 붓펜 | 1 | 313 KB | OFL — google/fonts ofl/yeonsung |

- 굵기가 하나인 넷(3·5·9·10)은 굵기 단계가 안 먹는다(줄을 흐리게). 개성 있는 제목용 글꼴은 대부분 굵기가 하나였다.
- 같이 본 것(시안에는 없음): 송명·고운바탕·Gothic A1·IBM Plex·Black Han Sans·Stylish·나눔붓·Dongle. Paperlogy 는 모양은 좋았으나 배포 repo 가 공식인지 확인 못 해 뺐다. Gmarket Sans 는 수정 조항 미확인.
- 테마 기본 글꼴은 이번 시안에서 **지금 그대로**(함렛 포함)다. 본명조가 빠졌으므로 r44 의 "잡지·여백의 책 본문 → 본명조" 안은 없던 일. 일기·잡지·여백의 책 본문을 마루부리로 바꿀지는 아래 질문 2.

## 2. 쪽 틀
- 뺌: 아홉 장 그날 모음 `a/sheet9` `photo/nine` `b/e-sheet9` `mag/index9` `album/day9`. 다듬기에서 사진을 뺄 때 8·7칸 틀이 필요하던 문제도 같이 없어진다.
- 새 틀 25개 = 여백의 책 5, 사진만 4, 기록 카드 4, 잡지 4, 앨범 3, 일기 5. id·칸·글 칸은 `new-layouts.json`(그대로 각 테마 `layouts.json` 에 붙일 수 있는 모양, `when` 문장만 추가), CSS·틀은 `next/`.
- 시안의 "쪽 틀 전부"는 테마의 `layouts.json` 전체 + 새 틀, 지도 쪽 3개(`route*`)만 제외(다닌 길 GPS 로 그리는 쪽).
- 그날 모음이 빠져 한 쪽 최대는 6장. 66장 = 약 30쪽 계산(÷2.4)은 6장 틀(`hero6`·`pocket6`·`sheet6`·기존 `grid6`·`six`·`e-specimen`)을 날마다 한 번쯤 써야 맞는다. 실제 여행으로 확인 필요.

## 3. 알고 있는 것
- 잡지 `op-spread` 제목이 깨알만 하게 찍히는 것은 지금 앱의 버그(r43 에서 보고됨)이고 시안에도 그대로 보인다.
- 여백의 책 `c-band` 의 큰 숫자(연도)가 칸보다 크다는 경고는 지금 디자인 그대로다.
- 카탈로그의 글은 글 칸마다 넣은 견본이라 같은 문장이 반복된다.

## 4. 정해 주실 것
1. 10개 중 어느 6개쯤을 남길까요?
2. 일기·잡지·여백의 책 본문(지금 함렛)을 마루부리로 바꿀까요, 지금대로 둘까요?
