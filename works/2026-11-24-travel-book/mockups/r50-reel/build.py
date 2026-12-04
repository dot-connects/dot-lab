"""r50 launch-reel storyboard: writes index.html (frames, 270x480 each) + view.html (review sheet).
Run: python build.py && python shot.py"""
import pathlib

HERE = pathlib.Path(__file__).resolve().parent
N = 8  # series number: mung 5, standby 6 (12-06), catch 7 -> this app 8 (operator confirms)
S = "../../app/assets/samples/"
J = "../../app/assets/sample/"
P = "../r43-themes/img/"
CV = "../../app/assets/covers/"
ICON = "../../app/android/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"
PH = [f"{S}s{i:02d}.jpg" for i in range(1, 11)] + [f"{J}d{i}.jpg" for i in range(1, 11)]
KEEP = {12, 24, 31, 40, 47, 58, 66, 75, 83, 92, 104, 111, 120}


def wall(keep: set[int] | None = None, n: int = 144) -> str:
    out = []
    for i in range(n):
        cls = "" if keep is None else (" class=k" if i in keep else " class=o")
        out.append(f'<i{cls} style="background-image:url({PH[(i * i * 7 + i * 13 + i // 9) % 20]})"></i>')
    return f'<div class="wall">{"".join(out)}</div>'


def phone(inner: str, w: int, style: str = "") -> str:
    return f'<div class="ph" style="width:{w}px;{style}"><div class="sc">{inner}</div></div>'


def cal() -> str:
    heat = [0, 0, 1, 0, 0, 2, 1, 0, 0, 0, 1, 3, 3, 3, 1, 0, 0, 0, 2, 0, 0, 1, 0, 0, 0, 0, 1, 2, 0, 0]
    cells = "".join(f'<b class="h{h}{" on" if 12 <= d <= 14 else ""}">{d}</b>' for d, h in enumerate(heat, 1))
    return f'<div class="cal"><h5>2026년 6월</h5><div class="g"><u></u>{cells}</div><p>6월 12일 – 14일 · 2,295장</p></div>'


def fan(w: int = 62) -> str:
    ks = ["a", "b", "c", "diary", "mag", "album", "photo"]
    return '<div class="fan">' + "".join(
        f'<img src="{CV}{k}.jpg" style="width:{w}px;transform:rotate({(i - 3) * 9}deg) translateY({abs(i - 3) ** 2 * 5}px)">' for i, k in enumerate(ks)) + "</div>"


def flip(a: str = "b-after-2", b: str = "b-after-4") -> str:
    return f'<div class="flip"><img src="{P}{a}.jpg"><img class="t" src="{P}{b}.jpg"></div>'


def cap(t: str) -> str:  # one short line inside the work reel
    return f'<div class="line">{t}</div>'


def card(no: str, en: str, ko: str, l1: str, l2: str, body: str) -> str:
    return f'<div class="feat"><small>{no} — {en} <em>{ko}</em></small><h4>{l1}<br><em>{l2}</em></h4>{body}</div>'


def bub(who: str, t: str, tm: str = "") -> str:
    return f'<div class="m {who}">{"<s>엄마</s>" if who == "l" else ""}<span>{t}</span><time>{tm}</time></div>'


def chat(*days: tuple) -> str:  # (day, rows...) oldest first; the pile grows and older days fade
    body = "".join(f'<div class="{"old" if i < len(days) - 1 else "now"}"><div class="day">{d[0]}</div>{"".join(d[1:])}</div>' for i, d in enumerate(days))
    return f'<div class="chat"><div class="hd">‹ 엄마</div><div class="log">{body}</div></div>'


END = (f'<div class="end"><div class="ring">' + "".join(
    f'<i style="background-image:url({PH[i]});transform:rotate({i * 30}deg) translateY(-104px) rotate({-i * 30 + (i % 3 - 1) * 8}deg)"></i>' for i in range(12))
    + f'</div><img class="ic" src="{ICON}"><h4>여행 한 권</h4><p>여행 사진이<br>책 한 권으로</p><div class="gp"><b>▶</b><span><small>다운로드하기</small>Google Play</span></div></div>')
END_T = END.replace('<div class="gp"><b>▶</b><span><small>다운로드하기</small>Google Play</span></div>', '<div class="tst">프로필 링크에서<br>테스터로 먼저 써 봐요</div>')

SHELF = f'<img class="full" src="../r48-gift-code-final/r2b.png"><img class="newbk" src="{P}b-after-0.jpg">'
# ---- scenes used by A (inside the series frame) ----
A_SC = [
    ("0–2", "첫 장면부터 사진 칸이 꽉 차 있고 2,295가 떠 있어요. 칸이 위로 계속 흘러가요", "여행 사진 2,295장", wall() + '<div class="shade"></div><div class="num">2,295<small>장</small></div>' + cap("여행 사진 2,295장")),
    ("2–3.5", "달력에서 12일, 14일을 차례로 눌러요. 눌린 칸이 검게 이어져요", "날짜만 골랐어요", cal() + cap("날짜만 골랐어요")),
    ("3.5–5", "사진 칸이 하나씩 흐려지고 고른 것만 또렷하게 남아요. 숫자가 31로 줄어요", "잘 나온 것만 남았어요", wall(KEEP) + '<div class="pill">31장 골랐어요</div>' + cap("잘 나온 것만 남았어요")),
    ("5–6.5", "표지 7장이 부채처럼 펼쳐지고 하나가 앞으로 나와요", "책 모양을 골랐어요", f'<div class="paper">{fan(78)}<img class="pickc" src="{P}b-after-0.jpg"></div>' + cap("책 모양을 골랐어요")),
    ("6.5–12", "표지가 열리고 쪽이 네 번 넘어가요 (차례 → 야시장 → 다닌 길 지도 → 마지막 쪽)", "책이 됐어요", flip() + cap("책이 됐어요")),
    ("12–14", "방금 만든 「산과 바다」가 덮이며 책장 선반에 꽂혀요", "책장에 꽂혀요", SHELF + cap("책장에 꽂혀요")),
    ("14–18", "책장 화면 그대로, 아래 글만 테스터 안내로 바뀌어요", "(아래 줄) 프로필 링크에서 테스터로 먼저 써 봐요", SHELF),
]


