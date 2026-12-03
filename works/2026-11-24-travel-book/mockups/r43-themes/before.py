"""Today's first 6 pages per theme, on the sample trip (산과 바다, 6월 12–14일, 둘이서).
Layout order follows today's rules (cover -> day 1 opener -> the day in shooting order); words follow today's prompts
(lines adapted from the bundled sample copy in app/lib/book/theme_preview.dart and the real editor output in
mockups/r11/engine/out2/*-japan-*.json)."""
T = "산과 바다"
P1, P2 = "2026년 6월 12일 – 14일", "2026. 6. 12 – 6. 14"
pg = lambda layout, ids="", **text: {"layout": layout, "ids": ids.split() if ids else [], "text": text}

BEFORE = {
 "photo": [
  pg("photo/c1", "s07", title=T, period=P2),
  pg("photo/op", "s03", day="구시가, 6월 12일"),
  pg("photo/two", "s04 s05"),
  pg("photo/n1", "s08"),
  pg("photo/op", "s09", day="언덕길, 6월 13일"),
  pg("photo/low", "s06"),
 ],
 "b": [
  pg("b/c-window", "s07", title=T, period=P1, count="장소 아홉 곳, 사진 스물네 장"),
  pg("b/op-times", "s03", dayline="첫째 날", day="6월 12일 금요일", times="14:10  구시가 골목\n18:20  야시장\n19:40  저녁 거리\n22:30  숙소 가는 길"),
  pg("b/e-wide", "s04", no="01", place="야시장", meta="시장 골목 · 6월 12일 오후 6시 20분", memo="꼬치가 먼저 눈에 들어왔다. 연기 사이로 손이 바쁘게 움직였다."),
  pg("b/e-drop", "s05", place="저녁 거리", cap="간판 불이 하나씩 켜지고 골목이 길어졌다."),
  pg("b/e-tall", "s08", no="02", place="숙소 가는 길", meta="언덕 아래 · 6월 12일 오후 10시 30분", memo="가로등 아래로 길만 이어졌다. 밤의 불빛이 바닥에 길게 남았다.", cap="주황빛이 나무 사이에 걸렸다."),
  pg("b/op-times", "s09", dayline="둘째 날", day="6월 13일 토요일", times="09:20  언덕길\n10:40  풀밭 언덕\n16:10  전망 바위\n19:30  능선"),
 ],
 "mag": [
  pg("mag/c-mast", "s07", mast="TRAVEL", period="2026 여름\n6. 12 – 6. 14", title=T, lines="구시가의 저녁\n능선에 닿은 빛\n모래섬의 아침"),
  pg("mag/toc", "s03", period=P2, item1="구시가", pg1="04", item2="능선", pg2="10", item3="섬 하나 더", pg3="18"),
  pg("mag/letter", body="왜 이 여행을 떠났는지 묻는다면, 딱히 이유는 없었습니다. 금요일 오후에 도착한 구시가에서 우리는 지도를 접어 두고 걸었습니다. 골목은 생각보다 조용했고, 시장은 생각보다 뜨거웠습니다.\n\n둘째 날 능선에서 본 노을은 사흘 중 가장 오래 기억에 남을 장면이었습니다. 돌아와서 남은 것은 사진 몇 장과, 걷는 동안 나눈 말들입니다. 이 호는 그 사흘의 기록입니다.", sign="6월, 여행에서 돌아와"),
  pg("mag/op-spread", "s08", kicker="Part One — Old Town", title="구시가", deck="해가 지고 나서야 보이는 길이 있습니다. 첫날은 골목에서 시작했습니다.", credit="6월 12일 금요일 — 구시가, 야시장"),
  pg("mag/wide-text", "s04", cap="야시장, 꼬치 좌판 앞에서", body="야시장에 들어서자 연기가 먼저 반겼습니다. 좌판 위에는 꼬치가 종류별로 가지런히 놓여 있었고, 주인은 말없이 숯불을 살폈습니다. 우리는 한참을 고르다 결국 이것저것 다 집었습니다.\n갓 구운 것들은 양념이 필요 없었습니다. 손에 든 꼬치가 식기도 전에 다음 좌판 앞에 서 있었고, 골목 끝까지 그 냄새가 따라왔습니다. 사흘 중 가장 배부른 저녁이었습니다."),
  pg("mag/plate", "s05", cap="저녁의 거리, 간판 불이 먼저 켜진다"),
 ],
 "a": [
  pg("a/c-band", "s07", title=T, period=P1),
  pg("a/op-bleed", "s03", dayline="첫째 날", day="6월 12일 금요일, 구시가로"),
  pg("a/square", "s04", cap="연기 사이로 꼬치가 가지런하다"),
  pg("a/drop", "s05", cap="오후 일곱 시 반, 간판 불이 먼저 켜진다"),
  pg("a/plate", "s08", cap="가로등 아래로 길만 길어진다"),
  pg("a/op-title", "s09", dayline="둘째 날", day="6월 13일 토요일, 언덕으로 가는 길"),
 ],
 "album": [
  pg("album/cover-board", "s07", title=T, period=P2, memo="둘이서, 버스로"),
  pg("album/day-road", "s03 s04", dayline="첫날 · 구시가", stamp="'26 6 12", memo="도착하자마자 시장부터"),
  pg("album/big", "s05", memo="저녁 거리, 불 켜질 때"),
  pg("album/full", "s08"),
  pg("album/day-road", "s09 s06", dayline="둘째 날 · 언덕", stamp="'26 6 13", memo="아침부터 걸음. 풀밭이 끝이 없다"),
  pg("album/offset", "s10 s02", memo="바위에 앉아 해 지는 걸 기다림"),
 ],
 "diary": [
  pg("diary/c-window", "s07", title=T + " 일기", period="2026년 6월 12일부터 사흘"),
  pg("diary/op-photo", "s03", date="6월 12일 금요일", place="구시가, 야시장", body="점심때가 지나 구시가에 도착했다. 돌이 깔린 골목은 조용했고, 벽마다 오후 볕이 비스듬히 걸려 있었다. 우리는 지도를 접고 걸었다."),
  pg("diary/text-photo", "s04", body="해 질 무렵 야시장에 들어갔다. 좌판마다 꼬치가 가지런히 놓여 있었고, 숯불 연기가 골목 끝까지 따라왔다. 무엇을 먹을지 한참 서서 골랐다.\n\n손에 든 것을 다 먹으면 다음 좌판 앞에서 다시 발이 느려졌다. 그 냄새를 맡고 나니 걸음이 먼저 멈췄다."),
  pg("diary/photo-text", "s05", body="시장을 나오니 거리에 간판 불이 하나씩 켜지고 있었다. 차 한 대가 천천히 지나갔고, 앞서 걷던 사람의 셔츠가 불빛에 하얗게 떴다. 우리도 그 뒤를 따라 걸었다."),
  pg("diary/plate", "s08", cap="숙소 가는 길. 가로등만 이어졌다"),
  pg("diary/op-photo", "s09", date="6월 13일 토요일", place="언덕길, 풀밭, 능선", body="아침 일찍 숙소를 나섰다. 길 위로 볕이 낮게 깔려 있었고, 운동화 밑에서 자갈이 바스락거렸다."),
 ],
}
