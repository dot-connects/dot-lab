"""r44: what shot.py draws. TYPE = a cover + a page with words per theme (now / proposed pairing / the weight steps);
LAYOUTS = the new multi-photo pages per theme (templates in next/<theme>.html, never in app/)."""
P = lambda layout, ids="", **text: {"layout": layout, "ids": ids.split(), "text": text}

# ---------- a cover and a page with words, per theme ----------
TYPE = {
    "photo": [P("photo/c1", "s07", title="산과 바다", period="2026. 6. 12 – 6. 14"),
              P("photo/op", "s03", day="구시가, 6월 12일")],
    "b": [P("b/c-window", "s07", title="산과 바다", period="2026년 6월 12일 – 14일", count="장소 아홉 곳, 사진 예순네 장"),
          P("b/e-wide", "s04", no="01", place="야시장", meta="시장 골목 · 6월 12일 오후 6시 20분", memo="꼬치는 뭘 골라도 다섯 개에 만 원. 서서 먹고 세 번 더 사 먹었다.")],
    "mag": [P("mag/c-mast", "s07", mast="TRAVEL", period="2026 여름\n6. 12 – 6. 14", title="산과 바다", lines="구시가에서 하루\n산에서 하루\n섬에서 반나절"),
            P("mag/wide-text", "s05", cap="6월 12일 저녁, 구시가",
              body="두 시에 도착해서 밤 열 시까지 걸었습니다. 평일이라 골목에는 사람이 거의 없었고, 가게는 절반쯤 문을 닫았습니다. 지도는 처음 한 번 펴 보고 접었습니다.\n\n해가 지자 야시장 쪽에서 연기가 올라왔습니다. 꼬치는 뭘 골라도 다섯 개에 만 원이었고, 우리는 서서 먹고 세 번을 더 사 먹었습니다. 숙소까지는 걸어서 이십 분이 걸렸습니다.")],
    "a": [P("a/c-plate", "s07", title="산과 바다", period="2026년 6월 12일 – 14일"),
          P("a/plate-text", "s02", cap="둘째 날 · 능선", body="전망 바위까지 올라가는 데 한 시간 사십 분이 걸렸다. 물은 중간에 다 마셨다. 해가 넘어갈 때까지 바위에 앉아 있다가 헤드랜턴을 켜고 내려왔다.")],
    "album": [P("album/cover-board", "s07", title="산과 바다", period="2026. 6. 12 – 6. 14", memo="둘이서, 버스로"),
              P("album/satellite", "s02 s08 s04", memo="능선에서 노을 보고 내려와서 야시장. 꼬치 진짜 맛있었음")],
    "diary": [P("diary/c-window", "s07", title="산과 바다 일기", period="2026년 6월 12일 – 14일"),
              P("diary/op-photo", "s03", date="6월 12일 금요일", place="구시가, 야시장",
                body="두 시에 구시가에 도착했다. 평일이라 그런지 골목에 사람이 거의 없었다. 지도는 한 번 펴 보고 접었다.\n\n저녁은 야시장에서 먹었다. 꼬치 다섯 개에 만 원, 세 번 사 먹었다.")],
}
# the pairing each theme would open with (mods = next/<mod>.css appended to theme.css); None = keep today's
PAIR = {"photo": None, "b": None, "mag": "pmag", "a": "pa", "album": None, "diary": "pdiary"}