def series(inner: str, last: bool) -> str:
    foot = ('<b>프로필 링크에서 테스터로 먼저 써 봐요</b><span>많이 써 주시면 진짜 출시해요</span>' if last
            else '<b>여행 한 권</b><span>여행 사진으로 만드는 책</span>')
    return (f'<div class="ser"><div class="chip">그냥 시켜봄</div><div class="ttl"><em>{N}번째</em> 그냥 시켜본 것</div>'
            f'<div class="sph"><div class="in">{inner}</div></div><div class="foot">{foot}</div></div>')


A = [(s, mv, w, series(h, i == len(A_SC) - 1)) for i, (s, mv, w, h) in enumerate(A_SC)]

pop = lambda src, st: f'<img class="pop" src="{src}" style="{st}">'
B = [
    ("0–2", "사진 칸이 끝없이 위로 흘러가요. 숫자가 빠르게 올라가다 2,295에서 멈춰요", "사진 2,295장 / 언제 다 골라요?",
     wall() + '<div class="shade d"></div><div class="hook"><b>사진 2,295장</b><br>언제 다 골라요?</div>'),
    ("2–4", "사진들이 가운데로 빨려 들어가 표지 한 장이 돼요 (컷 없이 이어짐)", "날짜만 고르면 / 책 한 권이 돼요",
     '<div class="paper"><h4 class="top">날짜만 고르면<br><em>책 한 권이 돼요</em></h4>'
     + "".join(pop(PH[i], f"width:{30 + i * 4}px;left:{[8, 206, 20, 214, 2, 196, 60, 170][i]}px;top:{[150, 170, 250, 280, 360, 390, 430, 136][i]}px;transform:rotate({(i % 2 * 2 - 1) * (6 + i * 2)}deg);opacity:{1 - i * .06}") for i in range(8))
     + f'<img class="hero" src="{P}b-after-0.jpg"></div>'),
    ("4–6", "표지가 열리고 쪽을 넘기면 다닌 길 지도가 나와요. 길이 1일·2일·3일 순서로 그려져요", "다닌 길이 / 지도로 그려져요", '<img class="full" style="object-fit:contain;object-position:50% 22%" src="map-route.jpg"><div class="shade b"></div><div class="hook low">다닌 길이<br><b>지도로 그려져요</b></div>'),
    ("6–9.5", "폰 안에서 달력 두 번 누름 → 사진 칸이 흐려지며 추려져요. 고른 사진 3장이 폰 밖으로 커지며 나와요", "01 — PICK 고르기 / 날짜만 누르면 / 잘 나온 것만 남아요",
     card("01", "PICK", "고르기", "날짜만 누르면", "잘 나온 것만 남아요",
          phone(wall(KEEP, 90) + '<div class="pill">31장 골랐어요</div>', 170, "left:50px;top:176px")
          + pop(PH[6], "width:74px;left:6px;top:232px;transform:rotate(-7deg)") + pop(PH[0], "width:80px;left:186px;top:300px;transform:rotate(6deg)")
          + pop(PH[3], "width:66px;left:14px;top:372px;transform:rotate(5deg)") + '<i class="ck" style="left:66px;top:224px">✓</i><i class="ck" style="left:252px;top:292px">✓</i>')),
    ("9.5–13", "표지 7장이 폰 뒤에서 부채처럼 펼쳐지고, 폰 안의 같은 쪽이 테마마다 다른 모습으로 바뀌어요", "02 — THEME 테마 / 모양을 고르면 / 쪽이 알아서 짜여요",
     card("02", "THEME", "테마", "모양을 고르면", "쪽이 알아서 짜여요",
          f'<div style="position:absolute;left:0;right:0;top:104px">{fan(88)}</div>' + phone(f'<img class="full" style="height:auto" src="{P}album-after-0.jpg">', 150, "left:60px;top:250px") + '<div class="tagp" style="left:176px;top:236px">테마 7가지</div>')),
    ("13–16", "쪽의 사진 하나를 누르면 아래에서 바꿀 사진 줄이 올라오고, 고르면 쪽 사진이 바뀌어요", "03 — EDIT 다듬기 / 마음에 안 들면 / 사진만 바꿔요",
     card("03", "EDIT", "다듬기", "마음에 안 들면", "사진만 바꿔요",
          phone(f'<img class="full" src="{P}a-after-2.jpg"><div class="sel"></div>', 170, "left:22px;top:176px")
          + pop(PH[4], "width:64px;left:196px;top:226px;transform:rotate(5deg)") + pop(PH[7], "width:64px;left:200px;top:312px;transform:rotate(-4deg);outline:3px solid #9A6F45")
          + pop(PH[2], "width:64px;left:194px;top:398px;transform:rotate(3deg)"))),
    ("16–19", "폰에서 코드가 찍힌 표가 밖으로 튀어나오고, 말풍선으로 날아가요", "04 — GIFT 선물 / 코드만 보내면 / 책이 선물이 돼요",
     card("04", "GIFT", "선물", "코드만 보내면", "책이 선물이 돼요",
          phone('<img class="full" src="../r48-gift-code-final/s3a.png">', 170, "left:14px;top:176px")
          + '<div class="tk"><small>선물 코드</small>K7Q-4MX</div><div class="gb">여행 책 「캐나다」를<br>선물해요.</div>')),
    ("19–22", "책이 덮이며 아이콘으로 줄어들고, 첫 장면의 사진들이 둘레를 천천히 돌아요. 공개 전엔 배지 대신 테스터 안내", "여행 한 권 / 여행 사진이 책 한 권으로 / 프로필 링크에서 테스터로 먼저 써 봐요", END_T),
]

