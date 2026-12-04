"""Round 8 (operator 12-04 morning, option A): reel7.html -> reel8.html

A  cards -> colour / font: the three phones turn once about their vertical axis (0.9 s, ease-in-out); the screens change
   while their backs face the camera. The camera holds still during the turn - no whip, no side sweep.
B  cards beat: the backdrop takes each card set's colour and blends over ~0.4 s, in step with the cards landing.

    python patch_r8.py
"""
import io, os

HERE = os.path.dirname(os.path.abspath(__file__))
REEL = os.path.join(HERE, "..", "v2", "reel")
s = io.open(os.path.join(REEL, "reel7.html"), encoding="utf-8").read()


def rep(a: str, b: str) -> None:
    global s
    assert a in s, a[:80]
    s = s.replace(a, b)


# helpers: the turn, the look index, the card sets' backdrop colours
rep("const lookIdx=t=>", """const SPIN0=12.6,SPIN1=13.5,spin=t=>2*Math.PI*eio(lin(t,SPIN0,SPIN1));   // one turn; backs to the camera around 13.0 s
const lookI=t=>clamp(Math.floor((t-13.25)/.38),0,5);                       // colour x3, then font x3, first seen as the fronts come round
const DECK_TINT=['#fdc179','#5a8fd8','#e0a36a','#6a78b8'];
const lookIdx=t=>""")

# B backdrop: per card set, blended over 0.4 s with no lead inside the cards beat (elsewhere it still leads a cut by 0.3 s)
rep("for(let i=0;i<n;i++){const [c,a]=target(Math.max(0,t+.3-i*.07));", "const inCards=t>=9.3&&t<13,lead=inCards?0:.3,span=inCards?.4:.49;\n  for(let i=0;i<n;i++){const [c,a]=target(Math.max(0,t+lead-i*span/(n-1)));")
rep("  if(t<13)return ['#d8c4a4',.3];", "  if(t<9.5)return ['#d8c4a4',.3];\n  if(t<13)return [DECK_TINT[step(DECK_T,t)],.5];")
rep("if(t<15.5)return [LOOKS[clamp(Math.floor((t-13)/.42),0,5)][1],.6];", "if(t<15.5)return [LOOKS[lookI(t)][1],.6];")

# A cards beat camera: a slow orbit that comes to rest before the turn; the phones turn, the camera does not
rep("""      const c=lin(t,9.5,13),w=lin(t,12.55,13),wi=w*w*w,yaw=(mix(-14,13,c)+(80-13)*wi)*DEG,z=mix(mix(78,74,c),39,wi);
      P.set(Math.sin(yaw)*z,mix(mix(-4,-5,c),-5.2,wi),Math.cos(yaw)*z);L.set(4.5*wi,-6,0);hero.rotation.set(.03*wi,0,0)}""",
    """      const c=(1-Math.cos(Math.PI*lin(t,9.5,SPIN0)))/2,yaw=mix(-14,13,c)*DEG,z=mix(78,74,c);
      P.set(Math.sin(yaw)*z,mix(-4,-5,c),Math.cos(yaw)*z);L.set(0,-6,0);hero.rotation.set(0,spin(t),0)}""")
# colour / font: same camera, held through the turn, then easing on round and down the column
rep("""    const sw=eo(lin(t,13,14.1)),c=lin(t,13,15.5),d=eio(lin(t,15.5,18)),li=clamp(Math.floor((t-13)/.42),0,5);
    const ang=(mix(80,10,sw)-12*c+16*Math.sin(d*Math.PI))*DEG,r=(mix(30,60,sw)-4*c)*1.3,yc=-6-24.6*d;
    P.set(Math.sin(ang)*r,mix(-5.2,-4.4,sw)-24.6*d,Math.cos(ang)*r);L.set(mix(4.5,0,sw),yc,0);hero.rotation.set(.03,0,0);""",
    """    const c=eio(lin(t,SPIN1,15.5)),d=eio(lin(t,15.5,18)),li=lookI(t);
    const ang=(13-17*c+16*Math.sin(d*Math.PI))*DEG,r=74-2*c,yc=-6-24.6*d;
    P.set(Math.sin(ang)*r,-5-24.6*d,Math.cos(ang)*r);L.set(0,yc,0);hero.rotation.set(0,spin(t),0);""")
rep("rim.intensity=mix(2.2,1.8,d);rim.position.set(60,20,10);", "rim.intensity=1.8;rim.position.set(50,30,-30);")

# captions follow the new look clock
rep('line=t<14.25?"색도.":t<15.5?"글꼴도.":', 'line=t<14.39?"색도.":t<15.5?"글꼴도.":')
rep("hot=t>=14.25}", "hot=t>=14.39}")
rep("!(sh===4&&(t<13.2||gap(14.15,14.35)||", "!(sh===4&&(t<13.4||gap(14.27,14.47)||")
io.open(os.path.join(REEL, "reel8.html"), "w", encoding="utf-8", newline="\n").write(s)
print("reel8.html")
