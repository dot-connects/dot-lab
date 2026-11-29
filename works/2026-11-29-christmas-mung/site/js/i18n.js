// Six languages from the browser (D25). Phrases are picked by index, so an ornament shows in each viewer's language.
const L = {
  ko: {
    santaHi: "🎅 호호! 1분 멍때린 친구에게 하루 한 번 선물을 줘요", santaSky: "🎅 앉아서 멍때리면 썰매에서 선물이 떨어져요", santaDone: "🎅 오늘 선물은 받았어요. 내일 또 만나요",
    best: "최고",
    back: "‹ 시켜본 것들",
    boothNote: "사진 한 장(강아지·고양이·사람)으로 털뭉치를 만들어 마을에 풀어 줘요. 사진은 폰 밖으로 나가지 않고 색만 남아요.",
    title: "떡마을 크리스마스", tree: "🎄 {m}m · 다 같이 멍 {h} · {n}명", mungFire: "🔥 모닥불 멍 {t}", mungTree: "🎄 트리 멍 {t}",
    hoursUnit: "시간", gift: "🎁 산타 선물: {name}", got: "🎁 장식을 받았어요: {name}", bag: "장식함", invite: "친구 초대",
    invited: "링크를 복사했어요. 친구가 들어와 1분 멍때리면 장식 + 모양 그리기를 받아요", sound: "소리", hint: "땅을 탭하면 걸어가요. 3초 가만있으면 앉아서 멍때려요",
    paint: "손가락으로 무늬를 그려요", shape: "장식 모양을 그려요", phrasePick: "한마디 고르기", hang: "트리에 달기", dragHint: "트리를 탭하면 거기에 달려요",
    cancel: "닫기", report: "신고", reported: "신고했어요", empty: "아직 장식이 없어요. 앉아서 30분 멍때리거나, 산타를 만나거나, 친구를 초대해요",
    soon: "곧 열려요", opens: "12-12 오픈", booth: "털뭉치 뽑기", boothGo: "카메라로 뽑기", boothRandom: "그냥 하나 뽑기", released: "마을에 풀어 줬어요",
    tier: ["흔함", "드묾", "아주 드묾"], offline: "연결이 안 돼서 혼자 마을에 있어요",
    "orn.ball": "방울", "orn.star": "별", "orn.bell": "종", "orn.cane": "사탕 지팡이", "orn.tteok": "미니 떡", "orn.fluff": "미니 털뭉치", "orn.drawn": "내가 그린 모양",
    phrases: ["메리 크리스마스!", "행복한 연말 보내요", "올해도 수고했어요", "내년엔 다 잘 될 거예요", "건강하세요", "보고 싶어요", "눈 오는 날이 좋아요", "같이 멍때려요"],
  },
  en: {
    santaHi: "🎅 Ho ho! Zone out for a minute and I give you a gift, once a day", santaSky: "🎅 Sit and zone out: a gift drops from the sleigh", santaDone: "🎅 You got today's gift. See you tomorrow",
    best: "best",
    back: "‹ More",
    boothNote: "Turn one photo (dog, cat or person) into a fluff and let it roam the village. The photo never leaves your phone; only its colours do.",
    title: "Tteok Village Christmas", tree: "🎄 {m}m · {h} together · {n} here", mungFire: "🔥 fire gazing {t}", mungTree: "🎄 tree gazing {t}",
    hoursUnit: "h", gift: "🎁 From Santa: {name}", got: "🎁 New ornament: {name}", bag: "Ornaments", invite: "Invite",
    invited: "Link copied. When a friend comes and zones out for a minute, you get an ornament + a draw-your-shape", sound: "Sound", hint: "Tap the ground to walk. Stay still 3 s to sit and zone out",
    paint: "Paint a pattern with your finger", shape: "Draw the ornament's shape", phrasePick: "Pick a line", hang: "Hang it", dragHint: "Tap the tree to hang it there",
    cancel: "Close", report: "Report", reported: "Reported", empty: "No ornaments yet. Sit for 30 min, meet Santa, or invite a friend",
    soon: "Opening soon", opens: "Opens Dec 12", booth: "Fluff catcher", boothGo: "Catch with camera", boothRandom: "Just give me one", released: "Released into the village",
    tier: ["common", "rare", "very rare"], offline: "Offline: you're in the village alone",
    "orn.ball": "bauble", "orn.star": "star", "orn.bell": "bell", "orn.cane": "candy cane", "orn.tteok": "mini tteok", "orn.fluff": "mini fluff", "orn.drawn": "your own shape",
    phrases: ["Merry Christmas!", "Happy holidays", "You did great this year", "Next year will be good", "Stay healthy", "Miss you", "I love snowy days", "Let's zone out together"],
  },
  ja: {
    santaHi: "🎅 ほっほー!1分ぼーっとしたら1日1回プレゼント", santaSky: "🎅 座ってぼーっとするとソリからプレゼントが落ちてくるよ", santaDone: "🎅 今日のプレゼントはもう渡したよ。また明日",
    best: "最高",
    back: "‹ ほかの作品",
    boothNote: "写真1枚(犬・猫・人)からもふもふを作って村に放します。写真はスマホの外に出ず、色だけが残ります。",
    title: "おもち村のクリスマス", tree: "🎄 {m}m · みんなで{h} · {n}人", mungFire: "🔥 焚き火ぼーっと {t}", mungTree: "🎄 ツリーぼーっと {t}",
    hoursUnit: "時間", gift: "🎁 サンタから: {name}", got: "🎁 オーナメントをもらった: {name}", bag: "オーナメント", invite: "友だちを招待",
    invited: "リンクをコピーしました。友だちが来て1分ぼーっとすると、オーナメントと形づくりがもらえます", sound: "音", hint: "地面をタップで歩く。3秒じっとすると座ってぼーっと",
    paint: "指で模様を描こう", shape: "オーナメントの形を描こう", phrasePick: "ひとこと", hang: "ツリーに飾る", dragHint: "ツリーをタップするとそこに飾れます",
    cancel: "閉じる", report: "通報", reported: "通報しました", empty: "まだありません。30分座る、サンタに会う、友だちを招待",
    soon: "近日オープン", opens: "12/12 オープン", booth: "もふもふキャッチャー", boothGo: "カメラでキャッチ", boothRandom: "ひとつちょうだい", released: "村に放しました",
    tier: ["ふつう", "レア", "超レア"], offline: "オフライン:ひとりで村にいます",
    "orn.ball": "ボール", "orn.star": "星", "orn.bell": "ベル", "orn.cane": "キャンディケーン", "orn.tteok": "ミニおもち", "orn.fluff": "ミニもふもふ", "orn.drawn": "自分で描いた形",
    phrases: ["メリークリスマス!", "よいお年を", "今年もおつかれさま", "来年はきっといい年", "元気でね", "会いたいな", "雪の日が好き", "いっしょにぼーっとしよう"],
  },
  zh: {
    santaHi: "🎅 呵呵!发呆一分钟,每天送你一份礼物", santaSky: "🎅 坐下发呆,礼物会从雪橇上掉下来", santaDone: "🎅 今天的礼物已经送了,明天见",
    best: "最长",
    back: "‹ 更多",
    boothNote: "用一张照片(狗、猫或人)做一个毛球放进村子。照片不会离开手机,只留下颜色。",
    title: "年糕村的圣诞节", tree: "🎄 {m}米 · 一起发呆{h} · {n}人", mungFire: "🔥 看篝火发呆 {t}", mungTree: "🎄 看树发呆 {t}",
    hoursUnit: "小时", gift: "🎁 圣诞老人的礼物:{name}", got: "🎁 得到挂饰:{name}", bag: "挂饰", invite: "邀请朋友",
    invited: "链接已复制。朋友来了发呆一分钟,你就得到挂饰和自画形状", sound: "声音", hint: "点地面走路。静止3秒就坐下发呆",
    paint: "用手指画花纹", shape: "画出挂饰的形状", phrasePick: "选一句话", hang: "挂到树上", dragHint: "点一下树就挂在那里",
    cancel: "关闭", report: "举报", reported: "已举报", empty: "还没有挂饰。坐30分钟、遇见圣诞老人或邀请朋友",
    soon: "即将开放", opens: "12月12日开放", booth: "毛球抓抓机", boothGo: "用相机抓", boothRandom: "随便给一个", released: "放到村子里了",
    tier: ["普通", "稀有", "超稀有"], offline: "离线:你一个人在村里",
    "orn.ball": "彩球", "orn.star": "星星", "orn.bell": "铃铛", "orn.cane": "拐杖糖", "orn.tteok": "迷你年糕", "orn.fluff": "迷你毛球", "orn.drawn": "自己画的形状",
    phrases: ["圣诞快乐!", "节日快乐", "今年辛苦了", "明年一切顺利", "保重身体", "想你了", "喜欢下雪天", "一起发呆吧"],
  },
  es: {
    santaHi: "🎅 ¡Jo jo! Desconecta un minuto y te doy un regalo, una vez al día", santaSky: "🎅 Siéntate y desconecta: cae un regalo del trineo", santaDone: "🎅 Ya tienes el regalo de hoy. Hasta mañana",
    best: "récord",
    back: "‹ Más",
    boothNote: "Convierte una foto (perro, gato o persona) en un peluche que pasea por el pueblo. La foto no sale de tu móvil; solo sus colores.",
    title: "Navidad en el pueblo tteok", tree: "🎄 {m} m · {h} juntos · {n} aquí", mungFire: "🔥 mirando el fuego {t}", mungTree: "🎄 mirando el árbol {t}",
    hoursUnit: "h", gift: "🎁 De Papá Noel: {name}", got: "🎁 Nuevo adorno: {name}", bag: "Adornos", invite: "Invitar",
    invited: "Enlace copiado. Cuando un amigo venga y se quede un minuto en la luna, recibes un adorno + una forma para dibujar", sound: "Sonido", hint: "Toca el suelo para caminar. Quédate quieto 3 s para sentarte",
    paint: "Pinta un dibujo con el dedo", shape: "Dibuja la forma del adorno", phrasePick: "Elige una frase", hang: "Colgar", dragHint: "Toca el árbol para colgarlo ahí",
    cancel: "Cerrar", report: "Denunciar", reported: "Denunciado", empty: "Aún no hay adornos. Siéntate 30 min, encuentra a Papá Noel o invita a alguien",
    soon: "Muy pronto", opens: "Abre el 12 dic", booth: "Atrapa-peluches", boothGo: "Atrapar con la cámara", boothRandom: "Dame uno", released: "Suelto en el pueblo",
    tier: ["común", "raro", "muy raro"], offline: "Sin conexión: estás solo en el pueblo",
    "orn.ball": "bola", "orn.star": "estrella", "orn.bell": "campana", "orn.cane": "bastón de caramelo", "orn.tteok": "mini tteok", "orn.fluff": "mini peluche", "orn.drawn": "tu propia forma",
    phrases: ["¡Feliz Navidad!", "Felices fiestas", "Lo hiciste genial este año", "El próximo año irá bien", "Cuídate", "Te extraño", "Me encantan los días de nieve", "Vamos a estar en la luna juntos"],
  },
  pt: {
    santaHi: "🎅 Ho ho! Fique um minuto no vazio e eu te dou um presente, uma vez por dia", santaSky: "🎅 Sente e relaxe: um presente cai do trenó", santaDone: "🎅 Você já ganhou o presente de hoje. Até amanhã",
    best: "recorde",
    back: "‹ Mais",
    boothNote: "Transforme uma foto (cachorro, gato ou pessoa) em uma pelúcia que passeia pela vila. A foto não sai do celular; só as cores.",
    title: "Natal na vila tteok", tree: "🎄 {m} m · {h} juntos · {n} aqui", mungFire: "🔥 olhando a fogueira {t}", mungTree: "🎄 olhando a árvore {t}",
    hoursUnit: "h", gift: "🎁 Do Papai Noel: {name}", got: "🎁 Novo enfeite: {name}", bag: "Enfeites", invite: "Convidar",
    invited: "Link copiado. Quando um amigo vier e ficar um minuto no mundo da lua, você ganha um enfeite + uma forma para desenhar", sound: "Som", hint: "Toque no chão para andar. Fique parado 3 s para sentar",
    paint: "Pinte um desenho com o dedo", shape: "Desenhe a forma do enfeite", phrasePick: "Escolha uma frase", hang: "Pendurar", dragHint: "Toque na árvore para pendurar ali",
    cancel: "Fechar", report: "Denunciar", reported: "Denunciado", empty: "Ainda sem enfeites. Sente 30 min, encontre o Papai Noel ou convide alguém",
    soon: "Em breve", opens: "Abre 12 dez", booth: "Pega-pelúcia", boothGo: "Pegar com a câmera", boothRandom: "Me dá um", released: "Solto na vila",
    tier: ["comum", "raro", "muito raro"], offline: "Offline: você está sozinho na vila",
    "orn.ball": "bola", "orn.star": "estrela", "orn.bell": "sino", "orn.cane": "bengala doce", "orn.tteok": "mini tteok", "orn.fluff": "mini pelúcia", "orn.drawn": "sua própria forma",
    phrases: ["Feliz Natal!", "Boas festas", "Você foi ótimo este ano", "O próximo ano vai ser bom", "Se cuida", "Saudades", "Amo dias de neve", "Vamos ficar no mundo da lua juntos"],
  },
};
const pick = () => {
  const q = new URLSearchParams(location.search).get("lang");
  for (const l of [q, ...(navigator.languages || [navigator.language])].filter(Boolean)) { const k = l.toLowerCase().slice(0, 2); if (L[k]) return k; }
  return "en";
};
export const LANG = pick();
export const S = L[LANG];
export function t(key, vars = {}) { return String(S[key] ?? L.en[key] ?? key).replace(/\{(\w+)\}/g, (_, k) => vars[k] ?? ""); }
export const phrase = i => S.phrases[i] ?? "";
export const tierName = i => S.tier[i] ?? "";
export function fmtHours(h) { return (h < 10 ? h.toFixed(1) : Math.round(h).toLocaleString(LANG)) + S.hoursUnit; }
export function flag(cc) { return /^[A-Z]{2}$/.test(cc || "") ? String.fromCodePoint(...[...cc].map(c => 0x1f1a5 + c.charCodeAt(0))) : "🏳️"; }
