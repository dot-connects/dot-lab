"""Round 4 (operator 2026-12-03 night): 0-8 s stays; 8-18 s moves like the old reel / a product ad.

reel3.html -> reel4.html:  push-in close-up, cards that drop onto the screen and lift off, a side-edge sweep with
match cuts (colour, font), then a row of phones lighting up theme by theme. Short, large captions.

    python patch_r4.py
"""
import io, os

HERE = os.path.dirname(os.path.abspath(__file__))
REEL = os.path.join(HERE, "..", "v2", "reel")
s = io.open(os.path.join(REEL, "reel3.html"), encoding="utf-8").read()


def rep(a: str, b: str) -> None:
    global s
    assert a in s, a[:80]
    s = s.replace(a, b)


rep(".cap .l{font-size:24px;font-weight:700;letter-spacing:-.03em}", ".cap .l{font-size:31px;font-weight:800;letter-spacing:-.04em}")

# ---- objects: the card deck on the hero screen, the row of phones ----
rep("const DEG=Math.PI/180;", """const DEG=Math.PI/180;
// r4: cards as their own planes (cut from the page picture by the layout's card boxes, 2340x1080 px) that drop onto the screen
const LAY={BIG2:[[60,60,1303,960],[1411,60,869,456],[1411,564,869,456]],FOUR:[[60,60,1086,456],[1194,60,1086,456],[60,564,1086,456],[1194,564,1086,456]],TWO2:[[60,60,869,456],[60,564,869,456],[977,60,1303,960]]};
const DECK=[['pg1','BIG2'],['pg3','FOUR'],['pg5','TWO2'],['pg9','FOUR']],DECK_T=[9.5,10.4,11.3,12.2],CU=15.5/2340;
const deck=new THREE.Group();deck.position.z=hero.userData.z+.03;hero.add(deck);
let deckCards=null;
function buildDeck(){deckCards=DECK.map(([pg,lay])=>LAY[lay].map(([x,y,w,h])=>{const t=tex[fr(pg,0)].clone();t.needsUpdate=true;t.repeat.set(w/2340,h/1080);t.offset.set(x/2340,1-(y+h)/1080);
  const m=new THREE.Mesh(rrect(w*CU,h*CU,58*CU),new THREE.MeshBasicMaterial({map:t,color:0xffffff,toneMapped:false,transparent:true,depthWrite:false}));
  m.userData={x:(x+w/2)*CU-7.75,y:(540-(y+h/2))*CU*(SH/(1080*CU))};m.renderOrder=6;m.visible=false;deck.add(m);return m}))}
// r4: six phones in a diagonal row, each a different page
const ROW=[...Array(6)].map(()=>{const p=phone();p.visible=false;scene.add(p);return p});
const ROWP=[['pg2','pg7'],['pg3','pg8'],['pg5','pg10'],['pg6','pg4'],['pg7','pg2'],['pg8','pg3']];""")
rep("await Promise.all([...new Set([...TILES,...NBR.flat()])].map(load));", "await Promise.all([...new Set([...TILES,...NBR.flat(),...DECK.map(d=>fr(d[0],0))])].map(load));buildDeck();")
rep("  fold.visible=false;flip.visible=false;foldStand.visible=false;desk.visible=false;", "  fold.visible=false;flip.visible=false;foldStand.visible=false;desk.visible=false;ROW.forEach(p=>p.visible=false);if(deckCards)deckCards.flat().forEach(c=>c.visible=false);")