# ---------- the new multi-photo pages ----------
LAYOUTS = {
    "a": [
        P("a/hero5", "s01 s06 s09 s03 s10", cap="협재에서 반나절. 물이 차서 발만 담갔다."),
        P("a/step2", "s08 s05", cap="숙소까지 걸어서 이십 분"),
        P("a/tall-side", "s07 s02 s10", cap="전망 바위까지 한 시간 사십 분"),
        P("a/mix4", "s06 s09 s10 s02", cap="올라가는 길에 세 번 쉬었다"),
        P("a/hero6", "s03 s08 s07 s04 s05 s09", cap="구시가에서 하루. 두 시에 도착해서 밤 열 시까지."),
        P("a/sheet9", "s03 s04 s05 s08 s09 s06 s10 s02 s01", cap="둘째 날, 나머지 아홉 장"),
    ],
    "photo": [
        P("photo/op3", "s09 s06 s10", day="능선, 6월 13일"),
        P("photo/mix4", "s02 s07 s10 s06"),
        P("photo/five", "s03 s08 s04 s05 s09"),
        P("photo/hero6", "s07 s06 s10 s09 s02 s01"),
        P("photo/nine", "s03 s04 s05 s08 s09 s06 s10 s02 s01"),
    ],
    "b": [
        P("b/e-five", "s05 s04 s03 s08 s09", no="01", place="구시가", meta="6월 12일 · 오후 2시 – 밤 10시", cap="골목, 야시장, 저녁 거리, 숙소 가는 길"),
        P("b/e-scene", "s07 s02 s10", no="04", place="전망 바위", meta="능선 · 6월 13일 오후 4시 10분", memo="올라가는 데 한 시간 사십 분. 물은 중간에 다 마셨다.", cap="해 질 때까지 바위에 앉아 있었다"),
        P("b/e-list5", "s03 s04 s05 s08 s09", no="02", place="구시가 한 바퀴", meta="6월 12일 · 다섯 곳",
          n0="돌담 골목", t0="14:10 · 평일이라 사람이 없었다", n1="야시장", t1="18:20 · 꼬치 다섯 개에 만 원", n2="저녁 거리", t2="19:40 · 가게 절반은 문을 닫았다",
          n3="숙소 가는 길", t3="22:30 · 걸어서 이십 분", n4="아침 산책", t4="07:50 · 빵집이 여덟 시에 연다"),
        P("b/e-hero6", "s01 s06 s10 s09 s02 s03", place="모래섬", cap="배로 십오 분. 물이 차서 발만 담갔다"),
        P("b/e-sheet9", "s03 s04 s05 s08 s09 s06 s10 s02 s01", no="13", place="둘째 날 나머지", meta="6월 13일 · 아홉 장", cap="언덕길에서 능선까지, 찍은 순서대로"),
    ],
    "mag": [
        P("mag/pinwheel", "s05 s08 s07 s02", cap="6월 12일 – 13일, 구시가와 능선",
          body="두 시에 도착해서 밤 열 시까지 걸었습니다. 평일이라 골목에는 사람이 거의 없었습니다.\n\n이튿날은 능선에 올랐습니다. 전망 바위까지 한 시간 사십 분이 걸렸습니다."),
        P("mag/side-notes", "s07 s02 s10", cap1="전망 바위, 오후 4시", cap2="내려오기 전", deck="올라가는 데 한 시간 사십 분. 해가 넘어갈 때까지 바위에 앉아 있었습니다."),
        P("mag/step2", "s08 s05", cap="숙소 가는 길, 밤 10시 30분. 걸어서 이십 분."),
        P("mag/hero5", "s01 s06 s09 s03 s10", cap="모래섬. 배로 십오 분, 물이 차서 발만 담갔습니다."),
        P("mag/index9", "s03 s04 s05 s08 s09 s06 s10 s02 s01", head="둘째 날의 나머지", cap="언덕길에서 능선까지, 찍은 순서대로 아홉 장"),
    ],
    "album": [
        P("album/five", "s08 s04 s03 s05 s09", memo="구시가 한 바퀴. 꼬치 다섯 개에 만 원, 세 번 사 먹음"),
        P("album/tall-wide", "s07 s02", memo="전망 바위까지 한 시간 사십 분. 물 다 마심"),
        P("album/pocket6", "s01 s06 s09 s10 s02 s05", memo="섬에서 반나절. 물이 차서 발만 담갔다. 돌아오는 배는 네 시"),
        P("album/day9", "s03 s04 s05 s08 s09 s06 s10 s02 s01", dayline="둘째 날 · 나머지", memo="찍어 놓고 못 고른 것들. 그래도 다 좋았음"),
    ],
    "diary": [
        P("diary/margin3", "s04 s05 s08",
          body="저녁은 야시장에서 먹었다. 꼬치는 뭘 골라도 다섯 개에 만 원이라 서서 먹고 세 번을 더 사 먹었다.\n\n가게 절반은 문을 닫았는데 골목은 그게 더 좋았다. 숙소까지 걸어서 이십 분. 돌아와서 바로 잤다."),
        P("diary/hero5", "s02 s09 s06 s10 s07", body="전망 바위까지 한 시간 사십 분이 걸렸다. 물은 중간에 다 마셨다. 해가 넘어갈 때까지 바위에 앉아 있다가 헤드랜턴을 켜고 내려왔다."),
        P("diary/side2", "s08 s05", cap="숙소 가는 길. 걸어서 이십 분이라더니 삼십 분 걸렸다."),
        P("diary/row4", "s03 s09 s06 s10", body="아침 여덟 시에 빵집이 열어서 빵을 사 들고 언덕길로 갔다. 올라가는 동안 세 번 쉬었다.\n\n풀밭 언덕에서 점심을 먹었다. 바람이 세게 불어서 모자를 두 번 놓쳤다."),
        P("diary/sheet6", "s01 s06 s09 s10 s02 s03", w1="그리고", b1="섬에서는 반나절만 있었다. 물이 차서 발만 담갔고, 돌아오는 배는 네 시였다."),
    ],
}
NAMES = {"photo": "사진만", "b": "기록 카드", "mag": "잡지", "a": "여백의 책", "album": "앨범", "diary": "일기"}
