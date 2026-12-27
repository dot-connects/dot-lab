"""어디댔어 r60: before states redrawn from the code + the agreed after screens -> where/*.png (326x706 dp, 2x). Run: python where_screens.py [id ...]"""
import base64, json, pathlib, socket, subprocess, sys, tempfile, threading, time, urllib.request, http.server, socketserver
import websocket
HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parents[3]
RES = "/works/2026-11-02-parking-floor/app-v2/app/src/main/res/drawable-nodpi/"
FONT = "/works/2026-11-02-parking-floor/app-v2/app/src/main/assets/fonts/InterTight-Variable.ttf"
IC = {
 "mic": '<path d="M12 3.5a3 3 0 0 1 3 3V11a3 3 0 0 1-6 0V6.5a3 3 0 0 1 3-3zM6 11a6 6 0 0 0 12 0M12 17v3.5"/>',
 "note": '<path d="M6 3.5h8.5L18 7v13.5H6zM14.5 3.5V7H18M9 11h6M9 14.5h6M9 18h3.5"/>',
 "car": '<path d="M5 15.5l1.4-5.1A2 2 0 0 1 8.3 9h7.4a2 2 0 0 1 1.9 1.4l1.4 5.1M4 15.5h16v3H4zM6 18.5V20M18 18.5V20"/>',
 "bt": '<path d="M7.5 8l9 8-4.5 3.8V4.2L16.5 8l-9 8"/>', "play": '<path d="M8.5 5.8v12.4L18.3 12z"/>', "check": '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
 "dice": '<path d="M7 4h10a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3z"/><path d="M8.5 8.5h.01M15.5 8.5h.01M12 12h.01M8.5 15.5h.01M15.5 15.5h.01" stroke-width="2.6"/>',
 "gear": '<circle cx="12" cy="12" r="2.8"/><path d="M21 10v4l-2.5.4-.2.5 1.5 2-2.9 2.9-2-1.5-.5.2L14 21h-4l-.4-2.5-.5-.2-2 1.5-2.9-2.9 1.5-2-.2-.5L3 14v-4l2.5-.4.2-.5-1.5-2 2.9-2.9 2 1.5.5-.2L10 3h4l.4 2.5.5.2 2-1.5 2.9 2.9-1.5 2 .2.5z"/>',
 "people": '<circle cx="9" cy="9" r="3"/><path d="M3.5 19a5.5 5.5 0 0 1 11 0M15.5 6.4a3 3 0 0 1 0 5.4M17 14.2A5.5 5.5 0 0 1 20.5 19"/>',
 "lock": '<path d="M6.5 11h11v8.5h-11zM8.8 11V8.2a3.2 3.2 0 0 1 6.4 0V11"/>',
}
def ic(n, s=20, c="currentColor", w=1.8): return f'<svg width="{s}" height="{s}" viewBox="0 0 24 24" fill="none" stroke="{c}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round">{IC[n]}</svg>'
def car(n, w, h=None): return f'<img src="{RES}car_{n}.webp" style="width:{w}px;height:{h or round(w*.625)}px;object-fit:contain;display:block">'
SB = '<div class="sb"><b>14:36</b><b>82%</b></div>'
def prog(n, on): return '<div class="prog">' + "".join(f'<i class="{"on" if i < on else ""}"></i>' for i in range(n)) + "</div>"
def btn(t, k="acc", lead="", st=""): return f'<div class="btn {k}" style="{st}">{lead}{t}</div>'
def mic(s=84, off=False): return f'<div class="mic{" off" if off else ""}" style="width:{s}px;height:{s}px">{ic("mic", round(s*.36), "#65635F" if off else "#fff", 2)}</div>'
def big(a, b, s=64): return f'<div class="big"><b style="font-size:{s}px">{a}</b><b style="font-size:{s//2}px">{b}</b></div>'
def pill(t, on=False, st=""): return f'<span class="pill{" on" if on else ""}" style="{st}">{t}</span>'
def n(k, x, y): return f'<em class="n" style="left:{x}px;top:{y}px">{k}</em>'
SW = [("#FF6A13", 1), ("#9FB49A", 0), ("#9DB6CF", 0), ("#F2D279", 0)]
def swatches(): return '<div class="sws">' + "".join(f'<i class="{"sel" if s else ""}" style="background:linear-gradient({c if s else "#F1E8DA"} 50%,{"#F1E8DA" if s else c} 50%)"></i>' for c, s in SW) + f'<span class="dice">{ic("dice", 24, "#fff")}</span></div>'
def field(k, v, ph=False): return f'<div class="card f"><small>{k}</small><div class="v{" ph" if ph else ""}">{v}</div></div>'
def home_card(name, a, b, who, when, badge, kind="ok", lines="", c="sedan_cream", plate=True):
    return f'''<div class="card"><div class="row"><small class="nm">{name}</small><span class="bdg {kind}">{badge}</span></div>
<div class="row" style="align-items:flex-end">{big(a, b)}{car(c, 116)}</div><div class="who"><b>{who}</b> {when}</div>{lines}
<div class="row" style="justify-content:flex-start;gap:6px;margin-top:10px"><span class="mc">{ic("mic", 20, "#FF6A13", 2)}</span>{f'<span class="pl">{ic("car", 18)}12가 3456</span>' if plate else ""}</div></div>'''
def line(i, t, tr=""): return f'<div class="ln">{ic(i, 16, "#65635F")}<span>{t}</span>{tr}</div>'
def dock(name, tail): return f'<div class="dock">{mic()}<p>{name}{tail}</p></div>'
def sheet(inner, st=""): return f'<div class="dim"></div><div class="sheet" style="{st}"><u></u>{inner}</div>'
def scr(inner, foot="", sb=SB): return f'{sb}<div class="body">{inner}</div>' + (f'<div class="foot">{foot}</div>' if foot else "")
TOP = f'<div class="top"><img src="{RES}brand.jpg"><h2>어디댔어</h2><span class="gear">{ic("gear", 20)}</span></div>'
DOT = '<div class="dl"><i></i>지하에서도 알아듣게 음성 파일 받는 중</div>'
WAVE = '<div class="wave">' + "".join(f'<i style="height:{h}px"></i>' for h in (30, 14, 22, 36, 18, 28, 12, 38, 24, 16, 32, 20, 10, 34, 22, 38, 14, 26)) + "</div>"
ADICON = f'<div class="adi">{ic("car", 32)}</div>'
def ad(title, sub, button, off, cancel): return sheet(f'<div class="ad">{ADICON}<h3>{title}</h3><p>{sub}</p>{btn(button, "dis" if off else "acc", "" if off else ic("play", 16, "#1A0F06", 2.2))}<div class="cx" style="{cancel}">취소</div></div>', "background:#F6F5F2")
def notif(t, b, when="지금", old=False): return f'<div class="nt"><div class="nh"><span class="ni">{ic("car", 13, "#fff", 2)}</span>어디댔어 · {when}</div><h4>{t}</h4><p>{b}</p></div>'
def lock(items, label=""): return f'<div class="lk"><div class="ck">14:36</div><div class="dt">12월 28일 월요일</div>{"".join(items)}</div>'
WG = f'''<div class="wg"><div><b class="fl">B2</b><span><b>흰 차</b><br>C 37<br><small>아빠 14:32</small></span>{car("sedan_cream", 74)}</div><div><b class="fl g">B1</b><span><b>회색 차</b><br>A 12<br><small>엄마 어제 21:03</small></span>{car("suv_grey", 74)}</div></div>'''

