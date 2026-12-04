"""Round 6 (operator, final): reel5.html -> reel6.html

1 the backdrop no longer trails a cut: it is averaged over a shorter span that leads the picture by 0.3 s
2 the theme beat is a column: the three stacked phones stay, three more wait below, the camera travels down
3 no hard cuts between 8 and 18 s: cards -> colour is a whip round to the phones' edge and back, colour -> themes a move down

    python patch_r6.py
"""
import io, os

HERE = os.path.dirname(os.path.abspath(__file__))
REEL = os.path.join(HERE, "..", "v2", "reel")
s = io.open(os.path.join(REEL, "reel5.html"), encoding="utf-8").read()


def rep(a: str, b: str) -> None:
    global s
    assert a in s, a[:80]
    s = s.replace(a, b)


# 1 backdrop
rep("for(let i=0;i<n;i++){const [c,a]=target(Math.max(0,t-i*.1));", "for(let i=0;i<n;i++){const [c,a]=target(Math.max(0,t+.3-i*.07));")

# 3 cards: the orbit ends in a whip to the edge (12.55 - 13 s), where the screens can change unseen
rep("""      const c=lin(t,9.5,13),yaw=mix(-14,13,c)*DEG,z=mix(78,74,c);
      P.set(Math.sin(yaw)*z,mix(-4,-5,c),Math.cos(yaw)*z);L.set(0,-6,0);hero.rotation.set(0,0,0)}""",
    """      const c=lin(t,9.5,13),w=lin(t,12.55,13),wi=w*w*w,yaw=(mix(-14,13,c)+(80-13)*wi)*DEG,z=mix(mix(78,74,c),39,wi);
      P.set(Math.sin(yaw)*z,mix(mix(-4,-5,c),-5.2,wi),Math.cos(yaw)*z);L.set(4.5*wi,-6,0);hero.rotation.set(.03*wi,0,0)}""")

# 2 + 3 colour / font sweep, then down the column of six
a = s.index("  }else if(sh===4){"); b = s.index("  }else if(sh===5){")
s = s[:a] + """  }else if(sh===4){ // r6: one move - back from the edge, on round the front, then down a column of six phones
    const sw=eo(lin(t,13,14.1)),c=lin(t,13,15.5),d=eio(lin(t,15.5,18)),li=clamp(Math.floor((t-13)/.42),0,5);
    const ang=(mix(80,10,sw)-12*c+16*Math.sin(d*Math.PI))*DEG,r=(mix(30,60,sw)-4*c)*1.3,yc=-6-24.6*d;
    P.set(Math.sin(ang)*r,mix(-5.2,-4.4,sw)-24.6*d,Math.cos(ang)*r);L.set(mix(4.5,0,sw),yc,0);hero.rotation.set(.03,0,0);
    const COL=[STK[0],hero,STK[1],ROW[0],ROW[1],ROW[2]],L3=CL._looks3;
    COL.forEach((p,j)=>{const en=j<3?1:eo(lin(t,15.25+.08*(j-3),15.85+.08*(j-3)));p.visible=en>0;p.position.set(0,8.2-8.2*j-(1-en)*22,0);p.rotation.copy(hero.rotation);p.scale.setScalar(1);
      const look=j<3?(L3?L3[[1,0,2][j]][li]:LOOKS[(li+[2,0,4][j])%6][0]):['f_fade','f_flip','f_analog'][j-3],on=15.5+.17*j,swap=17.05+.06*j;
      if(t<on)setScr(p,fr(look,0));else setScr(p,fr(look,0),eo(lin(t,on,on+.14)),fr(ROWP[j][t>=swap?1:0],0))});
    rim.intensity=mix(2.2,1.8,d);rim.position.set(60,20,10);
""" + s[b:]
rep("if(t<15.5)return [LOOKS[clamp(Math.floor((t-13)/.42),0,5)][1],.6];\n  if(t<18)return ['#d8c4a4',.35];", "if(t<15.5)return [LOOKS[clamp(Math.floor((t-13)/.42),0,5)][1],.6];\n  if(t<18)return ['#d6c6e0',.4];")
rep("$('cap').classList.toggle('pill',sh===2)}", "$('cap').classList.toggle('pill',sh===2||sh===4&&t>=15.5)}")
rep("const dip=(c,w=.18)=>1-clamp(Math.abs(t-c)/w);", "const dip=(c,w=.18)=>{const x=1-clamp(Math.abs(t-c)/w);return x*x*(3-2*x)};")
rep("Math.max(dip(18,.08),dip(22,.12),", "Math.max(dip(18,.16),dip(22,.16),")
io.open(os.path.join(REEL, "reel6.html"), "w", encoding="utf-8", newline="\n").write(s)
print("reel6.html")