me = lambda t, tm="": bub("r", t, tm)
mom = lambda t, tm="": bub("l", t, tm)
D1 = ("6월 15일", me("제주 잘 다녀왔어요!", "오전 9:10"), mom("사진 좀 보내 줘~", "오전 9:12"))
D2 = ("8월 2일", mom("사진은 아직이니?", "오후 8:40"), me("주말에 정리해서 보낼게!", "오후 8:41"))
D3 = ("10월 9일", mom("주말이 몇 번 지났는데", "오후 7:05"), me("…", "오후 7:30"))
D4 = ("12월 4일", mom("?", "오전 8:01"))
C = [
    ("0–1.5", "물음표 하나만 떠 있는 대화방에서 시작해요. 알림 소리 '톡'", "여행 사진, 여섯 달째 못 보냈어요", '<div class="cl sm">여행 사진, 여섯 달째<br>못 보냈어요</div>' + chat(D2, D3, D4)),
    ("1.5–3", "대화가 빠르게 아래로 되감겨 첫날로 가요", "여섯 달 전", '<div class="cl">여섯 달 전</div>' + chat(D1)),
    ("3–4.5", "다시 위로 쌓여요. 날짜 칩이 8월로", "두 달 뒤", '<div class="cl">두 달 뒤</div>' + chat(D1, D2)),
    ("4.5–6", "또 쌓여요. 내 말풍선은 점 세 개만", "넉 달 뒤", '<div class="cl">넉 달 뒤</div>' + chat(D1, D2, D3)),
    ("6–8.5", "사진첩으로 넘어가 사진 칸이 끝없이 흘러가요", "사진첩 2,295장 / 고를 엄두가 안 나요", wall() + '<div class="shade d"></div><div class="hook"><b>사진첩 2,295장</b><br>고를 엄두가<br>안 나요</div>'),
    ("8.5–11.5", "내 말풍선에 책 표지가 붙어 나가고, 답장이 와요 (앱은 여기서 처음 나와요)", "책으로 보냈어요 / 여행 책 「제주」를 선물해요.", '<div class="cl">책으로 보냈어요</div>'
     + chat(D4 + (f'<div class="m r"><span class="bk"><img src="{CV}mag.jpg">여행 책 「제주」를 선물해요.<br><b>선물 코드: K7Q-4MX</b></span><time>오후 9:20</time></div>', mom("어머 이게 뭐야 책이네", "오후 9:24")))),
    ("11.5–14.5", "말풍선의 표지가 화면 가득 커지며 열리고 쪽이 넘어가요", "날짜만 골랐더니 / 책이 됐어요", flip() + '<div class="shade b"></div><div class="hook low">날짜만 골랐더니<br><b>책이 됐어요</b></div>'),
    ("14.5–18", "표지가 아이콘으로 줄어들고 사진들이 둘레를 돌아요", "여행 한 권 / 여행 사진이 책 한 권으로 / 프로필 링크에서 테스터로 먼저 써 봐요", END_T),
]

