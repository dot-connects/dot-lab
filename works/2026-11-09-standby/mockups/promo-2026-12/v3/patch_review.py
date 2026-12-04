"""Apply the 2026-12-03 independent review to v2/reel/reel3.html (start from reel3.before-review.html) and a/clips3.json.

    python patch_review.py
"""
import io, json, os, shutil
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
REEL = os.path.join(HERE, "..", "v2", "reel")
A = os.path.join(REEL, "a")
SHOTS = os.path.abspath(os.path.join(HERE, "..", "..", "..", "app", "standby", "build", "shots"))
C = "iphone/clock/"

# ---------- assets: looks for the "색도, 글꼴도," beat + wall pools ----------
cl = json.load(open(os.path.join(A, "clips3.json")))


def crop_still(name: str, src: str) -> None:
    """A fold-cover shot (1502x950) cut to the bar phone's 2.22:1 - stands in until the real recording."""
    d = os.path.join(A, name); os.makedirs(d, exist_ok=True)
    im = Image.open(os.path.join(SHOTS, src)).convert("RGB")
    h = round(im.width / 2.2222)
    im = im.crop((0, (im.height - h) // 2, im.width, (im.height - h) // 2 + h)).resize((1200, 540), Image.LANCZOS)
    im.save(os.path.join(d, "0000.jpg"), quality=90)
    cl[name] = {"n": 1, "ar": 2.2222}


for n, s in (("lk_blue", "style-digital-center-fold-cover-land.png"), ("lk_two", "style-fx-two_color-fold-cover-land.png"), ("lk_bagel", "style-font-bagel-fold-cover-land.png"),
             ("lk_shoulders", "style-font-big_shoulders-fold-cover-land.png"), ("lk_fredoka", "style-font-fredoka-fold-cover-land.png")):
    crop_still(n, C + s)
cl["_looks"] = [["f_digital", "#fdc179"], ["lk_blue", "#3d8bd8"], ["lk_two", "#8f8fd8"], ["lk_bagel", "#3d8bd8"], ["lk_shoulders", "#3d8bd8"], ["lk_fredoka", "#3d8bd8"],
                ["pg2", "#e6dcc8"], ["pg3", "#3d8bd8"], ["pg5", "#fdc179"], ["pg6", "#cfdada"]]
t3 = lambda n: f"a/t3/{n}.jpg"
# liked clocks for the centre columns (the hero itself is the digital one, so it comes last)
cl["_liked"] = [t3("big_analog"), t3("modular"), t3("flip"), t3("split"), t3("lcd"), t3("fade"), t3("glass"), t3("relief_square"), t3("sticker"), t3("analog"), "a/t/f_digital.jpg"]
cl["_mid"] = [t3(n) for n in ("relief", "calendar", "wall", "relief_digital", "thin", "day_bar", "rim", "dot_matrix", "desk", "float", "photos_time")]
cl["_far"] = [t3(n) for n in ("led", "color_block", "world", "balls", "solar", "hangul")]
cl["_tiles"] = cl["_liked"] + cl["_mid"] + cl["_far"]
cl["_nbr"] = [[f"a/{p}/0000.jpg" for p in ("pg5", "pg6", "pg7", "pg8")], [f"a/{p}/0000.jpg" for p in ("pg9", "pg10", "pg6", "pg5")]]
json.dump(cl, open(os.path.join(A, "clips3.json"), "w"), indent=0)

# ---------- page ----------
s = io.open(os.path.join(REEL, "reel3.before-review.html"), encoding="utf-8").read()


def rep(a: str, b: str) -> None:
    global s
    assert a in s, a[:80]
    s = s.replace(a, b)


# 3 captions: navy text, coral only as an underline
rep(".cap.hot .l{color:#FF6F59}", ".cap.hot .l{color:#1B2238;background:linear-gradient(transparent 66%,rgba(255,111,89,.6) 66%,rgba(255,111,89,.6) 92%,transparent 92%)}"
    ".cap.night.hot .l{color:#F4EEE3}")
rep("box-shadow:0 4px 18px rgba(27,34,56,.22)}", "box-shadow:0 4px 18px rgba(27,34,56,.22)}.cap.pill.hot .l{background:#F4EEE3;border-bottom:3px solid #FF6F59}")
# 4 end card: bigger, 80 % wide
rep(".end img{width:64px;height:64px;border-radius:15px}", ".end img{width:84px;height:84px;border-radius:20px}")
rep(".end b{font-size:30px;", ".end b{font-size:38px;")
rep("gap:6px;min-width:230px}", "gap:8px;width:80%}")
rep(".end .big{font-size:19px;", ".end .big{font-size:23px;")
rep("background:linear-gradient(#3A4675,#1B2238 66%)", "background:linear-gradient(#3A4675,#2a335c 58%,#222a4e)")

# 1 hook: already on the stand, bright within 0.3 s, clocks change from 1 s
rep("const FACE_T=[2,2.5,3,3.5,4,4.5,5,5.25,5.5,5.75];", "const FACE_T=[0,1,1.6,2.2,2.8,3.4,4,4.6,5.1,5.55];")
rep("  if(t<2)return [FACE[0][1],.5*lin(t,.6,2)];\n", "")
a = s.index("    const k=eio(lin(t,0,2)),set=eio(lin(t,.05,.8)),yaw=mix(-.55,-.3,k);"); b = s.index("  }else if(sh===1){")
s = s[:a] + """    const k=eio(lin(t,0,2)),yaw=mix(-.55,-.3,k);
    P.set(mix(9,2,k),mix(-2.5,-1,k),mix(42,60,k));L.set(mix(4,0,k),mix(-.5,0,k),0);
    hero.rotation.set(LEAN,yaw,0);
    dockAt(yaw,.3+.7*lin(t,0,.2)*(1-.6*eio(lin(t,.3,1.4))),1);
    rim.intensity=mix(1.5,3,lin(t,0,1.2));rim.position.set(mix(50,-40,lin(t,0,2)),20,-10);
    setScr(hero,faceAt(t),0,null,eo(lin(t,.02,.26)));
""" + s[b:]
rep("    setScr(hero,faceIdx(t)?faceAt(t):fr(FACE[0][0],t-.95));", "    setScr(hero,faceAt(t));")
rep("""  if(sh===0&&t>.3&&t<1.75){line="충전기에 꽂으면"}
  else if(sh===1){line=t<4?"충전하는 동안,":"시계가 됩니다.";hot=t>=4}""", """  if(t<1){line="충전기에 꽂으면"}
  else if(sh<=1){line="시계가 됩니다.";hot=true}""")
rep("!(sh===1&&(t<2.15||gap(3.85,4.1)||t>5.9))", "!(sh<=1&&(gap(.86,1.06)||t>5.9))")

# 2 wall: liked clocks in the centre columns (never cut), loud ones only far out, a clock at most twice on screen
a = s.index("// v3 wall:"); b = s.index("const hero=phone();")
s = s[:a] + """// v3 wall (review): centre columns = the liked clocks, the columns the frame cuts = quiet ones, loud ones beyond the frame
{const order=[...cells].sort((a,b)=>a.d-b.d),near=(a,b)=>Math.abs(a.x-b.x)<GX*1.6&&Math.abs(a.y-b.y)<GY*3.1;let li=0,mi=0,fi=0;
 for(const o of order){const ax=Math.abs(o.x+.25*GX),inner=ax<GX*.8,far=ax>GX*1.7,pool=inner?CL._liked:far?CL._far:CL._mid;let k=0,t;
  do{t=pool[(inner?li++:far?fi++:mi++)%pool.length]}while(order.some(p=>p.tile===t&&p!==o&&near(p,o))&&++k<pool.length*2);o.tile=t}}
""" + s[b:]

# 12 phone model: thinner bezel, camera hole, side buttons, a soft sheen on the glass
rep("function device(sw,sh,{bz=.2,rad=.95,bw,bh,dy=0,d=.62}={}){", """const sheenMat=(()=>{const c=document.createElement('canvas');c.width=c.height=256;const x=c.getContext('2d'),g=x.createLinearGradient(0,256,256,60);
  g.addColorStop(0,'rgba(255,255,255,0)');g.addColorStop(.38,'rgba(255,255,255,0)');g.addColorStop(.5,'rgba(255,255,255,.9)');g.addColorStop(.6,'rgba(255,255,255,.15)');g.addColorStop(.72,'rgba(255,255,255,0)');g.addColorStop(1,'rgba(255,255,255,0)');
  x.fillStyle=g;x.fillRect(0,0,256,256);return new THREE.MeshBasicMaterial({map:new THREE.CanvasTexture(c),transparent:true,opacity:.09,depthWrite:false,toneMapped:false})})();
const holeMat=new THREE.MeshBasicMaterial({color:0x050506,toneMapped:false}),HOLE=new THREE.CircleGeometry(.12,24);
function device(sw,sh,{bz=.2,rad=.95,bw,bh,dy=0,d=.62,hole=false}={}){""")
rep("const sd=new THREE.Mesh(new THREE.PlaneGeometry(bw*1.28,bh*1.5),shadowMat);", """const shn=new THREE.Mesh(G.scr,sheenMat);shn.position.z=z+.017;shn.renderOrder=4;g.add(shn);
  if(hole){const hm=new THREE.Mesh(HOLE,holeMat);hm.position.set(-sw/2+.46,0,z+.018);hm.renderOrder=5;g.add(hm);
    for(const [bx,bl] of [[sw*.16,1.5],[sw*.31,.8]]){const bt=new THREE.Mesh(new THREE.BoxGeometry(bl,.07,.13),bodyMat);bt.position.set(bx,bh/2-dy+.02,0);g.add(bt)}}
  const sd=new THREE.Mesh(new THREE.PlaneGeometry(bw*1.28,bh*1.5),shadowMat);""")
rep("const phone=()=>device(15.5,SH);", "const phone=()=>device(15.5,SH,{bz:.14,hole:true});")
rep("const sett=device(SH,15.5);sett.scale.setScalar(.5);", "const sett=device(SH,15.5,{bz:.14});sett.scale.setScalar(.72);")
rep("const flipFront=device(FW,FH,{bz:.24,rad:1.05,d:.5});", "const flipFront=device(FW,FH,{bz:.22,rad:1.05,d:.4});")
rep("flipFront.position.set(0,-FBH/2,.27);", "flipFront.position.set(0,-FBH/2,.22);")
rep("const back=new THREE.Mesh(slab(FW+.48,FBH,1.29,.5,.1),bodyMat);back.position.set(0,-FBH/2,-.27);", "const back=new THREE.Mesh(slab(FW+.48,FBH,1.29,.4,.1),bodyMat);back.position.set(0,-FBH/2,-.22);")

# 6 a light desk under every stand: wood tone that fades out (no horizon line) with a soft window-light patch
rep("function dockAt(yaw,g,a){", """const DESK_Y=-PH/2*Math.cos(LEAN)-.58;
const desk=(()=>{const c=document.createElement('canvas');c.width=512;c.height=256;const x=c.getContext('2d');
  const g=x.createRadialGradient(256,128,10,256,128,256);g.addColorStop(0,'rgba(226,205,172,.95)');g.addColorStop(.55,'rgba(226,205,172,.6)');g.addColorStop(1,'rgba(226,205,172,0)');
  x.setTransform(1,0,0,.5,0,64);x.fillStyle=g;x.fillRect(0,-128,512,512);x.setTransform(1,0,0,1,0,0);x.globalCompositeOperation='source-atop';
  x.fillStyle='rgba(255,246,226,.5)';for(const o of [150,236,322]){x.beginPath();x.moveTo(o,70);x.lineTo(o+62,70);x.lineTo(o+22,190);x.lineTo(o-48,190);x.fill()}
  const m=new THREE.Mesh(new THREE.PlaneGeometry(110,56),new THREE.MeshBasicMaterial({map:new THREE.CanvasTexture(c),transparent:true,depthWrite:false,toneMapped:false}));
  m.rotation.x=-Math.PI/2;m.renderOrder=-3;m.visible=false;scene.add(m);return m})();
function dockAt(yaw,g,a){desk.visible=a>0;desk.material.opacity=a;desk.position.set(0,DESK_Y-1.2*(1-a)-.02,4);desk.scale.set(1,1,1);""")
rep("  fold.visible=false;flip.visible=false;foldStand.visible=false;", "  fold.visible=false;flip.visible=false;foldStand.visible=false;desk.visible=false;")

# 7 cards: straight cuts, two rows only, both in frame above the caption
rep("    P.lerp(new THREE.Vector3(0,0,64),q);L.lerp(new THREE.Vector3(0,0,0),q);", "    P.lerp(new THREE.Vector3(0,3.2,62),q);L.lerp(new THREE.Vector3(0,3.2,0),q);")
rep("""      const c=lin(t,9.5,13),yaw=mix(0,9,c)*DEG,z=mix(64,58,c),e=eio(lin(t,12.2,13));
      P.set(-Math.sin(yaw)*z,0,Math.cos(yaw)*z).lerp(new THREE.Vector3(0,-2,60),e);L.set(0,-1.2*e,0);hero.rotation.set(.18*e,.26*e,.02*e)}""",
    """      const c=lin(t,9.5,13),yaw=mix(0,9,c)*DEG,z=mix(62,59,c),e=eio(lin(t,12.2,13));
      P.set(-Math.sin(yaw)*z,3.2,Math.cos(yaw)*z).lerp(new THREE.Vector3(0,-2,60),e);L.set(0,mix(3.2,-1.2,e),0);hero.rotation.set(LEAN*e,.26*e,0);if(e>0)dockAt(.26*e,.2,e)}""")
rep("        const m=eio(lin(t,8.4,9.3)),g=eio(lin(t,12.6,13)),dim=mix(1,.85,m)*(1-g);", "        const m=eio(lin(t,8.4,9.3)),g=o.keep<0?eio(lin(t,8.5,9.2)):eio(lin(t,12.3,12.8)),dim=1-g;if(g>=1){o.p.visible=false;continue}")
rep("T=[0,...SWIPE_T.map(x=>x+.7)],i=step(T,t),f=eo(lin(t,T[i],T[i]+.25));", "T=[0,...SWIPE_T.map(x=>x+.4)],i=step(T,t),f=1;")
rep("""    else{const i=step(SWIPE_T,t),k=eo(lin(t,SWIPE_T[i]+.1,SWIPE_T[i]+.4)),PG=['pg1','pg2','pg3','pg4'];
      setScr(hero,i?fr(PG[i-1],0):fr(FACE[0][0],t-.95),k,fr(PG[i],0))}""", """    else setScr(hero,fr(['pg1','pg2','pg3','pg4'][step(SWIPE_T,t)],0));""")
rep("if(t<SWIPE_T[0])setScr(hero,fr(FACE[0][0],t-.95));", "if(t<SWIPE_T[0])setScr(hero,fr(FACE[0][0],t));")
rep("$('scrim').style.opacity=(t>9.3&&t<12.75)?1:0;", "$('scrim').style.opacity=0;")

# 9 themes beat on the stand: colour -> font -> theme; a bigger settings phone
rep("    hero.rotation.set(mix(.18,.1,k),mix(.26,-.16,eio(k)),mix(.02,-.02,k));", "    {const yaw=mix(.26,-.16,eio(k));hero.rotation.set(LEAN,yaw,0);dockAt(yaw,.2,1)}")
rep("sett.position.set(mix(12,4.9,a),mix(15,9.2,a),4);sett.rotation.set(.04,-.3,-.06);", "sett.position.set(mix(13,5.4,a),mix(17,10.2,a),3);sett.rotation.set(.04,-.3,-.05);")

# 6/10 shapes: everything stands on the desk; the phone turns to portrait on its stand
rep("    hero.position.set(0,3.6,0);hero.rotation.set(.05,mix(-.1,.12,lin(t,18,19.6)),r*Math.PI/2);", """    {const yaw=mix(-.16,.12,lin(t,18,19.6));hero.position.set(0,mix(0,4.3,r),0);hero.rotation.set(LEAN,yaw,r*Math.PI/2);dockAt(yaw,.2,1);desk.position.x=22;desk.scale.x=1.9}""")
rep("fold.position.set(24,1.4,0);", "fold.position.set(24,DESK_Y+6.16,0);")
rep("flip.position.set(44,-1.7,1);", "flip.position.set(44,DESK_Y,1);")
rep("const x=mix(mix(0,24,g1),44,g2), z=mix(mix(58,62,g1),46,g2);\n    P.set(x-2,0,z);L.set(x,1,0);", "const x=mix(mix(0,24,g1),44,g2), z=mix(mix(60,62,g1),54,g2);\n    P.set(x-2,mix(2,0,g1),z);L.set(x,mix(mix(3,1,g1),-.4,g2),0);")
rep("const fold=device(14.4,FOLD_H,{bz:.2,rad:.72,d:.36});", "const fold=device(14.4,FOLD_H,{bz:.18,rad:.72,d:.36});")

# 4/5 a shorter night (22 - 27.5 s) on a navy floor, the end card from 27.5 s
rep('{t:28.5,k:"이름 + 테스터"', '{t:27.5,k:"이름 + 테스터"')
rep("new THREE.MeshStandardMaterial({color:0x4a3524,roughness:.5,metalness:0,envMapIntensity:0})", "new THREE.MeshStandardMaterial({color:0x2a3360,roughness:.55,metalness:0,envMapIntensity:0})")
rep("const FOG=new THREE.FogExp2(0x1b2238,.006);", "const FOG=new THREE.FogExp2(0x2a335c,.017);")
rep("const hingeBar=new THREE.Mesh(new THREE.CylinderGeometry(.22,.22,TW-.4,16),tentMat);hingeBar.rotation.z=Math.PI/2;mood.add(hingeBar);",
    "const hingeBar=new THREE.Mesh(new THREE.CylinderGeometry(.16,.16,TW-1.9,20),tentMat);hingeBar.rotation.z=Math.PI/2;mood.add(hingeBar);\n"
    "for(const sx of [-1,1]){const kn=new THREE.Mesh(new THREE.CylinderGeometry(.23,.23,.62,24),tentMat);kn.position.y=sx*(TW/2-.62);hingeBar.add(kn)}")
rep("const dim=lin(t,22.4,23.6),b=eio(lin(t,22.8,24));", "const dim=lin(t,22.1,22.9),b=eio(lin(t,22.05,22.9));")
rep("const o=eio(lin(t,24,25.2)),", "const o=eio(lin(t,23.6,24.7)),")
rep("const lit=eo(lin(t,25.3,25.55)),bloom=eo(lin(t,25.3,25.9));", "const lit=eo(lin(t,24.8,25.05)),bloom=eo(lin(t,24.8,25.4));")
rep("1-eio(lin(t,22.6,23.6)):0}", "1-eio(lin(t,22.3,23.1)):0}")
rep("const w=.2*lin(t,22,28.5)+.8*eio(lin(t,23.6,25.6));", "const w=.2*lin(t,22,27.5)+.8*eio(lin(t,23.3,25.1));")
rep('else if((sh===6||sh===7)&&t>22.5&&t<24.4){line="불을 끄면, 은은하게."}', 'else if((sh===6||sh===7)&&t>22.4&&t<23.9){line="불을 끄면, 은은하게."}')
rep('else if(sh===7&&t>25.8&&t<28){line="살짝 펼치면, 무드등이 됩니다."}', 'else if((sh===6||sh===7)&&t>25.1&&t<27.1){line="살짝 펼치면, 무드등이 됩니다."}')
rep("$('cap').classList.toggle('night',(sh===6||sh===7)&&t>23.3);", "$('cap').classList.toggle('night',(sh===6||sh===7)&&t>22.6);")
rep("$('endA').classList.toggle('on',sh===8&&t>28.7);$('endB').classList.toggle('on',sh===8&&t>29.7);", "$('endA').classList.toggle('on',sh===8);$('endB').classList.toggle('on',sh===8&&t>27.7);")
rep("lin(t,28,28.5)*(t<28.55?1:0)", "lin(t,27.05,27.5)*(t<27.55?1:0)")

# second pass after looking at the stills
rep("P.set(mix(9,2,k),mix(-2.5,-1,k),mix(42,60,k));L.set(mix(4,0,k),mix(-.5,0,k),0);", "P.set(mix(4.5,2,k),mix(-2,-1,k),mix(54,60,k));L.set(mix(1.2,0,k),mix(-.4,0,k),0);")
rep("P.lerp(new THREE.Vector3(0,3.2,62),q);L.lerp(new THREE.Vector3(0,3.2,0),q);", "P.lerp(new THREE.Vector3(0,2,62),q);L.lerp(new THREE.Vector3(0,2,0),q);")
rep("P.set(-Math.sin(yaw)*z,3.2,Math.cos(yaw)*z).lerp(new THREE.Vector3(0,-2,60),e);L.set(0,mix(3.2,-1.2,e),0);", "P.set(-Math.sin(yaw)*z,2,Math.cos(yaw)*z).lerp(new THREE.Vector3(0,-2,60),e);L.set(0,mix(2,-1.2,e),0);")
rep("sett.position.set(mix(13,5.4,a),mix(17,10.2,a),3);", "sett.position.set(mix(13,5.7,a),mix(16,8.9,a),3);")
rep("sett.scale.setScalar(.72);", "sett.scale.setScalar(.64);")
rep("P.set(x-2,mix(2,0,g1),z);L.set(x,mix(mix(3,1,g1),-.4,g2),0);", "P.set(x-2,0,z);L.set(x,mix(1,-.4,g2),0);")
io.open(os.path.join(REEL, "reel3.html"), "w", encoding="utf-8", newline="\n").write(s)
print("reel3.html patched")
