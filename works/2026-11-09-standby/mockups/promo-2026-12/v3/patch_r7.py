"""Round 7 (team lead 02:47): reel6.html -> reel7.html

1 no cream flash into the portrait shot (19 s) or into the night (23 s): straight cuts
2 the end card says the app's Korean name

    python patch_r7.py
"""
import io, os

HERE = os.path.dirname(os.path.abspath(__file__))
REEL = os.path.join(HERE, "..", "v2", "reel")
s = io.open(os.path.join(REEL, "reel6.html"), encoding="utf-8").read()


def rep(a: str, b: str) -> None:
    global s
    assert a in s, a[:80]
    s = s.replace(a, b)


rep("Math.max(dip(18,.16),dip(22,.16),", "Math.max(0,")
rep("<b>Stand Screen</b>", "<b>스탠드 스크린</b>")
# night captions: cream text with the coral underline, for the whole night shot
rep("$('cap').classList.toggle('night',(sh===6||sh===7)&&t>22.6);", "$('cap').classList.toggle('night',sh===6||sh===7);")
rep('line="불을 끄면, 은은하게"}', 'line="불을 끄면, 은은하게";hot=true}')
rep('line="펼치면, 무드등."}', 'line="펼치면, 무드등.";hot=true}')
io.open(os.path.join(REEL, "reel7.html"), "w", encoding="utf-8", newline="\n").write(s)
print("reel7.html")
