// What the villagers and Santa say (operator 2026-11-29: scripted lines, no AI), in all six languages, picked by where
// the visitor is (i18n.js). {m} = tree height, {name} = speaker. A villager's mood decides their lines.
import { LANG } from "./i18n.js";

const KO = {
  names: ["말랑", "콩고물", "설기", "인절미", "꿀떡", "쑥떡", "가래", "바람떡", "찹쌀", "송편", "백설", "경단", "증편", "개피"],
  moods: [
    ["하암… 불 앞에 앉으면 눈이 저절로 감겨.", "멍때리는 것도 재능이래. 난 천재야.", "트리 자라는 소리 들려? …나도 안 들려.", "겨울엔 말랑해지기 딱 좋아.", "조금만 더 앉아 있다 갈게."],
    ["저 꼭대기 별, 누가 달았는지 알아? 아무도 모른대!", "장식 몇 개인지 세다가 까먹었어.", "산타 썰매는 어디서 충전할까?", "눈송이는 다 모양이 다르대. 우리 떡도 그래!", "너 여기 처음이야? 어디서 왔어?"],
    ["아… 안녕.", "내 장식 저기 있어. 찾지 마…", "말 걸어 줘서 고마워.", "같이 앉아 있어도 돼?", "…눈 예쁘다."],
    ["들었어? 산타가 어제 눈밭에서 넘어졌대. 안 아팠대.", "모닥불 셋 중에 왼쪽 게 제일 따뜻해. 비밀이야.", "어제 털뭉치가 내 모자 물고 갔어.", "밤에 오면 전구가 반짝반짝해. 꼭 봐!", "트리 10미터 되면 무슨 일 생긴대. 아마도."],
    ["추운데 와 줘서 고마워.", "오늘 하루 수고했어.", "여기선 아무것도 안 해도 돼.", "같이 멍때리면 트리가 더 빨리 자라.", "따뜻한 데 앉아. 저기 불 옆."],
    ["눈싸움 할래? 눈덩이 버튼 눌러 봐!", "나 잡아 봐라~", "산타 수염 진짜일까? 당겨 볼까?", "너 등에 눈 묻었어. 히히.", "내가 제일 말랑해. …농담이야."],
  ],
  night: "밤엔 별이 진짜 많아. 위 봐 봐.", tall: "트리가 {m}m래! 우리가 키운 거야.", mine: "네 장식 봤어. 예쁘더라!", first: "처음 왔구나! 불 앞에 가만히 앉아 봐.",
  more: "또 얘기해", bye: "안녕", talkTo: "말 걸기",
  santa: {
    name: "산타",
    first: "호호호! 처음 왔구나. 환영 선물 하나 줄게.",
    ready: "호호! 1분 멍때렸구나. 착한 떡에게 선물이야.",
    needMung: "모닥불이나 트리 앞에 1분만 가만히 앉아 있다 오렴. 그럼 선물 줄게.",
    done: "오늘 선물은 벌써 줬단다. 내일 또 오렴. 호호.",
    chat: ["썰매는 힘들어. 걷는 게 좋아.", "루돌프는 지금 낮잠 자는 중이야.", "올해 착한 떡 목록에 네 이름 있더라.", "네가 그린 장식, 트리에서 잘 보여.", "눈싸움은 좋지만 나한텐 살살 던지렴."],
    take: "선물 받기", got: "자, 받으렴! 장식함에 넣어 뒀어.",
    sky: "호호호! 지금은 썰매 타는 중. {s}초 뒤에 내려갈게.",
    hit: ["호호! 차갑구나!", "이 녀석!", "수염에 눈 들어갔다!"],
  },
  hitBack: ["앗 차가워!", "받아라!", "히히 맞았지?", "으악!", "나도 던진다!"],
};
const EN = {
  names: ["Mallang", "Kongomul", "Seolgi", "Injeolmi", "Kkuldeok", "Ssukdeok", "Garae", "Baram", "Chapssal", "Songpyeon", "Baekseol", "Gyeongdan", "Jeungpyeon", "Gaepi"],
  moods: [
    ["Yawn… by the fire my eyes just close.", "Zoning out is a talent. I'm a genius.", "Can you hear the tree grow? …Me neither.", "Winter is perfect for getting soft.", "I'll sit a little longer."],
    ["Who put the star on top? Nobody knows!", "I lost count of the ornaments.", "Where does Santa charge his sleigh?", "Every snowflake is different. Like us!", "Is this your first time here?"],
    ["Oh… hi.", "My ornament is up there. Don't look…", "Thanks for talking to me.", "Can I sit with you?", "…the snow is pretty."],
    ["Did you hear? Santa slipped in the snow. He's fine.", "The left fire is the warmest. Secret.", "A fluff ran off with my hat yesterday.", "Come at night, the lights twinkle!", "Something happens when the tree hits 10 m. Probably."],
    ["Thanks for coming out in the cold.", "You did well today.", "You don't have to do anything here.", "Zone out together and the tree grows faster.", "Sit somewhere warm. By the fire."],
    ["Snowball fight? Press the snowball button!", "Catch me if you can~", "Is Santa's beard real? Should I pull it?", "You've got snow on your back. Hehe.", "I'm the softest one. …Kidding."],
  ],
  night: "So many stars at night. Look up.", tall: "The tree is {m} m! We grew that.", mine: "I saw your ornament. Lovely!", first: "First time? Sit still by a fire.",
  more: "Talk more", bye: "Bye", talkTo: "talk",
  santa: {
    name: "Santa",
    first: "Ho ho ho! First time here? A welcome gift for you.",
    ready: "Ho ho! You zoned out a whole minute. A gift for a good rice cake.",
    needMung: "Sit still by a fire or the tree for a minute, then come back for a gift.",
    done: "You had today's gift already. Come back tomorrow. Ho ho.",
    chat: ["The sleigh is tiring. I like walking.", "Rudolph is napping right now.", "Your name is on this year's nice list.", "Your ornament looks great on the tree.", "Snowballs are fine, but go easy on me."],
    take: "Take the gift", got: "Here you go! It's in your ornament box.",
    sky: "Ho ho ho! I'm on the sleigh. Down in {s} s.",
    hit: ["Ho ho! That's cold!", "Why, you!", "Snow in my beard!"],
  },
  hitBack: ["Cold!", "Take that!", "Hehe, got you?", "Argh!", "My turn!"],
};
const JA = {
  names: ["マルラン", "コンゴムル", "ソルギ", "インジョルミ", "クルトック", "スクトック", "カレ", "パラム", "チャプサル", "ソンピョン", "ペクソル", "キョンダン", "チュンピョン", "ケピ"],
  moods: [
    ["ふわぁ…火の前だと目が勝手に閉じちゃう。", "ぼーっとするのも才能だって。ぼく天才。", "ツリーが伸びる音、聞こえる？…ぼくも聞こえない。", "冬はもちもちになるのにちょうどいい。", "もう少し座ってから行くね。"],
    ["てっぺんの星、だれが付けたか知ってる？だれも知らないんだって！", "飾りを数えてたら忘れちゃった。", "サンタのソリってどこで充電するのかな？", "雪の結晶はぜんぶ形がちがうんだって。ぼくらもね！", "ここは初めて？どこから来たの？"],
    ["あ…こんにちは。", "ぼくの飾り、あそこにあるの。見ないで…", "話しかけてくれてありがとう。", "いっしょに座ってもいい？", "…雪、きれいだね。"],
    ["聞いた？サンタが昨日、雪で転んだんだって。平気だって。", "三つのたき火のうち左のがいちばんあったかい。ないしょね。", "昨日、毛玉にぼうしを持っていかれた。", "夜に来ると電球がキラキラするよ。見てね！", "ツリーが10mになると何か起きるらしい。たぶん。"],
    ["寒いのに来てくれてありがとう。", "今日もおつかれさま。", "ここでは何もしなくていいんだよ。", "いっしょにぼーっとするとツリーが早く伸びるよ。", "あったかい所に座って。あの火のそば。"],
    ["雪合戦する？雪玉ボタンを押してみて！", "つかまえてごらん～", "サンタのひげって本物かな？引っぱってみる？", "背中に雪ついてるよ。ふふ。", "ぼくがいちばんもちもち。…じょうだん。"],
  ],
  night: "夜は星がほんとに多いよ。上を見て。", tall: "ツリーが{m}mだって！みんなで育てたんだ。", mine: "きみの飾り見たよ。かわいかった！", first: "初めてだね！火の前でじっと座ってみて。",
  more: "もっと話す", bye: "またね", talkTo: "話しかける",
  santa: {
    name: "サンタ",
    first: "ホッホッホー！初めてだね。歓迎のプレゼントをあげよう。",
    ready: "ホッホー！1分ぼーっとしたね。いい子にプレゼントだ。",
    needMung: "たき火かツリーの前で1分じっと座っておいで。そしたらプレゼントをあげよう。",
    done: "今日のプレゼントはもうあげたよ。また明日おいで。ホッホー。",
    chat: ["ソリは疲れるんだ。歩くほうが好きさ。", "トナカイは今お昼寝中だよ。", "今年のいい子リストにきみの名前があったよ。", "きみの描いた飾り、ツリーでよく見えるよ。", "雪合戦はいいけど、わしにはやさしく投げておくれ。"],
    take: "プレゼントをもらう", got: "さあ、どうぞ！飾り箱に入れておいたよ。",
    sky: "ホッホッホー！今はソリの上。{s}秒後に降りるよ。",
    hit: ["ホッホー！冷たいな！", "こらっ！", "ひげに雪が入った！"],
  },
  hitBack: ["つめたっ！", "おかえしだ！", "ふふ、当たった？", "うわぁ！", "ぼくも投げる！"],
};
const ZH = {
  names: ["软软", "豆粉", "白雪糕", "糯米糕", "蜜糕", "艾糕", "年糕条", "风糕", "糯糯", "松饼", "白雪", "团子", "蒸糕", "皮皮"],
  moods: [
    ["哈欠…坐在火边眼睛就自己闭上了。", "发呆也是一种天赋。我是天才。", "听得到树长高的声音吗？…我也听不到。", "冬天最适合变软乎乎了。", "我再坐一会儿就走。"],
    ["知道树顶的星星是谁挂的吗？谁都不知道！", "数装饰数到一半忘了。", "圣诞老人的雪橇在哪儿充电呢？", "每片雪花形状都不一样。我们也是！", "你是第一次来吗？从哪儿来的？"],
    ["啊…你好。", "我的装饰在那边。别找…", "谢谢你跟我说话。", "可以一起坐吗？", "…雪真好看。"],
    ["听说了吗？圣诞老人昨天在雪地摔了一跤，没事。", "三堆篝火里左边那堆最暖和。秘密哦。", "昨天一团毛球把我的帽子叼走了。", "晚上来的话灯会一闪一闪的，一定要看！", "听说树长到10米会发生什么事。大概吧。"],
    ["这么冷还来，谢谢你。", "今天辛苦啦。", "在这里什么都不用做。", "一起发呆，树会长得更快。", "坐到暖和的地方吧，那边火旁边。"],
    ["打雪仗吗？按一下雪球按钮！", "来抓我呀～", "圣诞老人的胡子是真的吗？拉一下试试？", "你背上有雪哦。嘻嘻。", "我是最软的。…开玩笑的。"],
  ],
  night: "晚上星星真多，抬头看看。", tall: "树已经{m}米啦！是我们一起养大的。", mine: "我看到你的装饰了，好可爱！", first: "第一次来呀！在火边静静坐一会儿吧。",
  more: "再聊聊", bye: "再见", talkTo: "搭话",
  santa: {
    name: "圣诞老人",
    first: "吼吼吼！第一次来吧？送你一份见面礼。",
    ready: "吼吼！你发呆了一分钟呢。好孩子的礼物。",
    needMung: "去篝火或树前静静坐一分钟再来吧，我就送你礼物。",
    done: "今天的礼物已经给过啦。明天再来吧。吼吼。",
    chat: ["坐雪橇好累，我更喜欢走路。", "驯鹿现在在午睡。", "今年的好孩子名单上有你的名字。", "你画的装饰在树上很显眼。", "打雪仗可以，对我要轻一点哦。"],
    take: "收下礼物", got: "来，拿着！放进你的装饰盒了。",
    sky: "吼吼吼！我正在坐雪橇，{s}秒后下来。",
    hit: ["吼吼！好冰！", "你这小家伙！", "雪进胡子里了！"],
  },
  hitBack: ["好冰！", "看招！", "嘻嘻，打中了吧？", "哇啊！", "轮到我了！"],
};
const ES = {
  names: EN.names,
  moods: [
    ["Bostezo… junto al fuego se me cierran los ojos.", "Quedarse en blanco es un talento. Soy un genio.", "¿Oyes crecer el árbol? …Yo tampoco.", "El invierno es perfecto para ablandarse.", "Me quedo un ratito más."],
    ["¿Quién puso la estrella de arriba? ¡Nadie lo sabe!", "Perdí la cuenta de los adornos.", "¿Dónde cargará Papá Noel su trineo?", "Cada copo de nieve es distinto. ¡Como nosotros!", "¿Es tu primera vez aquí? ¿De dónde vienes?"],
    ["Ah… hola.", "Mi adorno está allí arriba. No lo mires…", "Gracias por hablarme.", "¿Me puedo sentar contigo?", "…la nieve es bonita."],
    ["¿Sabías? Papá Noel se resbaló en la nieve ayer. Está bien.", "La hoguera de la izquierda es la más cálida. Secreto.", "Ayer una bola de pelo se llevó mi gorro.", "¡Ven de noche, las luces brillan!", "Algo pasa cuando el árbol llega a 10 m. Creo."],
    ["Gracias por venir con este frío.", "Hoy lo hiciste bien.", "Aquí no tienes que hacer nada.", "Si nos quedamos en blanco juntos, el árbol crece más rápido.", "Siéntate en un sitio cálido. Junto al fuego."],
    ["¿Guerra de nieve? ¡Pulsa el botón de la bola!", "¡Atrápame si puedes!", "¿La barba de Papá Noel es de verdad? ¿Tiramos?", "Tienes nieve en la espalda. Jiji.", "Soy el más blandito. …Es broma."],
  ],
  night: "De noche hay muchísimas estrellas. Mira arriba.", tall: "¡El árbol mide {m} m! Lo hicimos crecer juntos.", mine: "Vi tu adorno. ¡Precioso!", first: "¡Primera vez! Siéntate quieto junto al fuego.",
  more: "Hablar más", bye: "Adiós", talkTo: "hablar",
  santa: {
    name: "Papá Noel",
    first: "¡Jo, jo, jo! ¿Primera vez aquí? Un regalo de bienvenida.",
    ready: "¡Jo, jo! Te quedaste un minuto en blanco. Un regalo para ti.",
    needMung: "Siéntate quieto un minuto junto al fuego o al árbol y vuelve por tu regalo.",
    done: "Hoy ya te di tu regalo. Vuelve mañana. Jo, jo.",
    chat: ["El trineo cansa. Prefiero caminar.", "Los renos están durmiendo la siesta.", "Tu nombre está en la lista de los buenos.", "Tu adorno se ve genial en el árbol.", "Bolas de nieve sí, pero suavecito conmigo."],
    take: "Recibir el regalo", got: "¡Toma! Está en tu caja de adornos.",
    sky: "¡Jo, jo, jo! Estoy en el trineo. Bajo en {s} s.",
    hit: ["¡Jo, jo! ¡Qué frío!", "¡Pero bueno!", "¡Nieve en mi barba!"],
  },
  hitBack: ["¡Frío!", "¡Toma esa!", "Jiji, ¿te di?", "¡Aah!", "¡Me toca!"],
};
const PT = {
  names: EN.names,
  moods: [
    ["Bocejo… perto do fogo meus olhos fecham sozinhos.", "Ficar no vácuo é um talento. Sou um gênio.", "Dá pra ouvir a árvore crescer? …Eu também não.", "O inverno é perfeito pra ficar molinho.", "Vou ficar sentado mais um pouco."],
    ["Quem colocou a estrela lá em cima? Ninguém sabe!", "Perdi a conta dos enfeites.", "Onde o Papai Noel carrega o trenó?", "Cada floco de neve é diferente. Igual a gente!", "É sua primeira vez aqui? De onde você veio?"],
    ["Ah… oi.", "Meu enfeite está lá em cima. Não olha…", "Obrigado por falar comigo.", "Posso sentar com você?", "…a neve está bonita."],
    ["Sabia? O Papai Noel escorregou na neve ontem. Está bem.", "A fogueira da esquerda é a mais quentinha. Segredo.", "Ontem um pompom levou meu gorro.", "Vem de noite, as luzes piscam!", "Algo acontece quando a árvore chega a 10 m. Acho."],
    ["Obrigado por vir nesse frio.", "Você foi bem hoje.", "Aqui você não precisa fazer nada.", "Se ficarmos no vácuo juntos, a árvore cresce mais rápido.", "Senta num lugar quentinho. Perto do fogo."],
    ["Guerra de neve? Aperta o botão da bola!", "Me pega se puder!", "A barba do Papai Noel é de verdade? Vamos puxar?", "Tem neve nas suas costas. Hihi.", "Eu sou o mais molinho. …Brincadeira."],
  ],
  night: "À noite tem muitas estrelas. Olha pra cima.", tall: "A árvore tem {m} m! Nós que fizemos crescer.", mine: "Vi seu enfeite. Lindo!", first: "Primeira vez! Senta quietinho perto do fogo.",
  more: "Falar mais", bye: "Tchau", talkTo: "falar",
  santa: {
    name: "Papai Noel",
    first: "Ho, ho, ho! Primeira vez aqui? Um presente de boas-vindas.",
    ready: "Ho, ho! Você ficou um minuto no vácuo. Um presente pra você.",
    needMung: "Fica sentado quietinho um minuto perto do fogo ou da árvore e volta pelo presente.",
    done: "Hoje você já ganhou o presente. Volta amanhã. Ho, ho.",
    chat: ["O trenó cansa. Prefiro andar.", "As renas estão tirando um cochilo.", "Seu nome está na lista dos bonzinhos.", "Seu enfeite está lindo na árvore.", "Bola de neve pode, mas devagar comigo."],
    take: "Pegar o presente", got: "Aqui está! Guardei na sua caixa de enfeites.",
    sky: "Ho, ho, ho! Estou no trenó. Desço em {s} s.",
    hit: ["Ho, ho! Que frio!", "Ora, ora!", "Neve na minha barba!"],
  },
  hitBack: ["Frio!", "Toma!", "Hihi, acertei?", "Aaah!", "Minha vez!"],
};
export const LINES = { ko: KO, en: EN, ja: JA, zh: ZH, es: ES, pt: PT }[LANG] || EN;
export const fill = (s, v = {}) => s.replace(/\{(\w+)\}/g, (_, k) => v[k] ?? "");
const pick = a => a[Math.floor(Math.random() * a.length)];

/** A villager: name and mood from its index; lines rotate so a second chat says something new. */
export function villager(i) {
  const L = LINES, mood = L.moods[i % L.moods.length];
  let k = Math.floor(Math.random() * mood.length);
  return {
    name: L.names[i % L.names.length],
    /** ctx: { night, treeM, hasMine, newbie } */
    line(ctx) {
      const extra = [];
      if (ctx.night) extra.push(L.night);
      if (ctx.treeM >= 5) extra.push(fill(L.tall, { m: ctx.treeM.toFixed(1) }));
      if (ctx.hasMine) extra.push(L.mine);
      if (ctx.newbie) extra.push(L.first);
      if (extra.length && Math.random() < 0.3) return pick(extra);
      return mood[k++ % mood.length];
    },
  };
}
export const santaChat = () => pick(LINES.santa.chat);
export const santaHit = () => pick(LINES.santa.hit);
export const hitBack = () => pick(LINES.hitBack);
