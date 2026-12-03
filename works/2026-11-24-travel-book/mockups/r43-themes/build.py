"""r43: writes specs.json (for shot.py) and index.html. Run: python build.py && python shot.py && python shot_index.py"""
import json, pathlib
from before import BEFORE
from after import AFTER, FIN
H = pathlib.Path(__file__).parent
specs = [{"name": f"{t}-before", "variant": "before", "theme": t, "pages": p} for t, p in BEFORE.items()]
specs += [{"name": f"{t}-after", "variant": "after", "theme": t, "pages": p} for t, p in AFTER.items()]
specs += [{"name": f"{t}-fin", "variant": "after", "theme": t, "pages": p} for t, p in FIN.items()]
(H / "specs.json").write_text(json.dumps(specs, ensure_ascii=False), encoding="utf-8")

THEMES = [
 ("photo", "사진만", ["표지", "날 여는 쪽", "두 장", "밤", "날 여는 쪽", "한 장"], ["표지", "여는 장면", "차례", "날 여는 쪽", "두 장", "밤"],
  "표지 다음이 바로 첫날 도착 사진이고, 한 쪽에 한두 장씩이라 6쪽에 사진이 7장뿐이에요.",
  "2쪽에 이 여행에서 둘째로 좋은 사진을 꽉 차게, 3쪽에 날마다 사진을 작게 모은 차례를 넣었어요. 잠긴 뒤쪽에 뭐가 있는지 여기서 보여요."),
 ("b", "기록 카드", ["표지", "날 여는 쪽", "장소", "이어지는 쪽", "장소", "날 여는 쪽"], ["표지", "여는 장면", "차례", "날 여는 쪽", "장소", "장소"],
  "표지는 제목이 사진보다 크고, 날 여는 쪽은 아래 절반이 시간표 글자뿐이에요. 메모는 「꼬치가 먼저 눈에 들어왔다」 같은 꾸민 말투예요.",
  "표지는 사진을 꽉 채우고, 날 여는 쪽은 들른 곳마다 사진 · 시각 · 한 줄로 바꿨어요. 메모는 값과 한 일만 적어요."),
 ("mag", "잡지", ["표지", "차례", "편집자의 말", "꼭지 여는 쪽", "기사", "한 장"], ["표지", "여는 장면", "차례", "꼭지 여는 쪽", "기사", "한 장"],
  "2~3쪽이 글자뿐인 차례와 편집자의 말이에요(빈 줄 04, 쪽의 절반이 빔). 꼭지 제목 「구시가」는 깨알만 하게 찍혀요(지금 앱의 버그). 꼭지명은 영어, 기사는 존댓말이에요.",
  "차례에 사진을 넣고, 편집자의 말은 미리보기에서 뺐어요. 꼭지 여는 쪽은 사진을 꽉 채우고 한글 제목을 크게. 기사는 짧은 「~다」로 써요."),
 ("a", "여백의 책", ["표지", "날 여는 쪽", "한 장", "한 장", "한 장", "날 여는 쪽"], ["표지", "여는 장면", "차례", "날 여는 쪽", "석 장", "날 여는 쪽"],
  "가로 사진 한 장에 한 줄, 그 아래 종이가 40%쯤 비는 쪽이 이어져요. 캡션은 「간판 불이 먼저 켜진다」 같은 말투예요.",
  "가로 사진은 셋을 한 쪽에 묶고, 날 제목은 덜 굵게 했어요. 캡션은 한 일과 값을 적어요."),
 ("album", "앨범", ["표지", "날 여는 쪽", "한 장", "한 장", "날 여는 쪽", "두 장"], ["표지", "여는 장면", "차례", "날 여는 쪽", "두 장", "날 여는 쪽"],
  "여섯 가운데 가장 따뜻해요. 다만 한 장짜리 대지가 이어지고 여행 전체가 한눈에 안 보여요.",
  "작은 인화로 만든 차례를 넣고, 파노라마와 세로 사진을 한 대지에 묶었어요. 펜 메모는 사실만 적어요."),
 ("diary", "일기", ["표지", "날 여는 쪽", "글 + 사진", "사진 + 글", "한 장", "날 여는 쪽"], ["표지", "여는 장면", "차례", "날 여는 쪽", "사진 + 글", "한 장"],
  "메모가 없어도 글 칸을 채우느라 「벽마다 오후 볕이 비스듬히 걸려 있었다」 같은 문장을 지어내요.",
  "메모에 적힌 일만 짧게 써요. 글이 짧으면 사진이 위로 가는 틀을 골라 빈 곳이 가운데 생기지 않게 해요."),
]
fig = lambda src, cap: f'<figure><img src="img/{src}.jpg" alt="{cap}" loading="lazy" width="900" height="1200"><figcaption>{cap}</figcaption></figure>'
sec = []
for t, name, bl, al, now, new in THEMES:
    before = "".join(fig(f"{t}-before-{i}", f"{i + 1}쪽 · {c}") for i, c in enumerate(bl))
    after = "".join(fig(f"{t}-after-{i}", f"{i + 1}쪽 · {c}") for i, c in enumerate(al))
    if t in FIN: after += fig(f"{t}-fin-0", "마지막 쪽")
    sec.append(f'<section class="band" id="{t}"><h2>{name}</h2><h3>지금</h3><p class="rec">{now}</p><div class="strip">{before}</div>'
               f'<h3 class="new">제안</h3><p class="rec">{new}</p><div class="strip">{after}</div></section>')