CSS = """
@font-face{font-family:"Pretendard";font-weight:45 920;src:url(../../app/assets/book/fonts/PretendardVariable.ttf)}
:root{--paper:#F4EFE7;--ink:#2B2621;--ink2:#655C51;--oak:#9A6F45;--tint:#E7DCCB;--line:#CCC7BC}
*{box-sizing:border-box}body{margin:0;padding:20px 12px 60px;background:#E9E2D6;color:var(--ink);font-family:"Pretendard",sans-serif;overflow-x:hidden;word-break:keep-all}
h2{font-size:19px;margin:34px 0 10px}.strip{display:flex;flex-wrap:wrap;gap:8px;max-width:1120px}
.fr{position:relative;width:270px;height:480px;overflow:hidden;background:var(--paper);flex:none}
.fr em{font-style:normal;color:var(--oak)}.fr h4,.fr p{margin:0}
.wall{position:absolute;inset:0;display:grid;grid-template-columns:repeat(9,1fr);grid-auto-rows:30px;gap:1px;background:#1d1a17}
.wall i{background-size:cover;background-position:center}.wall .o{opacity:.16;filter:grayscale(1)}.wall .k{outline:2px solid #fff;outline-offset:-2px}
.shade{position:absolute;inset:0;background:linear-gradient(rgba(20,14,8,.15),rgba(20,14,8,.55))}.shade.d{background:rgba(24,17,10,.62)}.shade.b{background:linear-gradient(rgba(0,0,0,0) 45%,rgba(20,14,8,.8))}
.num{position:absolute;left:0;right:0;top:150px;text-align:center;color:#fff;font-weight:900;font-size:84px;letter-spacing:-4px;line-height:1}.num small{font-size:30px;letter-spacing:0}
.line{position:absolute;left:14px;right:14px;bottom:26px;text-align:center;color:#fff;font-weight:800;font-size:25px;letter-spacing:-.8px;text-shadow:0 1px 10px rgba(0,0,0,.75),0 0 2px rgba(0,0,0,.6)}
.cal~.line,.paper~.line{color:var(--ink);text-shadow:none}
.hook{position:absolute;left:18px;right:10px;top:150px;color:#fff;font-weight:800;font-size:38px;line-height:1.14;letter-spacing:-1.6px}.hook b{font-weight:900;color:#F2C894}.hook.low{top:auto;bottom:44px}
.pill{position:absolute;left:50%;top:44%;transform:translate(-50%,-50%);white-space:nowrap;background:var(--ink);color:var(--paper);font-weight:800;font-size:19px;padding:9px 18px;border-radius:30px;box-shadow:0 6px 18px rgba(0,0,0,.4)}
.ph .pill{font-size:13px;padding:6px 12px}
.cal{position:absolute;inset:0;padding:74px 20px 0}.cal h5{margin:0 0 16px;font-size:26px;font-weight:800;letter-spacing:-.6px}
.cal .g{display:grid;grid-template-columns:repeat(7,1fr);gap:4px}.cal b,.cal u{aspect-ratio:1;border-radius:8px;display:grid;place-items:center;font-size:12px;font-weight:600;background:#EFE8DC}
.cal u{background:none}.cal .h1{background:#E3D5BF}.cal .h2{background:#D2B994}.cal .h3{background:#B98F5F}.cal .on{background:var(--ink);color:#fff;border-radius:0}.cal .on:nth-of-type(12){border-radius:8px 0 0 8px}.cal .on:nth-of-type(14){border-radius:0 8px 8px 0}
.cal p{margin:20px 0 0;font-size:17px;font-weight:700}
.paper{position:absolute;inset:0;background:var(--paper)}
.fan{display:flex;justify-content:center;padding-top:70px}.fan img{aspect-ratio:3/4;object-fit:cover;margin:0 -19px;border-radius:3px;box-shadow:0 8px 16px -6px rgba(40,26,10,.55);transform-origin:50% 120%}
.pickc{position:absolute;left:55px;top:186px;width:160px;border-radius:4px;box-shadow:0 18px 30px -12px rgba(40,26,10,.6)}
.flip{position:absolute;inset:0;background:#3a3129;perspective:900px}.flip img{position:absolute;left:0;top:60px;width:270px;height:360px;object-fit:cover}
.flip .t{transform-origin:0 50%;transform:rotateY(-58deg);box-shadow:-30px 0 40px rgba(0,0,0,.5);filter:brightness(.93)}
.full{position:absolute;inset:0;width:100%;height:100%;object-fit:cover;object-position:top}
/* series frame (scripts/series_frame.py layout "big", /4) */
.ser{position:absolute;inset:0;background:var(--paper);text-align:center}
.chip{position:absolute;left:50%;top:13px;transform:translateX(-50%);font-size:8px;font-weight:600;color:var(--ink2);border:1px solid var(--ink2);border-radius:8px;padding:1px 6px;white-space:nowrap}
.ttl{position:absolute;left:0;right:0;top:29px;font-size:18.5px;font-weight:800;letter-spacing:-.4px}
.sph{position:absolute;left:26.5px;top:62.5px;width:217px;height:381px;border-radius:18px;background:#111113;padding:3px}
.sph .in{width:270px;height:480px;transform:scale(.7815);transform-origin:0 0;position:relative;overflow:hidden;border-radius:19px;background:var(--paper);text-align:left}
.foot{position:absolute;left:0;right:0;bottom:7px;font-size:10px;color:var(--ink2);line-height:1.25}.foot b{display:block;font-size:11.5px;color:var(--ink)}
/* feature cards */
.feat{position:absolute;inset:0;background:var(--paper)}.feat>small{position:absolute;left:18px;top:34px;font-size:11px;font-weight:700;letter-spacing:.08em;color:var(--ink2)}.feat>small em{letter-spacing:0;margin-left:4px}
.feat h4,.top{position:absolute;left:18px;top:56px;font-size:33px;font-weight:900;line-height:1.14;letter-spacing:-1.6px;white-space:nowrap}.top{top:40px}
.ph{position:absolute;aspect-ratio:9/19;background:#111113;border-radius:22px;padding:4px;box-shadow:0 22px 40px -18px rgba(40,26,10,.6)}.sc{position:relative;height:100%;border-radius:18px;overflow:hidden;background:var(--paper)}
.ph .wall{grid-template-columns:repeat(6,1fr);grid-auto-rows:27px}
.pop{position:absolute;aspect-ratio:3/4;object-fit:cover;border:3px solid #fff;border-radius:4px;box-shadow:0 10px 18px -6px rgba(40,26,10,.55)}
.hero{position:absolute;left:45px;top:150px;width:180px;border-radius:4px;box-shadow:0 26px 40px -14px rgba(40,26,10,.65)}
.ck{position:absolute;width:22px;height:22px;border-radius:50%;background:var(--oak);color:#fff;font-style:normal;font-weight:800;font-size:13px;display:grid;place-items:center}
.tagp{position:absolute;background:var(--oak);color:#fff;font-weight:800;font-size:13px;padding:6px 11px;border-radius:16px;white-space:nowrap;transform:rotate(5deg)}
.sel{position:absolute;left:8%;top:6%;width:68%;height:43%;border:2.5px dashed var(--oak);border-radius:4px}
.tk{position:absolute;left:128px;top:296px;background:#fff;border-radius:12px;padding:9px 13px 10px;font-weight:800;font-size:22px;letter-spacing:.05em;white-space:nowrap;transform:rotate(-5deg);box-shadow:0 12px 22px -8px rgba(40,26,10,.55)}.tk small{display:block;font-size:10px;color:var(--oak);letter-spacing:0}
.gb{position:absolute;left:150px;top:386px;background:var(--ink);color:#fff;font-size:12.5px;font-weight:600;line-height:1.35;padding:9px 12px;border-radius:14px 14px 4px 14px}
/* end card */
.end{position:absolute;inset:0;background:var(--paper);text-align:center}.ring{position:absolute;left:135px;top:168px}.ring i{position:absolute;left:-17px;top:-22px;width:34px;height:44px;background-size:cover;background-position:center;border:2px solid #fff;box-shadow:0 4px 8px -3px rgba(40,26,10,.5)}
.ic{position:absolute;left:99px;top:132px;width:72px;height:72px;border-radius:18px;box-shadow:0 8px 16px -6px rgba(40,26,10,.5)}
.end h4{position:absolute;left:0;right:0;top:304px;font-size:30px;font-weight:900;letter-spacing:-1.2px}.tst{position:absolute;left:30px;right:30px;top:404px;padding:9px 0;border-radius:10px;background:var(--ink);color:var(--paper);font-size:13.5px;font-weight:700;line-height:1.3}.newbk{position:absolute;left:112px;top:150px;width:60px;transform:rotate(-6deg);box-shadow:0 6px 10px -4px rgba(40,26,10,.6)}.cl.sm{font-size:21px;line-height:1.15;padding-top:28px;white-space:normal}
.end p{position:absolute;left:0;right:0;top:345px;font-size:16px;font-weight:600;line-height:1.3;color:var(--ink2)}
.gp{position:absolute;left:73px;top:410px;width:124px;height:38px;border-radius:7px;background:#111;color:#fff;display:flex;align-items:center;gap:8px;padding:0 10px;text-align:left;font-weight:600;font-size:14px;line-height:1.05}.gp small{display:block;font-size:8px;font-weight:400}.gp b{font-size:17px}
/* chat (generic messenger) */
.cl{position:absolute;z-index:2;left:0;right:0;top:0;height:92px;padding:38px 18px 0;background:var(--paper);font-size:31px;font-weight:900;letter-spacing:-1.4px;white-space:nowrap}
.chat{position:absolute;inset:92px 0 0;background:#E6E1D8;padding:0 12px;display:flex;flex-direction:column;overflow:hidden}.log{flex:1;min-height:0;display:flex;flex-direction:column;justify-content:flex-end;padding-bottom:10px}.log>div{flex:none}.old{opacity:.5}.hd{position:relative;z-index:1;flex:none;margin:0 -12px;padding:0 12px;background:#E6E1D8;height:42px;line-height:42px;font-size:17px;font-weight:700;color:#27313A}
.day{margin:8px auto 12px;width:max-content;font-size:12px;color:#fff;background:rgba(39,49,58,.3);border-radius:12px;padding:3px 12px}
.m{display:flex;flex-wrap:wrap;align-items:flex-end;gap:5px;margin-bottom:14px}.m s{flex-basis:100%;text-decoration:none;font-size:12px;color:#27313A}.m span{background:#fff;color:#1F2429;border-radius:16px;padding:10px 14px;font-size:21px;font-weight:600;line-height:1.3;max-width:196px}
.m time{font-size:9.5px;color:#52606C}.m.r{flex-direction:row-reverse}.m.r span{background:var(--ink);color:#fff}
.m .bk{font-size:13px;width:176px;padding:8px 10px 10px}.m .bk img{display:block;width:100%;aspect-ratio:4/3;object-fit:cover;object-position:top;border-radius:9px;margin-bottom:7px}.m .bk b{font-size:15px}
"""


