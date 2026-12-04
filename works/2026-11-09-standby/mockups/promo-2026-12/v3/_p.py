import io, re
p = io.open("draft.py", encoding="utf-8").read()


def rep(a, b):
    global p
    assert a in p, a[:70]
    p = p.replace(a, b)


a = p.index("CUTS = ["); b = p.index("WALL12 = [")
p = p[:a] + '''CUTS = [("c01", "0초 · 이미 꽂힌 채로 시작, 바로 켜진다"), ("c02", "3초 · 박자마다 시계가 바뀐다"), ("c03", "5초 · 색이 겹치지 않게 이어진다"), ("c04", "7초 · 시계 벽"),
        ("c05", "10초 · 카드 화면 — 두 줄만 크게"), ("c06", "11초 · 넘길 때마다 다른 카드 조합"), ("c07", "13초 · 같은 시계의 색이 바뀌고"), ("c08", "15초 · 글꼴이 바뀌고"),
        ("c09", "17초 · 테마가 바뀐다 + 새 설정 화면"), ("c10", "19초 · 받침 위에서 세로로"), ("c11", "20초 · 폴드"), ("c11b", "21초 · 플립"),
        ("c12", "23초 · 불을 끄면 밤 화면"), ("c13", "25초 · 펼치면 무드등"), ("c14", "28초 · 이름 + 테스터 모집 (4초 넘게)")]
''' + p[b:]
rep('WALL12 = ["sticker", "rsq", "glass", "mod", "big", "digital", "fade", "block", "split", "lcd", "cal", "relief", "flip", "photos", "rdig", "analog"]',
    'WALL12 = ["sticker", "rsq", "glass", "mod", "big", "digital", "fade", "flip", "split", "lcd", "analog", "relief", "wall", "rdig", "daybar", "dot"]')
rep('<div style="font-size:5.4cqw;color:var(--sub);font-weight:600">충전할 때 켜지는 시계가</div>', '<div style="font-size:7cqw;color:var(--navy);font-weight:800">충전할 때 켜지는 시계가</div>')
rep('<div style="position:absolute;left:10cqw;right:10cqw;top:58cqw;', '<div style="position:absolute;left:7cqw;right:7cqw;top:56cqw;')
# store frames: a low disc instead of the monitor-like neck, bigger subtitle, no numbers
rep(".cut img,.one img{{", ".rig::before{{display:none}}.rig::after{{width:58%;height:calc(var(--w)*.024cqw);margin-top:calc(var(--w)*-.006cqw);background:linear-gradient(#fff,#d6cfc1);box-shadow:0 calc(var(--w)*.012cqw) calc(var(--w)*.05cqw) rgba(27,34,56,.28)}}.rig.tall::after{{width:96%}}\n.cut img,.one img{{")
rep("""f'<div class="fr ss {"dusk" if dusk else "day"}"><div class="no">0{n} / 08</div><div class="t" style="top:3.6cqw;font-size:4.6cqw">{title}</div>'""",
    """f'<div class="fr ss {"dusk" if dusk else "day"}"><div class="t" style="top:3.2cqw;font-size:4.6cqw">{title}</div>'""")
rep("""f'<div class="t" style="top:10cqw;font-size:2.1cqw;font-weight:500;color:{subc}">{sub}</div>{body}</div>')""",
    """f'<div class="t" style="top:9.6cqw;font-size:3.2cqw;font-weight:500;color:{subc}">{sub}</div>{body}</div>')""")
p = p.replace('"top:16.5cqw", "cx"', '"top:18.6cqw", "cx"').replace("top:14.6cqw;display:grid", "top:16.4cqw;display:grid").replace("top:14.8cqw;display:grid", "top:17cqw;display:grid")
p = p.replace("gap:2.2cqw 2cqw", "gap:1.9cqw 2cqw").replace("gap:2.4cqw 3cqw", "gap:2cqw 3cqw")
rep('"bigdate": H + "calendar-bigdate-board-fold-cover-land.png",', '"bigdate": H + "calendar-bigdate-board-fold-cover-land.png", "pg_relief": "sky/store/l05-big2-relief-weather-dday-bar-land.png", "wall": C + "wall-day-bar-land.png",')
rep('rig("mod", 50, "left:4cqw;top:19cqw") + rig("bigdate", 39, "left:57cqw;top:17.6cqw")), "모듈 + 큰 날짜 달력")', 'rig("mod", 45, "left:3.5cqw;top:22cqw") + rig("pg_relief", 45, "left:51.5cqw;top:22cqw")), "모듈 시계 + 입체 시계 · 날씨 · D-day 화면")')
rep('"모듈 시계 · 큰 날짜 달력"', '"달력 · 날씨 · 시계를 한 장에"')
rep('"디지털 · 아날로그 · 플립 · 입체 · 액정 · 사진 위 유리 숫자"', '"플립 · 입체 · 액정 · 사진 위 유리 숫자"')
rep('"기본 · 종이 · 라디오 · 무드등 · 하늘 · 네온 · 터미널"', '"종이 · 라디오 · 무드등 · 하늘"')
rep('rig("port", 16.5, "left:9cqw;top:14.2cqw", "tall") + rig("fold", 38, "left:32cqw;top:19.6cqw") + rig("flipc", 23, "left:74cqw;top:26.6cqw")',
    'rig("port", 15.5, "left:9cqw;top:17cqw", "tall") + rig("fold", 36, "left:33cqw;top:22cqw") + rig("flipc", 22, "left:74cqw;top:29cqw")')
rep("· 네온 · 터미널 테마는 뺐다(6번 문구의 테마 이름 줄은 앱 기능 설명이라 그대로 둠 — 빼길 원하면 말해 주세요).<br>", "· 네온 · 터미널 테마는 그림과 글 모두에서 뺐다.<br>· '색 → 글꼴' 장면의 파란 디지털은 임시 그림이다(검정 바탕이 이어진다). 다시 찍을 때 밝은 바탕으로 바꾼다.<br>")
io.open("draft.py", "w", encoding="utf-8", newline="\n").write(p)
print("ok")