COPY = [("간판 불이 먼저 켜진다", "밥 먹고 나오니 어두워졌다"), ("꼬치가 먼저 눈에 들어왔다. 연기 사이로 손이 바쁘게 움직였다.", "꼬치는 뭘 골라도 다섯 개에 만 원. 세 번 사 먹었다."),
        ("가로등 아래로 길만 이어졌다. 밤의 불빛이 바닥에 길게 남았다.", "숙소까지 걸어서 이십 분."), ("해가 지고 나서야 보이는 길이 있습니다.", "두 시에 도착해서 밤 열 시까지 걸었다."),
        ("돌이 깔린 골목은 조용했고, 벽마다 오후 볕이 비스듬히 걸려 있었다.", "평일이라 그런지 사람이 거의 없었다."), ("구시가의 저녁 / 능선에 닿은 빛 / 모래섬의 아침", "구시가에서 하루 / 산에서 하루 / 섬에서 반나절")]
rows = "".join(f"<tr><td>{a}</td><td>{b}</td></tr>" for a, b in COPY)
html = f'''<!doctype html><html lang="ko"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>여행 한 권 테마 다듬기</title>
<style>
:root{{color-scheme:light dark;--bg:light-dark(#f3efe8,#1c1916);--ink:light-dark(#2a2420,#eee8e0);--sub:light-dark(#6b625a,#b3aa9f);--acc:light-dark(#8a5a34,#d9a878);--line:light-dark(#d9d1c5,#3a342e)}}
*{{box-sizing:border-box;min-width:0}}
body{{margin:0;background:var(--bg);color:var(--ink);font:16px/1.6 system-ui,sans-serif;overflow-x:clip;word-break:keep-all}}
.band{{padding:22px max(5vw,16px);max-width:1500px;margin:0 auto}}
h1{{font-size:30px;line-height:1.15;margin:0 0 10px}}
h2{{font-size:24px;margin:0 0 4px;padding-top:14px;border-top:1px solid var(--line)}}
h3{{font-size:15px;margin:16px 0 2px;color:var(--sub)}}
h3.new{{color:var(--acc)}}
.rec{{color:var(--ink);margin:0 0 12px;max-width:62ch}}
ul{{margin:0;padding-left:20px;max-width:66ch}} li{{margin-bottom:6px}}
.strip{{display:flex;gap:12px;overflow-x:auto;scroll-snap-type:x mandatory;padding-bottom:10px}}
figure{{margin:0;flex:0 0 min(80vw,330px);scroll-snap-align:start}}
figure img{{width:100%;height:auto;display:block;border-radius:3px;box-shadow:0 2px 10px rgba(0,0,0,.16)}}
figcaption{{font-size:13px;color:var(--sub);margin-top:6px}}
.tw{{overflow-x:auto}} table{{border-collapse:collapse;font-size:15px;width:100%;max-width:820px}}
td,th{{border-bottom:1px solid var(--line);padding:9px 10px 9px 0;text-align:left;vertical-align:top;width:50%}}
th{{color:var(--sub);font-weight:600}} td:first-child{{color:var(--sub)}}
</style>
<div class="band"><h1>테마 여섯 개, 처음 6쪽</h1>
<p class="rec">같은 여행(산과 바다, 사흘, 사진 10장)으로 지금 나오는 처음 6쪽과 제안을 나란히 놓았어요. 쪽은 앱의 책 그리는 코드로 그대로 그린 것이고, 옆으로 넘겨 보세요.</p>
<ul><li><b>2쪽 여는 장면</b> — 표지 다음에 가장 좋은 사진 한 장과 여행 한 줄.</li>
<li><b>3쪽 차례</b> — 날마다 사진을 작게. 잠긴 쪽에 뭐가 있는지 미리 보여요.</li>
<li><b>글</b> — 메모에 있는 일과 숫자만, 짧게. 제안 쪽의 글은 아래 메모를 받았다고 치고 썼어요.<br><span style="color:var(--sub)">12일: 두 시 도착, 골목 사람 없음 / 야시장 꼬치 5개 만 원, 세 번 사 먹음, 서서 먹음 / 숙소까지 걸어서 20분</span></li>
<li><b>마지막 쪽</b> — 언제 · 누구와 · 다닌 곳 · 사진 수를 적어 책을 닫아요.</li></ul></div>
{"".join(sec)}
<section class="band" id="copy"><h2>글, 전과 후</h2><div class="tw"><table><tr><th>지금 나오는 말투</th><th>제안</th></tr>{rows}</table></div></section>
<section class="band"><h2>정해 주실 것</h2><ol>
<li>표지 다음 두 쪽(여는 장면 · 사진 차례)을 모든 책에 기본으로 넣을까요?</li>
<li>잡지 기사를 존댓말에서 짧은 「~다」로 바꿀까요? 꼭지명도 영어 대신 한글로.</li>
<li>메모가 없는 책은 긴 글 칸을 비우고 장소 · 본 것 한 줄만 적어도 될까요?</li>
<li>한 권에 사진을 더 넣을까요? (지금 최대 44장 → 작은 사진 모음 쪽으로 60~70장)</li>
<li>마지막 쪽의 여행 요약(언제 · 누구와 · 다닌 곳)을 모든 테마에 넣을까요?</li>
</ol></section></html>'''
(H / "index.html").write_text(html, encoding="utf-8")
print(len(specs), "specs, index.html", len(html))
