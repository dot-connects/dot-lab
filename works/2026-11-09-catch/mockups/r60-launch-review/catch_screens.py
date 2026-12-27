"""리얼뽑기 r60 before/after screens -> catch/*.png (411x890 dp, 2x), same renderer as where_screens.py. Run: python catch_screens.py [id ...]"""
import where_screens as w
R = "/works/2026-11-09-catch/"
DR = R + "app/app/src/main/res/drawable-nodpi/"
IMG = R + "mockups/r60-launch-review/img/"
CR = R + "app/app/src/main/assets/critters/"
n = w.n
SB = '<div class="sb"><b>9:41</b><b>82%</b></div>'
def felt(cls, inner, st="", s=True): return f'<div class="felt {cls}" style="{st}">{inner}{"<s></s>" if s else ""}</div>'
def btn(t, off=False, st=""): return felt("ib" + (" off" if off else ""), f"<b>{t}</b>", st)
def pill(t, st=""): return felt("ip", f"<b>{t}</b>", st)
def note(t, st=""): return f'<p class="dn" style="{st}">{t}</p>'
def card(name, line, sub, pic, foot, fluff=None, k=1.0):
    body = (f'<img src="{IMG}{pic}" style="height:158px">' if not fluff else
            f'<img src="{IMG}{pic}" style="height:142px"><svg width="26" height="20" viewBox="0 0 26 20"><path d="M2 10h18M13 3l8 7-8 7" fill="none" stroke="#3B2E22" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/></svg><img src="{IMG}{fluff}" style="height:138px">')
    return f'<div class="sc"><h3>{name}</h3>{f"<h4>{line}</h4>" if line else ""}<h5>{sub}</h5><div class="gr">{body}</div><div class="ft"><b>리얼뽑기</b><span>{foot}</span></div></div>'
YARD = f'<div class="yard"><i class="pano"></i></div>'
def after_card(btns, line="세 번 놓치고 네 번째에 뽑힘", ask=True, marks=""):
    return f'{YARD}<div class="veil"></div>{SB.replace("sb", "sb lt")}<div class="cc"><div class="felt rib"><b>새로 뽑았다!</b><s></s></div>{card("강아지 솜이를 뽑았다!", line, "2026.12.27 · 강아지", "dog-real.png", "찍으면 캡슐에 담겨요")}' + (f'{pill("한마디 듣기", "margin-top:12px")}<p class="lt" style="font-size:12px;margin-top:4px">사진 한 장을 보내서 받아 와요</p>' if ask else "") + f'{btns}</div>{marks}'
def page(inner): return f'<div class="bk"></div>{SB}<div class="pg0">{inner}</div>'
def tile(img, name, on=False, rep=False, empty=False):
    return felt("tl" + (" on" if on else ""), (f'<div class="em">미리보기 전</div>' if empty else f'<img src="{R}out/ai/{img}">') + f'<b>{name}</b>' + ('<small>신고</small>' if rep else ""))
def detail(panel, tail=True):
    return page(f'<div class="row">{pill("‹ 도감")}<span style="display:flex;gap:6px">{pill("☆", "padding:5px 11px")}{pill("자랑하기")}</span></div><div class="hero"><i></i><img src="{IMG}dog-real.png"></div><h1>솜이</h1><p class="dt">강아지 · No.3 · 2026.12.27 뽑음</p>{panel}' + ('<p class="lk2"><u>이름 바꾸기</u><u class="r">도감에서 지우기</u></p>' if tail else ""))
def make(band, b, nt, rep=False, empty=False, mark="", report=True, off=False):
    return felt("pn", f'<h2>펫으로 만들기</h2><div class="ts">{tile("white-dog-ai.jpg", "털뭉치", not empty and not rep, rep, empty)}{tile("white-dog-fig.jpg", "피규어", False, rep, empty)}</div>{band}{btn(b, off)}{note(nt)}' + ('<p class="dn" style="margin-top:2px"><u>그림·글 신고</u></p>' if report else "") + mark)
