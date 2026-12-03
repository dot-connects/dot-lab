"""The proposal's first 6 pages per theme on the same sample trip, + the closing page (fin).
Assumed notes from the traveller (the words only use these and what the photos/time/place show):
  12일: 두 시 도착, 짐 맡기고 골목. 사람 없음 / 야시장 꼬치 5개 만원, 세 번 사 먹음, 서서 먹음 / 숙소까지 걸어서 20분
  13일: 풀밭 지나 능선까지 걸음, 해 질 때까지 바위에 앉아 있었음    14일: 배 타고 모래섬"""
from before import T, P1, P2, pg

def crop(page, *c): page["crop"] = list(c); return page

FRONT = dict(line="6월, 둘이서 사흘", sub="구시가에서 하루, 산에서 하루, 섬에서 반나절")
GL = dict(hd="차례", facts="사흘 · 사진 스물네 장 · 영상 둘",
          d1="첫째 날", p1="구시가 · 야시장 · 숙소 가는 길", g1="04–09",
          d2="둘째 날", p2="언덕길 · 풀밭 · 전망 바위 · 능선", g2="10–19",
          d3="셋째 날", p3="모래섬", g3="20–24")
GIDS = "s03 s04 s05 s08 s09 s06 s10 s02 s01"
front = lambda t: crop(pg(f"{t}/front", "s01", **FRONT), "63% 50%")
glance = lambda t, **over: pg(f"{t}/glance", GIDS, **{**GL, **over})
fin = lambda t: pg(f"{t}/fin", "s10", title=T, k1="언제", v1="2026년 6월 12일 – 14일", k2="누구와", v2="둘이서", k3="다닌 곳",
                   v3="구시가, 야시장, 언덕길, 풀밭, 전망 바위, 능선, 모래섬", k4="남긴 것", v4="사진 스물네 장, 영상 둘", k5="걸은 길", v5="사흘 동안 약 31 km", end="끝")

AFTER = {
 "photo": [
  pg("photo/c1", "s07", title=T, period=P2),
  crop(pg("photo/full", "s01"), "63% 50%"),
  glance("photo", p1="6월 12일 금 · 구시가, 야시장", p2="6월 13일 토 · 풀밭, 능선", p3="6월 14일 일 · 모래섬", g1="04", g2="10", g3="20"),
  pg("photo/op", "s03", day="첫째 날 · 구시가, 6월 12일"),
  pg("photo/two", "s05 s04"),
  pg("photo/n1", "s08"),
 ],
 "b": [
  pg("b/c-bleed", "s07", title=T, period=P1),
  front("b"),
  glance("b"),
  pg("b/op-line", "s03 s04 s05 s08", dayline="첫째 날", day="6월 12일 금요일 · 구시가",
     t0="14:10", n0="구시가 골목", m0="짐 맡기고 골목부터 걸었다",
     t1="18:20", n1="야시장", m1="저녁. 꼬치 다섯 개에 만 원",
     t2="19:40", n2="저녁 거리", m2="밥 먹고 한 바퀴",
     t3="22:30", n3="숙소 가는 길", m3="걸어서 이십 분"),
  pg("b/e-wide", "s04", no="02", place="야시장", meta="6월 12일 금 · 저녁", memo="꼬치는 뭘 골라도 다섯 개에 만 원. 세 번 사 먹었다."),
  pg("b/e-tall", "s08", no="04", place="숙소 가는 길", meta="6월 12일 금 · 밤", memo="숙소까지 걸어서 이십 분. 가로등이 계속 있어서 걸을 만했다."),
 ],
 "mag": [
  pg("mag/c-mast", "s07", mast="TRAVEL", period="2026. 6. 12 – 14", title=T, lines="구시가에서 하루\n산에서 하루\n섬에서 반나절"),
  front("mag"),
  glance("mag", hd="Contents"),
  pg("mag/op-bleed", "s03", kicker="첫째 날", title="구시가", deck="두 시에 도착해서 밤 열 시까지 걸었다.", credit="6월 12일 금요일 · 구시가, 야시장"),
  pg("mag/detail", "s05 s04", cap="야시장 가는 길", body="저녁은 야시장에서 먹었다. 꼬치는 뭘 골라도 다섯 개에 만 원. 맛있어서 두 번 더 줄을 섰고, 자리가 없어 좌판 옆에 서서 먹었다."),
  pg("mag/bleed", "s08"),
 ],
 "a": [
  pg("a/c-band", "s07", title=T, period=P1),
  front("a"),
  glance("a"),
  pg("a/op-bleed", "s03", dayline="첫째 날", day="6월 12일 금요일 · 구시가"),
  pg("a/lead3", "s05 s04 s08", cap="저녁은 야시장에서. 꼬치 다섯 개에 만 원"),
  pg("a/op-title", "s06", dayline="둘째 날", day="6월 13일 토요일 · 풀밭 지나 능선까지"),
 ],
 "album": [
  pg("album/cover-board", "s07", title=T, period=P2, memo="둘이서, 버스 타고"),
  crop(pg("album/big", "s01", memo="산 이틀, 바다 반나절"), "63% 50%"),
  glance("album"),
  pg("album/day-road", "s03 s04", dayline="첫째 날 · 구시가", stamp="'26 6 12", memo="두 시 도착. 저녁은 야시장"),
  pg("album/pano", "s05 s08", memo="숙소까지 걸어서 이십 분"),
  pg("album/day-road", "s06 s09", dayline="둘째 날 · 산", stamp="'26 6 13", memo="풀밭 지나 능선까지 걸음"),
 ],
 "diary": [
  pg("diary/c-window", "s07", title=T + " 일기", period="2026년 6월 12일부터 사흘"),
  front("diary"),
  glance("diary"),
  pg("diary/op-photo", "s03", date="6월 12일 금요일", place="구시가, 야시장", body="두 시쯤 도착했다. 짐을 맡기고 골목부터 걸었다. 평일이라 그런지 사람이 거의 없었다."),
  pg("diary/photo-text", "s04", body="저녁은 야시장에서 먹었다. 꼬치는 뭘 골라도 다섯 개에 만 원. 어묵이랑 버섯이 맛있어서 두 번 더 줄을 섰다.\n\n자리가 없어서 좌판 옆에 서서 먹었다. 다음엔 현금을 더 가져와야겠다."),
  pg("diary/side", "s08", cap="숙소까지 걸어서 이십 분. 가로등이 계속 있었다"),
 ],
}
FIN = {t: [fin(t)] for t in ("b", "mag", "a", "album", "diary")}