def strip(k: str, title: str, frames: list) -> str:
    return f'<h2>{title}</h2><div class="strip" id="{k}">' + "".join(f'<div class="fr" id="{k}{i}">{h}</div>' for i, (_, _, _, h) in enumerate(frames, 1)) + "</div>"


(HERE / "index.html").write_text(
    f'<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>r50 reel frames</title><style>{CSS}</style>'
    + strip("a", f"A · {N}번째 그냥 시켜본 것", A) + strip("b", "B · 기능 광고", B) + strip("c", "C · 공감 상황", C)
    + "<script>document.fonts.ready.then(()=>Promise.all([...document.images].map(i=>i.decode().catch(()=>0)))).then(()=>window.__ready=true)</script>",
    encoding="utf-8")

# ---- review sheet ----
INFO = {
    "a": (f"A · lab 시리즈 릴스 「{N}번째 그냥 시켜본 것」", "추천", "약 18초",
          "지금까지 lab 앱 글과 같은 틀이에요. 폰 틀 안에 앱이 실제로 책을 만드는 과정을 그대로 넣고, 화면 아래에 한 줄씩만 얹어요. 6.5초에 책이 열리고, 끝 4초에 아래 글이 테스터 안내로 바뀌어요.",
          f"{N}번째 그냥 시켜본 것: 여행 한 권\n\n여행 다녀오면 사진이 수천 장인데, 고르기가 귀찮아서 그대로 쌓여만 있었어요.\n그래서 날짜만 고르면 알아서 책으로 만들어 달라고 시켜 봤어요.\n\n다녀온 날짜를 누르면 그날 사진과 영상 중에 잘 나온 것만 골라요.\n책 모양 7가지 중에 하나를 고르면 표지, 차례, 다닌 길 지도까지 넘겨 보는 책 한 권이 돼요.\n마음에 안 드는 사진은 바꾸고, 다 된 책은 코드로 선물할 수 있어요.\n\n프로필 링크에서 테스터로 먼저 써 볼 수 있어요. 많이 써 주시면 진짜 출시해요.\n\n#여행사진 #포토북 #사진정리 #여행기록",
          "책에 나오는 여행지에 맞춰 골라요. 지금 견본 책(산과 바다, 섬·야시장)이면 느린 우쿨렐레나 보사노바 같은 휴가 느낌 연주곡. 쪽이 넘어갈 때 종이 소리를 얹어요.",
          "앱 실제 화면 녹화: 달력 · 사진 고르는 화면 · 테마 고르기 · 책 넘기기 · 책장 (에뮬레이터에 견본 사진을 넣고 한 번에 녹화). 책 넘기는 장면은 앱 안의 책 엔진(assets/book)을 그대로 크롬에서 돌려 찍을 수도 있어요. 틀은 scripts/series_frame.py."),
    "b": ("B · 기능 광고 (스토어 · 광고 소재)", "", "약 22초",
          "문제 한 장(사진 2,295장) → 책으로 바뀜 → 다닌 길 지도 → 01~04 두 줄 카드 → 로고. 폰 밖으로 사진, 표지, 선물 코드가 튀어나와요. 컷은 2번(6초, 19초)만. 스토어 영상판은 B2(책)에서 시작해요.",
          "사진 2,295장, 언제 다 골라요?\n\n여행 한 권은 다녀온 날짜만 고르면 폰에 쌓인 사진에서 잘 나온 것만 골라 넘겨 보는 책 한 권으로 만들어요.\n\n01 날짜만 누르면 잘 나온 것만 남아요\n02 모양을 고르면 쪽이 알아서 짜여요\n03 마음에 안 들면 사진만 바꿔요\n04 코드만 보내면 책이 선물이 돼요\n\n지금은 프로필 링크에서 테스터로 먼저 써 볼 수 있어요.\n\n#여행사진 #포토북 #사진정리 #여행선물",
          "또렷한 박자가 있는 밝은 연주곡. 카드가 바뀌는 4번에 박자를 맞추고, 쪽 넘기는 소리와 코드가 튀어나올 때 '톡' 소리.",
          "A와 같은 앱 녹화 + 다듬기(사진 바꾸기), 선물 코드 화면 녹화. 폰 틀, 튀어나오는 사진·표·말풍선, 글자는 코드로 그려요. Google Play 공식 배지 파일."),
    "c": ("C · 공감 상황 릴스 (계정 키우기용)", "", "약 18초",
          "물음표 하나만 남은 엄마와의 대화방에서 시작해 여섯 달을 되감아요. 촬영 없이 그린 대화방과 글자만 써요. 앱은 8.5초에 '책으로 보낸 말풍선'으로 처음 나오고, 그 책이 화면 가득 넘어가요.",
          "사진 보내 준다고 한 지 여섯 달째.\n\n2,295장을 고를 엄두가 안 나서, 날짜만 고르고 책으로 만들어 보냈어요.\n\n여행 한 권 · 여행 사진이 책 한 권으로\n프로필 링크에서 테스터로 먼저 써 볼 수 있어요.\n\n#여행사진 #사진정리 #엄마카톡 #포토북",
          "앞 8초는 음악 없이 메시지 알림 소리만(톡, 톡). 책을 보내는 순간부터 따뜻한 피아노 한 소절.",
          "대화방·사진 벽·끝 카드는 코드로 그려요. 책 넘기는 3초만 A와 같은 앱 녹화를 써요. 사진 벽에는 견본 사진(Pexels)."),
}
SETS = {"a": A, "b": B, "c": C}
BOR = {'a': "구조를 빌려 온 곳: lab 시리즈 틀(스탠드 스크린·리얼뽑기 릴스) + FindPenguins 「67,789장」의 숫자 하나 훅 + Popsa의 '문제 → 바로 결과' 순서.", 'b': '구조를 빌려 온 곳: 위치 wich(01~04 두 줄 카드, 튀어나오는 요소, 첫 사진이 끝에 돌아옴) + Polarsteps(지도 경로가 책 펼침면이 되는 장면) + 퍼블로그(끝에 검색어).', 'c': '구조를 빌려 온 곳: Chatbooks 「Real Moms」(앞 2/3은 상황, 앱은 끝에 잠깐) + FindPenguins(가족한테 보여 줄 사진이 너무 많다는 이유 한 줄). 배우 대신 대화방.'}
VCSS = """
/* VOICE everyday  IDEA storyboard review sheet  PICTURE reel key frames  COLOUR app paper/ink/brown  TYPE system sans  LAYOUT one plain column, 2-up frames */
:root{color-scheme:light dark;--bg:light-dark(#f3efe8,#1c1916);--ink:light-dark(#2a2420,#eee8e0);--sub:light-dark(#6b625a,#b3aa9f);--card:light-dark(#fff,#2a2622);--acc:#9a6b45}
:root[data-theme=light]{color-scheme:light}:root[data-theme=dark]{color-scheme:dark}
*{box-sizing:border-box;min-width:0}
body{background:var(--bg);color:var(--ink);font:16px/1.55 system-ui,sans-serif;overflow-x:clip;word-break:keep-all;margin:0}
.band{padding-block:20px;padding-left:max(5vw,16px,env(safe-area-inset-left,0px));padding-right:max(5vw,16px,env(safe-area-inset-right,0px));max-width:560px;margin:0 auto}
h1{font-size:30px;line-height:1.15;margin:0 0 8px}h2{font-size:22px;line-height:1.25;margin:0 0 6px}h3{font-size:16px;margin:24px 0 8px}
h2 i{font-style:normal;font-size:12px;background:var(--acc);color:#fff;border-radius:6px;padding:2px 8px;margin-left:6px;vertical-align:3px}
.rec{color:var(--sub);margin:0 0 4px}
.grid{display:grid;grid-template-columns:1fr 1fr;gap:18px 12px;margin-top:14px}
figure{margin:0}figure img{display:block;width:100%;height:auto;aspect-ratio:9/16;border-radius:12px;box-shadow:0 2px 10px rgba(0,0,0,.16)}
figcaption{font-size:13.5px;line-height:1.45;margin-top:8px}figcaption b{display:block;font-size:13px;color:var(--acc)}figcaption q{display:block;font-weight:700;quotes:none;margin:2px 0}figcaption span{color:var(--sub)}
pre{white-space:pre-wrap;font:14px/1.6 system-ui,sans-serif;background:var(--card);border-radius:12px;padding:12px 14px;margin:8px 0 0}
p{margin:6px 0}li{margin-bottom:8px}table{border-collapse:collapse;font-size:14px;width:100%}td,th{text-align:left;vertical-align:top;padding:6px 8px 6px 0;border-top:1px solid color-mix(in srgb,var(--sub) 35%,transparent)}
"""
v = [f'<title>여행 한 권 릴스 시안</title>\n<meta name="claude:viewport-fit-sides" content="cover">\n<style>{VCSS}</style>',
     '<div class="band"><h1>여행 한 권 출시 릴스, 콘티 3가지</h1><p class="rec">아직 영상이 아니라 장면 그림이에요. 사진은 앱에 든 견본 사진, 책 쪽은 앱이 실제로 짠 견본 책 「산과 바다」예요. 숫자 2,295장과 31장은 자리만 잡아 둔 것이라 실제 녹화에 나온 숫자로 바꿔요.</p></div>']