BAND = f'<div class="band"><span>이 모습으로 홈 화면을 걸어요</span><img src="{IMG}dog-fluff.png"></div>'
def paper(inner): return f'<div class="veil"></div><div class="felt pp">{inner}<s></s></div>'
LIST = '<div class="lst"><i></i><i></i><div>리얼뽑기<em class="sw"></em></div><i></i></div>'
def chat(pet): return f'''<div class="chat">{SB}<div class="ch"><b>엄마</b></div><p class="bl">저녁에 올 거야?</p><p class="br">응 7시쯤</p><p class="bl">그래 조심히 와~</p><div class="in">메시지 입력</div><div class="kb">{"".join("<div>" + "".join(f"<i>{c}</i>" for c in r) + "</div>" for r in ("ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔ", "ㅁㄴㅇㄹㅎㅗㅓㅏㅣ", "⇧ㅋㅌㅊㅍㅠㅜㅡ⌫"))}<div><i style="flex:1.5">!#1</i><i style="flex:5">한국어</i><i style="flex:1.5">↵</i></div></div>{pet}</div>'''
def nt(ico, t, b, act="", big=""): return f'<div class="nt"><div class="nh">{ico}리얼뽑기 · 지금</div><div class="row"><span><h6>{t}</h6><p>{b}</p></span>{big}</div>{act}</div>'
EYE = '<span class="ni" style="background:#8a8a8a"><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="2.4"><path d="M2 12s4-6 10-6 10 6 10 6-4 6-10 6S2 12 2 12z"/><circle cx="12" cy="12" r="2.6"/></svg></span>'
FL = '<span class="ni" style="background:#E0794A"><svg width="16" height="16" viewBox="0 0 24 24" fill="#fff"><path d="M5 10 6 4l4 3a10 10 0 0 1 4 0l4-3 1 6a7.5 7.5 0 1 1-14 0z"/></svg></span>'
def lock(x): return f'<div class="lk">{SB.replace("sb", "sb lt")}<div class="ck">9:41</div><div class="cd">12월 28일 월요일</div>{x}</div>'
def yard(night, seam=False, marks=""):
    old = night == "old"
    return f'<div class="yard big"><i class="pano" style="background-position-x:{"-2470px" if not old else "-2470px"}"></i><i style="position:absolute;inset:0;background:{"rgba(28,32,84,.55)" if old else "rgba(58,47,107,.30)"}"></i>' + ('' if old else '<i class="moon"></i>' + "".join(f'<i class="stz" style="left:{x}px;top:{y}px;width:{d}px;height:{d}px"></i>' for x, y, d in ((120, 90, 3), (180, 190, 2), (232, 118, 4), (330, 170, 3), (92, 236, 2), (296, 84, 2)))) + ('<i class="seam"></i>' if seam else "") + f'''<i class="rail"></i><img src="{DR}felt_claw.webp" style="left:150px;top:0;width:108px"><img src="{CR}bamtol/front.webp" style="left:64px;top:520px;width:74px"><img src="{CR}monggeul/front.webp" style="left:228px;top:560px;width:82px"><img src="{CR}dalsom/front.webp" style="left:300px;top:470px;width:56px"></div>{SB.replace("sb", "sb lt" if old else "sb lt")}<div class="row" style="position:absolute;left:14px;right:14px;top:34px">{pill("카메라 켜기")}{pill("도감 7")}</div><div style="position:absolute;left:16px;bottom:44px">{pill("끌어서 맞추고, 꾹!")}</div><img src="{DR}felt_button.webp" style="position:absolute;right:18px;bottom:44px;width:104px"><div style="position:absolute;right:44px;bottom:16px">{pill("집기", "padding:3px 14px")}</div>{marks}'''
def store(l1, l2, inner): return f'<div class="st"><h1>{l1}</h1><h1><mark>{l2}</mark></h1><div class="fr">{inner}</div></div>'