# ---- 8.2 - 13 s: push in to a three-quarter close-up, cards drop in page by page while the camera keeps orbiting ----
rep("    P.lerp(new THREE.Vector3(0,2,62),q);L.lerp(new THREE.Vector3(0,2,0),q);", "    P.lerp(new THREE.Vector3(-14.5,3,58),q);L.lerp(new THREE.Vector3(0,0,0),q);")
a = s.index("    if(t>=9.5){\n      const c=lin(t,9.5,13),yaw=mix(0,9,c)*DEG"); b = s.index("    const beat=Math.floor((t-6)/.5);")
s = s[:a] + """    if(t>=9.5){ // slow orbit past the front, a little closer all the time
      const c=lin(t,9.5,13),yaw=mix(-14,13,c)*DEG,z=mix(60,56,c);
      P.set(Math.sin(yaw)*z,mix(3,1.5,c),Math.cos(yaw)*z);L.set(0,0,0);hero.rotation.set(0,0,0)}
""" + s[b:]
rep("const m=eio(lin(t,8.4,9.3)),g=o.keep<0?eio(lin(t,8.5,9.2)):eio(lin(t,12.3,12.8)),dim=1-g;", "const m=eio(lin(t,8.4,9.3)),g=eio(lin(t,8.5,9.2)),dim=1-g;")
a = s.index("    if(t<SWIPE_T[0])setScr(hero,fr(FACE[0][0],t));"); b = s.index("    rim.intensity=1.6*lin(t,9,9.6);rim.position.set(50,30,-30);")
s = s[:a] + """    if(t<DECK_T[0]||!deckCards)setScr(hero,fr(FACE[0][0],t));
    else{const i=step(DECK_T,t),T0=DECK_T[i],T1=DECK_T[i+1]??13,cs=deckCards[i],land=T0+.07*(cs.length-1)+.34,off=eio(lin(t,T1-.2,T1));
      setScr(hero,t>=land?fr(DECK[i][0],0):i?fr(DECK[i-1][0],0):fr(FACE[0][0],t));     // under the cards: the last page until they have landed
      cs.forEach((c,j)=>{const u=t-T0-.07*j,a=eo(lin(u,0,.34));c.visible=u>0;c.material.opacity=lin(u,0,.1)*(1-off);
        c.position.set(c.userData.x,c.userData.y+.5*(1-a),2.4*(1-a)+1.1*off);c.scale.setScalar(mix(1.07,1,a)*(1+.03*off))})}
""" + s[b:]

# ---- 13 - 18 s: side-edge sweep with match cuts, then the row ----
a = s.index("  }else if(sh===4){"); b = s.index("  }else if(sh===5){")
s = s[:a] + """  }else if(sh===4){ // r4: the camera never rests
    if(t<15.5){ // from the metal edge round to the front while the same clock changes colour, then font, on the beat
      const sw=eo(lin(t,13,14.1)),c=lin(t,13,15.5),ang=(mix(80,10,sw)-12*c)*DEG,r=mix(30,60,sw)-4*c;
      P.set(Math.sin(ang)*r,mix(.6,1.6,sw),Math.cos(ang)*r);L.set(mix(4.5,0,sw),0,0);hero.rotation.set(.03,0,0);
      setScr(hero,fr(LOOKS[clamp(Math.floor((t-13)/.42),0,5)][0],0));
      rim.intensity=2.2;rim.position.set(60,20,10);
    }else{ // six phones on the desk, lit one after another, all changing theme together on the beat; the camera trucks along
      hero.visible=false;const k=lin(t,15.5,18),e=eio(k),fy=-(SH+.28)/2;
      ROW.forEach((p,i)=>{const a=eo(lin(t,15.5+.16*i,15.9+.16*i));p.visible=a>0;p.position.set(-20+i*11.5,2.6-(1-a)*2.2,-i*5.2);p.rotation.set(-.08,.36,0);p.scale.setScalar(mix(.82,1,a));
        const sw=t>=17.05+.05*i;setScr(p,fr(ROWP[i][sw?1:0],0),0,null,lin(t,15.55+.16*i,15.8+.16*i))});
      desk.visible=true;desk.material.opacity=lin(t,15.5,15.9);desk.position.set(8,fy+2.56,-13);desk.scale.set(2.4,2.2,1);
      P.set(mix(-24,10,e),mix(8,6.5,e),mix(47,43,e));L.set(mix(-9,25,e),1.2,mix(-4,-16,e));
      rim.intensity=1.8;rim.position.set(50,30,-30)}
""" + s[b:]
rep("  if(t<18)return [LOOKS[lookIdx(t)][1],.6];", "  if(t<15.5)return [LOOKS[clamp(Math.floor((t-13)/.42),0,5)][1],.6];\n  if(t<18)return ['#d8c4a4',.35];")

# ---- captions: one or two big words ----
rep('else if(t>9.4&&t<11&&sh<4){line="필요한 것만 골라"}', 'else if(t>9.6&&t<11.05&&sh<4){line="카드를 골라"}')
rep('else if(sh===4){line=t<16?"색도, 글꼴도,":"테마까지 내 마음대로.";hot=t>=16}', 'else if(sh===4){line=t<14.25?"색도.":t<15.5?"글꼴도.":"테마도, 내 마음대로.";hot=t>=14.25}')
rep("!(sh===4&&(t<13.3||gap(15.85,16.1)||t>17.85))", "!(sh===4&&(t<13.2||gap(14.15,14.35)||gap(15.38,15.75)||t>17.85))")
rep("$('cap').classList.toggle('pill',sh===2||sh===3)}", "$('cap').classList.toggle('pill',sh===2)}")
io.open(os.path.join(REEL, "reel4.html"), "w", encoding="utf-8", newline="\n").write(s)
print("reel4.html")