S = {
# ---------------- before (states the shot tests do not cover, drawn from the code)
"b1a": scr(prog(4, 3) + '<h1>어느 차예요?</h1><div class="card" style="padding:14px 12px 16px"><div class="hide">잠긴 차 숨기기</div><div class="cs"><s>‹</s><span style="filter:grayscale(1);opacity:.45">' + car("luxury_white", 180) + '</span><s>›</s><span class="lockp">잠긴 모양</span></div>' + swatches() + '</div>' + btn("광고 보고 이 모양 열기", "acc", ic("play", 16, "#1A0F06", 2.2)) + field("별명", "흰 차", True) + n(1, 218, 116) + n(2, 268, 330) + n(4, 268, 402), btn("다음", "dis") + btn("다음에 하기", "ol") + n(3, 268, 14)),
"b1b": scr(prog(4, 4) + '<h1>한번 말해 보세요</h1><p class="sub">주차장에 가기 전에 여기서 한 번만요. "지하 2층 C37"처럼 말하면 돼요.</p><div class="card ck2"><div><span>마이크 권한</span><small>아직이에요</small><b>허용</b></div><div><span>한국어 음성팩</span><small>없어요</small><b>지금 받기</b></div></div><p class="sm">말소리는 폰 안에서 글자로 바꿔요. 음성팩을 못 받았거나 잘 안 들리면 층·구역을 손으로 골라 넣을 수 있어요.</p>' + n(1, 176, 224), f'<div class="row" style="justify-content:flex-start;gap:12px">{mic(60)}<span class="sub">말해 보기</span></div>' + btn("위젯 놓고 끝내기") + btn("끝내기", "ol") + n(2, 60, 4)),
"b6": scr(TOP + home_card("흰 차", "B2", "C 37", "아빠", "오늘 14:32", "2시간 4분째"), "") + ad("두 번째 차를 추가할까요?", "짧은 광고 하나 보면 바로 추가돼요.", "광고 불러오는 중…", True, "opacity:.35") + n(1, 192, 659),
"b5": lock([notif("어디댔어", "아빠가 흰 차를 댔어요 · B2 · C 37 · 엘리베이터 옆", "4분 전")]) + n(1, 104, 264) + n(2, 286, 308) + '<p class="cap">아빠가 B3으로 고쳤는데도<br>엄마 폰에는 B2 그대로</p>' + n(3, 256, 372),
"b3a": '<div class="under">' + scr(TOP + home_card("흰 차", "B2", "C 37", "아빠", "오늘 14:32", "2시간 4분째")) + '</div>' + sheet(f'<div class="row" style="gap:8px;min-height:30px">{car("sedan_cream", 34)}<span style="font-size:14px"><b>흰 차</b>에 저장</span><span class="tm">0:03</span></div><div class="hr">엘리베이터 옆에 댔어</div><div class="row" style="gap:12px">{WAVE}<span style="text-align:right;margin-left:auto;white-space:nowrap"><b style="font-size:15px">정지</b><br><small class="mu" style="font-size:12px">말이 끝나면 저장돼요</small></span><span class="stop"><i></i></span></div>') + n(1, 292, 474),
# ---------------- after
"a1a": scr(prog(2, 1) + '<h1>어느 차예요?</h1><div class="card" style="padding:14px 12px 14px"><div class="cs" style="height:130px"><s>‹</s>' + car("sedan_cream", 190) + '<s>›</s></div>' + swatches() + '</div>' + field("별명", "내 차") + f'<div class="card row" style="justify-content:flex-start;gap:12px;padding:11px 16px"><span class="rd">{ic("bt", 22)}</span><span><b style="font-size:15px;font-weight:600">차 블루투스 연결</b><br><small class="mu">내리면 "어디에 댔어요?" 하고 물어봐요</small></span></div>' + DOT, btn("다음") + btn("다음에 하기", "ol") + '<p class="ft">차는 나중에 더 넣을 수 있어요</p>'),
"a1b": scr(prog(2, 2) + '<h1>한번 말해 보세요</h1><p class="sub">"지하 2층 C37"처럼 말하면 돼요.</p><div class="ctr">' + mic(84, True) + '<b>음성 파일 받는 중이에요</b><small class="mu">다 받으면 바로 말할 수 있어요</small></div>', btn("건너뛰기", "ol") + '<p class="ft">말소리는 폰 밖으로 나가지 않아요</p>'),
"a1c": scr(prog(2, 2) + '<h1>한번 말해 보세요</h1><p class="sub">"지하 2층 C37"처럼 말하면 돼요.</p><div class="card" style="padding:14px 16px 16px"><small class="mu">이렇게 들렸어요 · "지하 2층 C 37"</small>' + big("B2", "C 37") + f'<div class="okl">{ic("check", 16, "#327D47", 2.6)}잘 들려요</div></div><div class="ctr">' + mic(84) + '<small class="mu" style="font-size:13.5px">다시 말해 보기</small></div>', btn("저장하고 시작") + btn("그냥 시작", "ol") + '<p class="ft">말소리는 폰 밖으로 나가지 않아요</p>'),
"a2": scr(TOP + '<div class="card st"><b>홈 화면에 놓을까요?</b><small class="mu">앱을 안 열어도 자리가 보여요</small><div class="two">' + btn("놓기", "fg h44") + btn("나중에", "ol h44") + '</div></div>' + home_card("흰 차", "B2", "C 37", "아빠", "오늘 14:32", "2시간 4분째", "ok", line("note", "엘리베이터 옆, 3번 출구 쪽") + line("bt", "내릴 때 물어봐 드릴까요?", '<b style="margin-left:auto">연결</b><small class="mu" style="font-size:13px">괜찮아요</small>').replace('class="ln"', 'class="ln q"')) + home_card("회색 차", "B4", "A 12", "엄마", "어제 19:05", "엄마 운행 중", "mu2", "", "suv_grey", False), "") + dock("<b>흰 차</b>", "에 저장"),
"a3a": '<div class="under">' + scr(TOP + home_card("흰 차", "B2", "C 37", "아빠", "오늘 14:32", "2시간 4분째")) + '</div>' + sheet(f'<div class="row" style="gap:8px;min-height:44px">{car("sedan_cream", 34)}<span style="font-size:14px"><b>흰 차</b>에 저장</span><span class="tm">0:03</span>{pill("취소", st="font-weight:600;font-size:14px")}</div><div class="hr">지하 2층 C 37 <i>엘리베이터</i></div><div class="row" style="gap:12px">{WAVE}<span style="text-align:right;margin-left:auto;white-space:nowrap"><b style="font-size:15px">정지</b><br><small class="mu" style="font-size:12px">말이 끝나면 저장돼요</small></span><span class="stop"><i></i></span></div>'),
"a3c": '<div class="under">' + scr(TOP + home_card("흰 차", "B2", "C 37", "아빠", "오늘 14:32", "2시간 4분째")) + '</div>' + sheet(f'<div class="row" style="justify-content:flex-start;gap:8px">{ic("check", 20, "#327D47", 2.8)}<b style="font-size:17px">메모로 저장했어요</b></div><div class="hd">엘리베이터 옆에 댔어</div><div class="bx"><b style="font-size:14.5px">어느 층이에요?</b><div class="ps">' + "".join(pill(x) for x in ("B1", "B2", "B3", "B4", "1층", "다른 층")) + f'</div></div><div class="okl mu">{ic("check", 16, "#327D47", 2.6)}그룹에 보냈어요</div><div class="bx row"><b style="font-size:14.5px">되돌리기</b><small class="mu" style="font-size:13.5px">앞 자리로 돌아가요</small></div><div class="three">{btn("다시 말하기", "sf")}{btn("사진", "sf")}{btn("확인", "sf")}</div>'),
"a4": '<div class="under">' + scr(TOP + home_card("흰 차", "B2", "C 37", "아빠", "오늘 14:32", "2시간 4분째")) + '</div>' + sheet(f'<div class="row"><span><b style="font-size:17px">고치기</b><br><small class="mu" style="font-size:13.5px">바꿀 곳을 골라 주세요</small></span>{pill("닫기", st="font-weight:600;font-size:14px")}</div><div><small class="mu" style="font-size:12.5px">층</small><div class="ps">{pill("B1")}{pill("B2", True)}{pill("B3")}{pill("B4")}{pill("1층")}{pill("다른 층 ▾")}</div></div><div class="two"><div class="cell"><small>구역</small><b>C</b><s>⌄</s></div><div class="cell"><small>번호</small><b>37</b></div></div><div class="bx row" style="justify-content:flex-start;gap:8px;height:44px;padding:0 14px">{ic("note", 16, "#65635F")}<small class="mu" style="font-size:14px">메모 (엘리베이터 옆)</small></div>{btn("B2 C 37 저장")}{btn("다시 말하기", "ol", ic("mic", 18, "#FF6A13", 2))}'),
"a5a": lock([notif("B2 C 37 · 흰 차", "아빠가 댔어요 · 엘리베이터 옆")]) + '<p class="cap">댔을 때 (소리는 지금처럼)</p>',
"a5b": lock([notif("B3 C 37 · 흰 차", "아빠가 고쳤어요 · 엘리베이터 옆", "4분 전")]) + '<p class="cap">고치면 같은 알림이<br>소리 없이 바뀌어요<br><br>되돌리면 사라져요</p>',
"a6a": scr(TOP + home_card("흰 차", "B2", "C 37", "아빠", "오늘 14:32", "2시간 4분째"), "") + ad("두 번째 차를 추가할까요?", "짧은 광고 하나 보면 추가할 수 있어요.", "광고 불러오는 중…", True, "color:#161616;font-weight:600"),
"a6b": scr('<div class="top"><span style="font-size:24px">‹</span><h2 style="margin-left:2px">차 넣기</h2></div><div class="card" style="padding:14px 12px"><div class="cs" style="height:130px"><s>‹</s>' + car("hatch_cream", 190) + '<s>›</s></div>' + swatches() + '</div>' + field("별명", "내 차 2") + field("차량번호 (선택)", "12가 3456", True), btn("저장")) + '<div class="toast">이번엔 광고 없이 열었어요</div>',
"a6c": scr(TOP + home_card("흰 차", "B2", "C 37", "아빠", "오늘 14:32", "2시간 4분째"), "") + ad("두 번째 차를 추가할까요?", "지금은 광고가 없어요. 잠시 뒤에 다시 해 주세요.", "다시 해 보기", False, "color:#161616;font-weight:600"),
"a7a": scr(f'<div class="jn"><img src="{RES}brand.jpg"><h1>그룹 초대를 받았어요</h1><b style="font-size:18px;font-weight:600">민지네 가족 · 3명</b><p class="sub">들어가면 그룹 차의 주차 자리가<br>이 폰 위젯에도 보여요</p><div><small class="mu">그룹에 보일 내 이름</small><div class="ps" style="justify-content:center">' + pill("아빠") + pill("엄마", True) + pill("딸") + pill("아들") + pill("직접 쓰기") + '</div></div>' + btn("들어가기", st="width:100%") + '<small class="mu">내 위치는 공유되지 않아요. 차 자리만 보여요</small></div>'),
"a7b": scr(f'<div class="jn">{WG}<h1 style="margin-top:4px">홈 화면에 놓으면<br>끝이에요</h1><p class="sub">가족이 차를 대면 여기에 바로 떠요</p><small class="mu">흰 차 · 회색 차를 같이 봐요</small></div>', btn("홈 화면에 놓기") + btn("나중에", "ol")),
}
CSS = """@font-face{font-family:IT;src:url(%s);font-weight:100 900}
*{box-sizing:border-box;margin:0}body{background:#fff;font-family:IT,'Noto Sans KR',sans-serif;color:#161616;-webkit-font-smoothing:antialiased;letter-spacing:-.01em}
.p{position:relative;width:326px;height:706px;overflow:hidden;background:#E9E7E3;display:flex;flex-direction:column;margin:0 0 20px;font-size:14px;line-height:1.5;word-break:keep-all}
.sb{height:30px;padding:0 22px;display:flex;justify-content:space-between;align-items:center;font-size:12.5px;flex:none}.sb b{font-weight:600}
.body{padding:6px 16px 0;display:flex;flex-direction:column;gap:12px;flex:1;min-height:0;position:relative}.foot{padding:12px 16px 16px;display:flex;flex-direction:column;gap:10px;position:relative;background:#E9E7E3}
.prog{display:flex;gap:6px}.prog i{flex:1;height:4px;border-radius:2px;background:#D5D2CC}.prog .on{background:#161616}
h1{font-size:26px;font-weight:800;line-height:1.3;letter-spacing:-.02em}h2{font-size:22px;font-weight:800;letter-spacing:-.02em}
.card{background:linear-gradient(rgba(255,255,255,.5),transparent 40%%),#F6F5F2;border-radius:22px;padding:14px 16px;box-shadow:0 1px 3px rgba(0,0,0,.08)}
.row{display:flex;align-items:center;justify-content:space-between}.mu{color:#65635F}small{font-size:13px}.sub{font-size:15px;color:#65635F;line-height:1.55}.sm,.ft{font-size:13px;color:#65635F}.ft{text-align:center}
.btn{height:52px;border-radius:26px;display:flex;align-items:center;justify-content:center;gap:8px;font-size:15.5px;font-weight:600;flex:none}.acc{background:#FF6A13;color:#1A0F06}.ol{border:1.5px solid #D5D2CC}.dis{background:#D5D2CC;color:#8b8882}.fg{background:#161616;color:#F6F5F2}.h44{height:44px;font-size:13.5px}.sf{background:#F6F5F2;height:48px;font-size:14px}
.mic{border-radius:50%%;background:#FF6A13;display:grid;place-items:center;box-shadow:0 6px 16px rgba(255,106,19,.3);flex:none}.mic.off{background:#D5D2CC;box-shadow:none}
.big{display:flex;align-items:baseline;gap:9px;line-height:1.08;letter-spacing:-.045em}.big b{font-weight:900;white-space:nowrap}.big b+b{font-weight:800}
.pill{display:inline-flex;align-items:center;height:44px;padding:0 14px;border-radius:22px;background:#F6F5F2;font-size:13.5px;font-weight:600;white-space:nowrap}.pill.on{background:#161616;color:#F6F5F2}.bx .pill{background:#E9E7E3}
.ps{display:flex;flex-wrap:wrap;gap:6px;margin-top:6px}
.sws{display:flex;gap:9px;align-items:center;margin-top:10px;padding:0 6px}.sws i{width:30px;height:30px;border-radius:50%%;border:1px solid rgba(0,0,0,.12)}.sws .sel{outline:2px solid #161616;outline-offset:2px}.dice{margin-left:auto;width:52px;height:52px;border-radius:16px;background:#161616;display:grid;place-items:center}
.cs{display:flex;align-items:center;justify-content:space-between;height:122px;position:relative}.cs s{text-decoration:none;width:32px;height:32px;border-radius:50%%;background:#E9E7E3;display:grid;place-items:center;font-size:18px}
.lockp{position:absolute;left:50%%;top:50%%;transform:translate(-50%%,-50%%);background:#161616;color:#fff;border-radius:16px;padding:5px 12px;font-size:13px;font-weight:600}.hide{text-align:right;font-size:12.5px;color:#65635F}
.f small{color:#65635F}.f .v{font-size:20px;font-weight:600;border-bottom:2px solid #161616;padding:2px 0 4px}.f .ph{color:#aaa79f;font-weight:400}
.rd{width:44px;height:44px;border-radius:50%%;background:#E9E7E3;display:grid;place-items:center;flex:none}.dl{font-size:13px;color:#327D47;display:flex;align-items:center;gap:8px}.dl i{width:9px;height:9px;border-radius:50%%;background:#327D47}
.ctr{flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:4px}.ctr .mic{margin-bottom:10px}.ctr b{font-size:14.5px;font-weight:600}
.okl{display:flex;gap:6px;align-items:center;font-size:14px;font-weight:600;color:#327D47}.okl.mu{color:#65635F;font-weight:400}
.ck2{padding:4px 16px}.ck2 div{display:flex;align-items:center;gap:8px;height:50px;font-size:14.5px}.ck2 div+div{border-top:1px solid #D5D2CC}.ck2 small{margin-left:auto;color:#65635F}
.top{display:flex;align-items:center;gap:10px;height:40px;flex:none}.top img{width:34px;height:34px;border-radius:10px}.gear{margin-left:auto;width:40px;height:40px;border-radius:50%%;background:#F6F5F2;display:grid;place-items:center}
.nm{font-size:13.5px;color:#65635F}.bdg{font-size:12px;font-weight:600;color:#fff;background:#327D47;border-radius:11px;padding:2px 8px}.mu2{background:#65635F}.who{font-size:14.5px;color:#65635F}.who b{color:#161616}
.ln{display:flex;align-items:center;gap:8px;background:#E9E7E3;border-radius:10px;padding:7px 10px;font-size:13.5px;margin-top:8px}.ln.q{height:48px;border-radius:12px;gap:6px;letter-spacing:-.03em}.ln.q b{margin-right:6px}
.mc{width:44px;height:44px;border-radius:50%%;background:#E9E7E3;display:grid;place-items:center}.pl{height:44px;border-radius:22px;background:#E9E7E3;display:flex;align-items:center;gap:8px;padding:0 14px;font-size:13px}
.dock{position:absolute;inset:auto 0 0;background:#E9E7E3;display:flex;flex-direction:column;align-items:center;gap:10px;padding:10px 0 16px;font-size:13.5px}.st{display:grid;padding:12px 16px 14px}.st>b{font-size:15px}.two{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:8px}.three{display:grid;grid-template-columns:1.25fr .8fr .8fr;gap:8px}
.under{position:absolute;inset:0;display:flex;flex-direction:column}.dim{position:absolute;inset:0;background:rgba(20,18,15,.5)}.sheet{position:absolute;inset:auto 0 0;background:#E9E7E3;border-radius:26px 26px 0 0;padding:26px 16px 18px;display:flex;flex-direction:column;gap:12px}.sheet>u{position:absolute;left:50%%;top:9px;margin-left:-20px;width:40px;height:5px;border-radius:3px;background:#bdbab3}
.sheet .two{margin:0}.tm{margin-left:auto;font-size:13px;font-weight:600;color:#65635F}.hr{font-size:24px;font-weight:700;min-height:64px;line-height:1.35}.hr i{font-style:normal;color:#858279}.hd{font-size:20px;font-weight:700}
.wave{display:flex;align-items:center;gap:3px;height:40px}.wave i{width:3px;border-radius:2px;background:#FF6A13}.stop{width:62px;height:62px;border-radius:50%%;border:4px solid #FF6A13;border-left-color:#D5D2CC;display:grid;place-items:center;flex:none}.stop i{width:46px;height:46px;border-radius:50%%;background:#FF6A13;display:grid;place-items:center}.stop i:after{content:"";width:16px;height:16px;border-radius:4px;background:#1A0F06}
.bx{background:#F6F5F2;border-radius:16px;padding:10px 14px}.bx.row{min-height:44px}.cell{background:#F6F5F2;border-radius:16px;padding:8px 14px;position:relative;display:grid}.cell small{color:#65635F;font-size:12.5px}.cell b{font-size:18px;font-weight:800}.cell s{position:absolute;right:14px;bottom:12px;text-decoration:none}
.ad{display:flex;flex-direction:column;align-items:center;gap:9px;text-align:center}.ad h3{font-size:20px;font-weight:800}.ad p{font-size:15px;color:#65635F}.ad .btn{width:100%%;margin-top:6px}.adi{width:64px;height:64px;border-radius:50%%;background:#E9E7E3;display:grid;place-items:center}.cx{height:36px;display:grid;place-items:center;font-size:15px;font-weight:500;color:#65635F}
.lk{position:absolute;inset:0;background:linear-gradient(170deg,#6f8aa0,#c3b7a6 60%%,#8d7f72);color:#fff;padding:64px 12px 0}.ck{font-size:64px;font-weight:300;text-align:center;line-height:1}.dt{text-align:center;font-size:15px;margin:8px 0 70px}
.nt{background:#F6F5F2;color:#161616;border-radius:22px;padding:12px 16px 14px}.nh{display:flex;gap:7px;align-items:center;font-size:12px;color:#65635F}.ni{width:20px;height:20px;border-radius:50%%;background:#FF6A13;display:grid;place-items:center}.nt h4{font-size:15.5px;font-weight:700;margin-top:4px}.nt p{font-size:14px}
.cap{position:absolute;left:0;right:0;top:350px;text-align:center;color:#fff;font-size:15px;font-weight:600;text-shadow:0 1px 4px rgba(0,0,0,.45)}
.toast{position:absolute;left:24px;right:24px;bottom:92px;background:#161616;color:#fff;border-radius:14px;padding:12px;text-align:center;font-size:14px;font-weight:500}
.jn{flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:14px;text-align:center}.jn>img{width:80px;height:80px;border-radius:22px}.jn h1{font-size:25px}
.wg{width:100%%;background:#F6F5F2;border-radius:22px;padding:6px 14px;text-align:left;box-shadow:0 8px 24px rgba(0,0,0,.14)}.wg>div{display:flex;align-items:center;gap:10px;height:84px;font-size:13px;line-height:1.35}.wg>div+div{border-top:1px solid #D5D2CC}.wg img{margin-left:auto}.wg small{font-size:12px;color:#65635F}.fl{font-size:42px;font-weight:900;letter-spacing:-.05em;width:62px}.fl.g{color:#161616}
.n{position:absolute;width:22px;height:22px;border-radius:50%%;background:#D3171E;color:#fff;font:700 13px/22px IT;text-align:center;font-style:normal;z-index:5;box-shadow:0 0 0 2px #fff}""" % FONT