w.S = {
"b1": after_card(f'<div style="width:312px;margin-top:18px;display:grid;gap:8px;justify-items:center">{btn("자랑하기", st="width:100%")}<u class="lt" style="font-size:14px">계속 뽑기</u><span class="lt" style="font-size:13px;margin-top:4px">도감에 넣었어요 · 펫으로 만들 수 있어요 ›</span></div>', "혀 내밀고 웃다가 뽑힘", False, n(1, 336, 300) + n(2, 344, 626) + n(3, 352, 712)),
"a1a": after_card(f'<div style="width:312px;margin-top:14px;display:grid;gap:8px;justify-items:center">{btn("자랑하기", st="width:100%")}<u class="lt" style="font-size:14px">계속 뽑기</u><u class="lt" style="font-size:15px;margin-top:2px">펫으로 만들기 ›</u></div>'),
"a1b": after_card(f'<div style="width:312px;margin-top:14px;display:grid;gap:9px;justify-items:center">{btn("펫으로 만들기", st="width:100%")}<span style="display:flex;gap:16px;align-items:center">{pill("자랑하기")}<u class="lt" style="font-size:14px">계속 뽑기</u></span><span class="lt" style="font-size:12px">도감에 넣었어요</span></div>'),
"b2": detail(make("", "무료 미리보기를 다 썼어요", "사진으로 털뭉치·피규어 두 가지를 그려 볼게요", False, True, n(3, 304, 262) + n(4, 304, 306), False, True)),
"a2a": detail(make(BAND, "펫 만들기 · 첫 한 마리는 그냥", "다음부터 한 마리 700원 · 털뭉치·피규어 둘 다"), False),
"a2b": detail(make(note("고른 모습으로 홈 화면을 걸어요", "font-size:14px;color:#3B2E22"), "펫 만들기 · 첫 한 마리는 그냥", "다음부터 한 마리 700원 · 털뭉치·피규어 둘 다")),
"a2c": detail(make("", "펫 만들기 · 700원", "미리보기 없이 바로 만들어요 · 이 폰에 저장돼요", False, True)),
"b3k": chat(f'<img src="{IMG}dog-fluff.png" style="position:absolute;left:236px;top:726px;width:62px">' + n(1, 300, 716)),
"a3k": chat(""),
"a3a": detail(make("", "홈 화면에 데려가기", "솜이가 왔어요!")) + paper(f'<h2 style="font-size:22px">홈 화면에 데려갈게요</h2>{LIST}<p class="bd">다음 화면 목록에서 리얼뽑기를 찾아 켜 주세요. 돌아오면 바로 나와요.</p>{btn("허용하러 가기")}<p class="dn" style="font-size:14px"><u>나중에</u></p>'),
"a3b": detail(make("", "홈 화면에 데려가기", "솜이가 왔어요!")) + paper(f'<h2 style="font-size:22px">앱을 쓸 때는 숨어 있을까요?</h2><p class="bd">영상이나 키보드를 가리지 않게 홈 화면에서만 나와요. 목록에서 리얼뽑기를 한 번 더 켜 주세요.</p><p class="dn" style="text-align:left">맨 앞 앱 이름만 폰 안에서 봐요. 어디에도 보내지 않아요.</p>{LIST}{btn("홈 화면에서만 나오기")}<p class="dn" style="font-size:14px;color:#3B2E22"><u>어디서나 같이 있기</u></p>{note("이때는 옆 벽 위쪽에 붙어 있어요")}'),
"a3c": detail(make("", "지금 홈 화면에 있어요", "솜이가 왔어요!", off=True)) + paper(f'<div class="row" style="justify-content:flex-start;gap:14px"><img src="{IMG}dog-fluff.png" style="height:58px"><b style="font-size:18px">솜이가 홈 화면에 가 있어요</b></div><div style="text-align:right">{pill("홈으로 가기", "background-color:#F6C744;display:inline-flex")}</div>'),
"b4": lock(nt(EYE, "리얼뽑기", "녀석이 화면을 돌아다니는 중") + '<br>' + nt(EYE, "그림이 다 됐어요", "리얼뽑기를 열어 보세요")) + n(1, 4, 236) + n(2, 358, 300) + n(3, 358, 408),
"a4": lock(nt(FL, "리얼뽑기", "솜이가 나와 있어요", '<div class="act">펫 끄기</div>') + '<br>' + nt(FL, "솜이 털뭉치가 됐어요!", "눌러서 홈 화면에 데려가요", "", f'<img src="{R}out/ai/white-dog-ai.jpg" style="width:48px;height:48px;border-radius:50%">')),
"b5": yard("old", True, n(1, 214, 330) + n(2, 40, 200)),
"a5": yard("new"),
"b6": '<div class="solo">' + card("강아지 솜이를 뽑았다!", "혀 내밀고 웃다가 뽑힘", "2026.12.27 · 강아지", "dog-real.png", "찍으면 캡슐에 담겨요") + "</div>",
"a6": '<div class="solo">' + card("강아지 솜이", "세 번 놓치고 네 번째에 뽑힘", "2026.12.27 · 강아지", "dog-real.png", "우리 집 녀석이 털뭉치가 됐어요", "dog-fluff.png") + "</div>",
"a7": store("우리 집 강아지가", "털뭉치가 돼요", '<div class="zz">' + detail(make("", "홈 화면에 데려가기", "솜이가 왔어요!"), False) + "</div>"),
}
w.CSS = """*{box-sizing:border-box;margin:0}body{background:#fff;font-family:'Gowun Dodum',sans-serif;color:#3B2E22;word-break:keep-all}
.p{position:relative;width:411px;height:890px;overflow:hidden;margin:0 0 20px;font-size:14px;line-height:1.45;background:#B9DCF2}
b,h1,h2,h3{font-family:Jua,sans-serif;font-weight:400}s{text-decoration:none}
.sb{position:relative;z-index:2;height:30px;padding:0 24px;display:flex;justify-content:space-between;align-items:center;font-size:13px}.sb b{font-family:'Noto Sans KR';font-weight:600}.lt{color:#FFFAF0}
.felt{position:relative;background-color:#FFFAF0;background-image:url(%(DR)sfelt_tex.webp);background-size:180px;background-blend-mode:soft-light;box-shadow:0 2px 3px rgba(60,40,20,.22),inset 0 1px 1px rgba(255,255,255,.7)}.felt>s{position:absolute;inset:4px;border:1.4px dashed rgba(160,112,60,.62);border-radius:inherit;pointer-events:none}
.ib{height:50px;border-radius:25px;background-color:#F6C744;display:flex;align-items:center;justify-content:center;font-size:18px}.ib.off{background-color:#efe6d2;color:#9a8b79}
.ip{border-radius:18px;background-color:#FBF3E2;padding:5px 15px;font-size:15px;display:inline-flex;width:max-content}
.row{display:flex;justify-content:space-between;align-items:center}
.bk{position:absolute;inset:0;background:url(%(DR)sfelt_tex.webp) 0 0/180px,linear-gradient(#B9DCF2 37%%,#A9CF78 37%%);background-blend-mode:soft-light}.pg0{position:relative;padding:6px 16px;display:flex;flex-direction:column;gap:10px}
.hero{height:196px;position:relative;display:flex;justify-content:center;align-items:flex-end}.hero img{height:182px;position:relative}.hero i{position:absolute;bottom:-9px;width:152px;height:26px;border-radius:50%%;background:#E8CE9C;box-shadow:0 4px 0 #c9a96f}
.pg0 h1{font-size:34px;text-align:center;line-height:1.2;margin-top:8px}.dt{text-align:center;font-size:12.5px;color:#4d6b34;margin-top:-6px}
.pn{border-radius:22px;padding:15px 16px;display:flex;flex-direction:column;gap:10px}.pn h2{font-size:19px;text-align:center}.ts{display:grid;grid-template-columns:1fr 1fr;gap:10px}
.tl{border-radius:16px;padding:7px;text-align:center;background-color:#FBF3E2;font-size:15px}.tl.on{background-color:#FFE9A8}.tl img,.em{display:block;width:100%%;aspect-ratio:1.18;object-fit:cover;border-radius:11px;margin-bottom:4px;background:#F1E7D6}.em{display:grid;place-items:center;font-size:12px;color:#7A6A58}.tl small{display:block;font-size:11px;color:#7A6A58}
.dn{font-size:12px;color:#7A6A58;text-align:center;line-height:17px}.lk2{display:flex;justify-content:center;gap:26px;font-size:14px}.lk2 .r{color:#B3261E}
.band{height:76px;border-radius:16px;background:linear-gradient(#B9DCF2 66%%,#A9CF78 66%%);position:relative;overflow:hidden}.band span{position:absolute;left:12px;top:8px;font-size:12px}.band img{position:absolute;right:52px;bottom:14px;height:50px}
.veil{position:absolute;inset:0;background:rgba(29,21,15,.72);z-index:3}.sb.lt{z-index:4}.cc{position:absolute;inset:30px 0 0;z-index:4;display:flex;flex-direction:column;align-items:center;justify-content:center;padding-bottom:16px}
.rib{background-color:#E0794A;border-radius:12px;padding:5px 24px;color:#FFFAF0;font-size:26px;transform:rotate(-2deg);margin-bottom:14px}.rib s{border-color:rgba(255,240,220,.6)}
.sc{width:298px;height:372px;border-radius:18px;overflow:hidden;position:relative;background:linear-gradient(#9FD8FF,#BFE6FF 60%%,#D9F2C9 60%%,#C4E8AE);text-align:center;color:#24331F;font-family:'Noto Sans KR'}.sc h3{font:700 22px/1.2 'Noto Sans KR';padding-top:28px;text-shadow:0 2px 0 #fff}.sc h4{font-size:13px;font-weight:500;margin-top:5px}.sc h5{font-size:10px;font-weight:400;color:#5D6B57;margin-top:2px}
.gr{position:absolute;left:0;right:0;bottom:66px;display:flex;justify-content:center;align-items:flex-end;gap:6px}.gr svg{margin-bottom:52px}.ft{position:absolute;inset:auto 0 0;height:48px;background:#FFFDF6;border-top:2px solid #24331F;text-align:left;padding:5px 18px;display:grid}.ft b{font:700 15px/1.3 'Noto Sans KR'}.ft span{font-size:10.5px;color:#5D6B57}
.solo{height:100%%;display:grid;place-items:center;background:#efece4}.solo .sc{transform:scale(1.26)}
.yard{position:absolute;inset:0;overflow:hidden}.pano{position:absolute;inset:0;background:url(%(DR)sfelt_pano.webp) -900px 0/auto 100%%}.yard img{position:absolute}.rail{position:absolute;left:0;right:0;top:0;height:16px;background:linear-gradient(#d9a566,#b97f43)}.seam{position:absolute;left:205px;top:16px;bottom:0;width:1.5px;background:rgba(20,22,50,.75)}
.moon{position:absolute;left:12px;top:128px;width:74px;height:74px;border-radius:50%%;background:#FBF3E2;box-shadow:0 0 34px rgba(255,244,214,.55)}.moon:after{content:"";position:absolute;inset:5px;border:1.5px dashed rgba(59,46,34,.4);border-radius:50%%}.stz{position:absolute;border-radius:50%%;background:#FBF3E2}
.pp{position:absolute;inset:auto 0 0;z-index:4;border-radius:22px 22px 0 0;padding:22px 20px 24px;display:flex;flex-direction:column;gap:13px}.bd{font-size:15px;line-height:1.55}.lst{background:#EFE6D2;border-radius:14px;padding:12px;display:grid;gap:6px}.lst i{height:20px;border-radius:7px;background:linear-gradient(90deg,#d8cdb6 38%%,transparent 38%%),#fff;background-clip:content-box,border-box;padding:7px 12px}.lst div{height:34px;border-radius:8px;background:#F6C744;display:flex;align-items:center;justify-content:space-between;padding:0 12px;font:15px Jua}.sw{width:38px;height:21px;border-radius:11px;background:#8FBF5E;position:relative}.sw:after{content:"";position:absolute;right:2px;top:2px;width:17px;height:17px;border-radius:50%%;background:#fff}
.chat{position:absolute;inset:0;background:#b9cbd9;font-family:'Noto Sans KR'}.ch{padding:8px 20px 14px;font-size:17px}.ch b{font-family:inherit;font-weight:700}.bl,.br{width:max-content;border-radius:16px;padding:9px 13px;margin:8px 16px;background:#fff}.br{background:#FEE500;margin-left:auto}.in{position:absolute;left:0;right:0;top:566px;height:48px;background:#fff;color:#999;padding:13px 18px}.kb{position:absolute;inset:614px 0 0;background:#e3e6ea;padding:10px 5px;display:grid;gap:8px;align-content:start}.kb div{display:flex;gap:5px}.kb i{flex:1;height:46px;border-radius:7px;background:#fff;display:grid;place-items:center;font-style:normal;font-size:18px}
.lk{position:absolute;inset:0;background:linear-gradient(170deg,#7a98b5,#d8c3ad 70%%);color:#fff;font-family:'Noto Sans KR'}.ck{font-size:76px;font-weight:300;text-align:center;line-height:1;margin-top:36px}.cd{text-align:center;margin:8px 0 56px}.nt{margin:0 12px;background:#f7f5f1;color:#222;border-radius:24px;padding:13px 16px}.nh{font-size:12px;color:#666;display:flex;gap:7px;align-items:center;margin-bottom:5px}.ni{width:22px;height:22px;border-radius:50%%;display:grid;place-items:center}.nt h6{font-size:15px;font-weight:700}.act{font-weight:700;color:#b5521f;margin-top:10px}
.st{position:absolute;inset:0;background:#D7F0C4;text-align:center;padding-top:44px;color:#24331F}.st>h1{font:700 32px/1.45 'Noto Sans KR'}.st mark{background:#FFD24A;color:inherit;border-radius:10px;padding:0 12px}.fr{position:absolute;left:62px;top:168px;width:287px;height:800px;border:7px solid #24331F;border-radius:34px;overflow:hidden;background:#B9DCF2}.zz{width:411px;height:1100px;position:relative;transform:scale(.6643);transform-origin:0 0;text-align:left}
.n{position:absolute;width:26px;height:26px;border-radius:50%%;background:#D3171E;color:#fff;font:700 15px/26px 'Noto Sans KR';text-align:center;font-style:normal;z-index:9;box-shadow:0 0 0 2px #fff}""" % {"DR": DR}
w.NAME, w.WIDE = "catch", 411
if __name__ == "__main__": w.main()
