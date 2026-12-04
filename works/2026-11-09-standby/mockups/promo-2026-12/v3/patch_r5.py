"""Round 5 (operator 2026-12-04 00:20): reel4.html -> reel5.html

1 the colour / font pictures are no longer cut (the temporary shots are padded, not cropped)
2 cards and colour / font beats: three phones stacked, each its own cards / its own looks, changing together
3 the row of phones runs a second longer (time after 15.5 s is re-mapped; the night gives the second back, end card 4 s)
4 hinges become smooth capsules

    python patch_r5.py
"""
import io, os
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
REEL = os.path.join(HERE, "..", "v2", "reel")
SHOTS = os.path.abspath(os.path.join(HERE, "..", "..", "..", "app", "standby", "build", "shots", "iphone", "clock"))

# 1 looks: whole fold-cover shot centred on black at the bar phone's 2.22:1 (black screens, so the bars do not show)
for n, src in (("lk_blue", "style-digital-center-fold-cover-land.png"), ("lk_two", "style-fx-two_color-fold-cover-land.png"), ("lk_bagel", "style-font-bagel-fold-cover-land.png"),
               ("lk_shoulders", "style-font-big_shoulders-fold-cover-land.png"), ("lk_fredoka", "style-font-fredoka-fold-cover-land.png")):
    im = Image.open(os.path.join(SHOTS, src)).convert("RGB")
    im = im.resize((round(im.width * 540 / im.height), 540), Image.LANCZOS)
    c = Image.new("RGB", (1200, 540), im.getpixel((4, 4)))
    c.paste(im, ((1200 - im.width) // 2, 0))
    c.save(os.path.join(REEL, "a", n, "0000.jpg"), quality=92)

s = io.open(os.path.join(REEL, "reel4.html"), encoding="utf-8").read()


def rep(a: str, b: str) -> None:
    global s
    assert a in s, a[:80]
    s = s.replace(a, b)


# 3 time map: 15.5-19 plays the old 15.5-18, 19-23 the old 18-22, 23-28 the old 22-27.5, the end card from 28
rep("function renderAt(t){\n  cur=t;", "const warp=t=>t<15.5?t:t<19?15.5+(t-15.5)*2.5/3.5:t<23?t-1:t<28?22+(t-23)*5.5/5:27.5+(t-28);\nfunction renderAt(t){\n  cur=t;t=warp(t);")

# 2 three stacked phones with their own card decks
a = s.index("const deck=new THREE.Group();"); b = s.index("// r4: six phones in a diagonal row")
s = s[:a] + """function mkDeck(host,list){const g=new THREE.Group();g.position.z=host.userData.z+.03;host.add(g);
  return list.map(([pg,lay])=>LAY[lay].map(([x,y,w,h])=>{const t=tex[fr(pg,0)].clone();t.needsUpdate=true;t.repeat.set(w/2340,h/1080);t.offset.set(x/2340,1-(y+h)/1080);
    const m=new THREE.Mesh(rrect(w*CU,h*CU,58*CU),new THREE.MeshBasicMaterial({map:t,color:0xffffff,toneMapped:false,transparent:true,depthWrite:false}));
    m.userData={x:(x+w/2)*CU-7.75,y:(540-(y+h/2))*CU*(SH/(1080*CU))};m.renderOrder=6;m.visible=false;g.add(m);return m}))}
// r5: one phone above and one below the hero, each with its own cards / looks
const STK=[phone(),phone()],STK_Y=[8.2,-8.2];STK.forEach(p=>{p.visible=false;scene.add(p)});
const STK_DECK=[[['pg7','BIG2'],['pg10','FOUR'],['pg8','TWO2'],['pg1','BIG2']],[['pg8','TWO2'],['pg9','FOUR'],['pg7','BIG2'],['pg10','FOUR']]];
let deckCards=null,stkCards=null;
function buildDeck(){deckCards=mkDeck(hero,DECK);stkCards=STK.map((p,i)=>mkDeck(p,STK_DECK[i]))}
/** the cards of [list] dropping onto [host] page by page, [d] seconds behind the beat; [first] = what the screen shows before */
function runDeck(host,cards,list,t,d,first){const u0=t-d;
  if(u0<DECK_T[0]||!cards){setScr(host,first);return}
  const i=step(DECK_T,u0),T0=DECK_T[i],T1=DECK_T[i+1]??13.3,cs=cards[i],land=T0+.07*(cs.length-1)+.34,off=eio(lin(u0,T1-.2,T1));
  setScr(host,u0>=land?fr(list[i][0],0):i?fr(list[i-1][0],0):first);
  cs.forEach((c,j)=>{const u=u0-T0-.07*j,a=eo(lin(u,0,.34));c.visible=u>0;c.material.opacity=lin(u,0,.1)*(1-off);
    c.position.set(c.userData.x,c.userData.y+.5*(1-a),2.4*(1-a)+1.1*off);c.scale.setScalar(mix(1.07,1,a)*(1+.03*off))})}
""" + s[b:]
rep("...DECK.map(d=>fr(d[0],0))])].map(load));buildDeck();", "...[1,2,3,4,5,6,7,8,9,10].map(i=>fr('pg'+i,0))])].map(load));buildDeck();")
rep("if(deckCards)deckCards.flat().forEach(c=>c.visible=false);", "STK.forEach(p=>p.visible=false);if(deckCards)[deckCards,stkCards].flat(3).forEach(c=>c.visible=false);")
# camera: far enough for three phones, looking a little below the middle so the caption stays clear
rep("    P.lerp(new THREE.Vector3(-14.5,3,58),q);L.lerp(new THREE.Vector3(0,0,0),q);", "    P.lerp(new THREE.Vector3(-19,-4,76),q);L.lerp(new THREE.Vector3(0,-6,0),q);")
rep("""      const c=lin(t,9.5,13),yaw=mix(-14,13,c)*DEG,z=mix(60,56,c);
      P.set(Math.sin(yaw)*z,mix(3,1.5,c),Math.cos(yaw)*z);L.set(0,0,0);hero.rotation.set(0,0,0)}""", """      const c=lin(t,9.5,13),yaw=mix(-14,13,c)*DEG,z=mix(78,74,c);
      P.set(Math.sin(yaw)*z,mix(-4,-5,c),Math.cos(yaw)*z);L.set(0,-6,0);hero.rotation.set(0,0,0)}""")
a = s.index("    if(t<DECK_T[0]||!deckCards)setScr(hero,fr(FACE[0][0],t));"); b = s.index("    rim.intensity=1.6*lin(t,9,9.6);rim.position.set(50,30,-30);")
s = s[:a] + """    runDeck(hero,deckCards,DECK,t,0,fr(FACE[0][0],t));
    {const a=eo(lin(t,8.7,9.5));STK.forEach((p,i)=>{p.visible=a>0;p.position.set(0,STK_Y[i]+(1-a)*Math.sign(STK_Y[i])*28,0);p.rotation.copy(hero.rotation);
      runDeck(p,stkCards&&stkCards[i],STK_DECK[i],t,.12*(i+1),fr(i?'f_modular':'f_big_analog',t))})}
""" + s[b:]
# colour / font: the same sweep, three phones, three different looks at any moment
rep("""      P.set(Math.sin(ang)*r,mix(.6,1.6,sw),Math.cos(ang)*r);L.set(mix(4.5,0,sw),0,0);hero.rotation.set(.03,0,0);
      setScr(hero,fr(LOOKS[clamp(Math.floor((t-13)/.42),0,5)][0],0));""", """      P.set(Math.sin(ang)*r*1.3,mix(-5.2,-4.4,sw),Math.cos(ang)*r*1.3);L.set(mix(4.5,0,sw),-6,0);hero.rotation.set(.03,0,0);
      {const li=clamp(Math.floor((t-13)/.42),0,5);setScr(hero,fr(LOOKS[li][0],0));
        STK.forEach((p,i)=>{p.visible=true;p.position.set(0,STK_Y[i],0);p.rotation.copy(hero.rotation);setScr(p,fr(LOOKS[(li+2+2*i)%6][0],0))})}""")

# 4 hinges: smooth capsules, softer highlights
rep("const capMat=new THREE.MeshPhysicalMaterial({color:0x8f8b84,metalness:1,roughness:.3,envMapIntensity:1.4});", "const capMat=new THREE.MeshPhysicalMaterial({color:0xaaa69e,metalness:1,roughness:.52,envMapIntensity:.95});")
rep("const cap=new THREE.Mesh(new THREE.BoxGeometry(.62,.1,.3),capMat);cap.position.set(0,sy*(FOLD_H/2+.2+.012),0);", "const cap=new THREE.Mesh(new THREE.CapsuleGeometry(.085,.62,10,24),capMat);cap.rotation.z=Math.PI/2;cap.position.set(0,sy*(FOLD_H/2+.18+.03),0);")
rep("const spine=new THREE.Mesh(new THREE.CylinderGeometry(.42,.42,FW-1.5,32),new THREE.MeshPhysicalMaterial({color:0xa5a199,metalness:1,roughness:.3,envMapIntensity:1.5}));",
    "const spine=new THREE.Mesh(new THREE.CapsuleGeometry(.4,FW-2.5,14,36),new THREE.MeshPhysicalMaterial({color:0xaaa69e,metalness:1,roughness:.52,envMapIntensity:.95}));")
a = s.index("const hingeBar=new THREE.Mesh(new THREE.CylinderGeometry(.16,.16,TW-1.9,20),tentMat);"); b = s.index("\n", s.index("for(const sx of [-1,1]){const kn=", a))
s = s[:a] + "const hingeBar=new THREE.Mesh(new THREE.CapsuleGeometry(.21,TW-2,14,36),new THREE.MeshPhysicalMaterial({color:0x8f8b85,metalness:1,roughness:.52,envMapIntensity:.7}));hingeBar.rotation.z=Math.PI/2;mood.add(hingeBar);" + s[b:]
rep('line="살짝 펼치면, 무드등이 됩니다."', 'line="펼치면, 무드등."')
rep('line="불을 끄면, 은은하게."', 'line="불을 끄면, 은은하게"')
io.open(os.path.join(REEL, "reel5.html"), "w", encoding="utf-8", newline="\n").write(s)
print("reel5.html")