class Q(http.server.SimpleHTTPRequestHandler):
    def __init__(s, *a, **k): super().__init__(*a, directory=str(ROOT), **k)
    def log_message(s, *a): pass

NAME, WIDE = "where", 326
def main() -> None:
    ids = sys.argv[1:] or list(S)
    (HERE / f"{NAME}.src.html").write_text('<!doctype html><meta charset=utf-8><link rel=stylesheet href="https://fonts.googleapis.com/css2?family=Noto+Sans+KR:wght@300..900&family=Jua&family=Gowun+Dodum&display=block"><style>' + CSS + "</style>" + "".join(f'<div class=p id={k}>{S[k]}</div>' for k in ids), encoding="utf-8")
    srv = socketserver.ThreadingTCPServer(("127.0.0.1", 0), Q); threading.Thread(target=srv.serve_forever, daemon=True).start()
    s = socket.socket(); s.bind(("127.0.0.1", 0)); port = s.getsockname()[1]; s.close()
    ch = subprocess.Popen([r"C:\Program Files\Google\Chrome\Application\chrome.exe", "--headless=new", f"--remote-debugging-port={port}", "--remote-allow-origins=*", "--no-first-run", "--disable-gpu", "--hide-scrollbars", f"--user-data-dir={tempfile.mkdtemp()}", "about:blank"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        for _ in range(80):
            try: tabs = json.load(urllib.request.urlopen(f"http://127.0.0.1:{port}/json")); break
            except Exception: time.sleep(.5)
        ws = websocket.create_connection([t for t in tabs if t["type"] == "page"][0]["webSocketDebuggerUrl"], timeout=120); c = [0]
        def cmd(m, **k):
            c[0] += 1; ws.send(json.dumps({"id": c[0], "method": m, "params": k}))
            while True:
                r = json.loads(ws.recv())
                if r.get("id") == c[0]: return r.get("result", r)
        ev = lambda e: cmd("Runtime.evaluate", expression=e, returnByValue=True, awaitPromise=True)["result"].get("value")
        cmd("Page.enable"); cmd("Emulation.setDeviceMetricsOverride", width=WIDE, height=900, deviceScaleFactor=2, mobile=False)
        cmd("Page.navigate", url=f"http://127.0.0.1:{srv.server_address[1]}/works/2026-11-09-catch/mockups/r60-launch-review/{NAME}.src.html"); time.sleep(3)
        ev("document.fonts.ready.then(()=>1)"); time.sleep(1)
        print("broken", ev("JSON.stringify([...document.images].filter(i=>!i.naturalWidth).map(i=>i.src))"))
        print("over", ev("""JSON.stringify([...document.querySelectorAll('.p')].flatMap(p=>{const q=p.getBoundingClientRect(),b=p.querySelector(':scope>.body'),f=p.querySelector(':scope>.foot'),o=[];if(b&&f&&b.lastElementChild&&[...b.children].some(e=>!e.matches('.n')&&e.getBoundingClientRect().bottom>f.getBoundingClientRect().top+1))o.push(p.id+' body under foot');for(const e of p.querySelectorAll('span,b,small,p,h1,h3,h4,.btn'))if(e.scrollWidth>e.clientWidth+1&&getComputedStyle(e).display!='inline'||e.getBoundingClientRect().right>q.right-6)o.push(p.id+':'+e.textContent.slice(0,16));return o}))"""))
        for k in ids:
            r = json.loads(ev(f"(()=>{{const r=document.getElementById('{k}').getBoundingClientRect();return JSON.stringify([r.x+scrollX,r.y+scrollY,r.width,r.height])}})()"))
            d = cmd("Page.captureScreenshot", format="png", captureBeyondViewport=True, clip=dict(x=r[0], y=r[1], width=r[2], height=r[3], scale=1))
            (HERE / NAME / f"{k}.png").write_bytes(base64.b64decode(d["data"]))
    finally:
        subprocess.run(["taskkill", "/F", "/T", "/PID", str(ch.pid)], capture_output=True); srv.shutdown()
if __name__ == "__main__": main()