for k, fr in SETS.items():
    t, rec, dur, what, capt, music, raw = INFO[k]
    figs = "".join(f'<figure><img src="{k}{i}.png" alt="{k.upper()}{i} {w}" loading="lazy"><figcaption><b>{k.upper()}{i} · {s}초</b><q>{w}</q><span>{mv}</span></figcaption></figure>' for i, (s, mv, w, _) in enumerate(fr, 1))
    v.append(f'<section class="band"><h2>{t}{"<i>추천</i>" if rec else ""}</h2><p class="rec">{dur} · {what}</p><div class="grid">{figs}</div>'
             f'<p class="rec">{BOR[k]}</p><h3>글 초안</h3><pre>{capt}</pre><h3>음악</h3><p>{music}</p><h3>필요한 재료</h3><p>{raw}</p></section>')
v.append(f"""<section class="band"><h2>남의 광고에서 배운 것</h2><ol>
<li>사진책 광고 5편 중 4편이 첫 2초에 문제(시간 없음, 사진 67,789장)를 보여 주고, 2초 안에 완성된 책을 한 번 보여 줘요. 만드는 법은 그다음이에요.</li>
<li>대부분의 시간은 책을 넘기는 장면이에요. 우리는 손과 종이가 없으니 폰 안에서 쪽이 넘어가는 장면을 길게 써요.</li>
<li>지도 경로가 그대로 책 쪽이 되는 장면은 여행 앱(Polarsteps)만 가졌어요. 그래서 B3에 넣었어요.</li>
<li>조회수가 수백만인 광고(퍼블로그 190만, Chatbooks 739만)는 좋아요가 30개도 안 돼요. 광고비로 쌓인 숫자예요. 광고비 없이 올린 영상은 기능형이든 상황형이든 수백~수천 회였어요.</li>
<li>스토어 1번 사진은 다들 「5분 완성」처럼 한 줄 약속이고, 「자동」을 내세워요. 선물을 앞세운 여행 책 앱은 없어서 「코드로 선물」은 비어 있는 자리예요.</li></ol>
<p class="rec">사례 전문: references/app-ad-reels.md (FindPenguins · Polarsteps · Popsa · 퍼블로그 · Chatbooks, 스토어 스크린샷 10개 앱).</p></section>
<section class="band"><h2>마케팅 검토로 바뀐 것</h2><p class="rec">앱 스토어 마케팅 담당 시각(app-store-optimizer)으로 한 번 검토받았어요.</p><ol>
<li>세 콘티 모두 끝이 막혀 있었어요. 아직 비공개 테스트라 Google Play 배지를 눌러도 설치가 안 돼요. 끝 문구를 「프로필 링크에서 테스터로 먼저 써 봐요」로 바꿨어요. 배지는 공개 뒤에 써요.</li>
<li>A: 책이 10초에야 나왔어요. 달력·고르기·테마를 4.5초로 줄여 6.5초에 책이 열려요. 첫 장면은 0부터 올라가는 숫자 대신 처음부터 2,295가 떠 있어요. 책장에는 방금 만든 「산과 바다」를 꽂았어요.</li>
<li>B: B3이 B2와 겹쳐서(둘 다 책) 다닌 길 지도로 바꿨어요. 스토어 영상판은 문제 컷 없이 B2(책)부터 시작해요. 스토어에 온 사람은 문제를 이미 알아서요.</li>
<li>C: 「다음 날」 말풍선 하나로는 긴장이 없어서 물음표만 남은 여섯 달 뒤에서 시작해 되감아요. 앱이 말풍선 표지로만 나오면 기억이 안 남아서, 그 책이 화면 가득 넘어가는 3초를 넣었어요. 대화방 바탕색은 특정 메신저처럼 보이지 않게 종이색으로 바꿨어요.</li>
<li>검토자는 C를 먼저 올리자고 했어요(계정에 사람이 볼 이유가 있는 건 C뿐). 아래 추천은 다르게 잡았어요. 이유는 아래에 있어요.</li></ol></section>
<section class="band"><h2>추천: A와 B를 한 번의 녹화로, C는 같은 주에 한 편 시험</h2>
<p>A는 lab 계정의 {N}번째 글이라 어차피 필요하고, A에 쓸 앱 녹화를 한 번 해 두면 B(스토어 영상·스토어 스크린샷 다음 판)도 같은 녹화로 나와요. C는 책 넘기는 3초만 같은 녹화를 쓰고 나머지는 그림이라 추가 비용이 적어요.</p>
<p>검토자 말대로 C가 계정 성장엔 더 맞을 수 있지만, 남의 광고 숫자로는 기능형과 상황형의 차이가 확인되지 않았어요(wich 한 곳만 10배). 그래서 A와 C를 같은 주에 올려 우리 숫자로 비교해요.</p>
<table><tr><th></th><th>A</th><th>B</th><th>C</th></tr>
<tr><td>쓰는 곳</td><td>lab 릴스 · Shorts</td><td>스토어 영상 · 광고</td><td>lab 릴스</td></tr>
<tr><td>앱 녹화</td><td>필요</td><td>필요 (A와 같이)</td><td>3초 (A와 같이)</td></tr>
<tr><td>책이 처음 보이는 때</td><td>6.5초</td><td>2초</td><td>8.5초</td></tr></table></section>
<section class="band"><h2>정해 주실 것</h2><ol>
<li>순번이 <b>{N}번째</b>가 맞나요? manifest 기준으로 멍빌리지 5, 스탠드 스크린 6, 리얼뽑기 7 다음이에요.</li>
<li>어느 콘티로 갈까요? A와 B (추천) / C도 같은 주에 / C 먼저 (검토자 의견).</li>
<li>끝 문구 「프로필 링크에서 테스터로 먼저 써 봐요」: 프로필에 테스터 신청 링크를 걸어 둘 수 있나요? 안 되면 끝 문구를 바꿔야 해요.</li>
<li>A 글의 「왜 만들었나」 줄: 「사진이 수천 장인데 고르기가 귀찮아서 그대로 쌓여만 있었어요」가 실제 이유와 맞나요?</li>
<li>화면 글에 「AI」를 쓸까요? 지금 시안은 한 번도 안 썼어요(「잘 나온 것만 남아요」). 경쟁 여행 책 앱도 「자동」이라고만 써요.</li>
<li>B의 04번을 「선물」로 했어요(선물을 앞세운 여행 책 앱이 없어요). 「내보내기(PDF · 이미지)」가 더 낫다면 바꿔요.</li>
<li>C의 대화 상대를 「엄마」로 했어요. 친구나 같이 간 일행으로 바꿀까요?</li>
<li>영상에 나올 책: 견본 사진으로 만든 책(지금 시안) / 운영자님 실제 여행 책. 실제 책이면 숫자(몇 장 중 몇 장)도 진짜가 돼요.</li>
<li>목소리 없이 화면 글과 음악만으로 가도 될까요? (시안은 목소리 없음 기준이에요.)</li></ol></section>
<section class="band"><h2>만들기 전에 확인할 것</h2><ol>
<li>2,295장 · 31장은 실제 녹화한 책의 숫자로 바꿔요. 영상 속 숫자와 글의 숫자가 같아야 해요.</li>
<li>올리는 날 앱 상태에 맞춰 끝 문구를 골라요. 비공개 테스트 중이면 「테스터로 먼저」, 공개 뒤면 Google Play 배지와 「Play 스토어에서 '여행 한 권'」.</li><li>B3 지도는 예전 시안의 제주 지도 그림이에요. 녹화 때는 그 책의 실제 지도 쪽으로 바꿔요.</li><li>선물 코드는 7일 뒤 끝나요. 영상 속 코드는 지어낸 코드로 써요.</li>
<li>Google Play 배지는 공식 파일과 사용 규칙대로 넣어요(시안의 검은 네모는 자리 표시).</li>
<li>가격은 어디에도 안 썼어요. Play 결제가 아직 안 붙었어요.</li>
<li>B 03번 「사진만 바꿔요」, 02번 「쪽이 알아서 짜여요」가 실제 앱 동작과 같은지 녹화하면서 확인해요.</li>
<li>B 04번 화면은 지금 「캐나다」 책이에요. 실제로는 한 권으로 통일해요.</li>
<li>에뮬레이터 녹화가 끊기면(스탠드 스크린 때 4번 중 2번 성공) 테스트 화면 캡처를 이어 붙이는 쪽으로 바꿔요.</li>
<li>견본 사진은 Pexels 사진이에요(광고에 써도 됨, 정면 얼굴 없음). 출처는 app/assets/samples/SOURCES.md.</li>
<li>C의 대화방은 특정 메신저처럼 보이지 않게 그려요.</li></ol></section>""")
(HERE / "view.html").write_text("\n".join(v), encoding="utf-8")
print("ok", len(A), len(B), len(C))
