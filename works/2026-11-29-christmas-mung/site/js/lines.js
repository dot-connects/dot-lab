// What the villagers and Santa say (operator 2026-11-29: scripted lines, no AI). Korean and English; the other four
// languages fall back to English. {m} = tree height, {name} = speaker. A villager's mood decides their lines.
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
export const LINES = LANG === "ko" ? KO : EN;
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
