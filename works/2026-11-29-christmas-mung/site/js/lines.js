// What the villagers and Santa say (operator 2026-11-29: scripted lines, no AI), in all six languages, picked by where
// the visitor is (i18n.js). {m} = tree height, {s} = seconds until Santa lands. A villager's mood (index % 10) decides
// their lines; every villager is labelled just "villager" (no names).
//
// villager(i).line(ctx) reads these ctx fields (all optional, missing = off):
//   night, treeM, hasMine, newbie   — already built in main.js villagerTalk
//   santaFlying  NEW: santa.st.phase === "fly"
//   sitting      NEW: me.sitting
//   snow         NEW: snowMode
//   xmas         NEW: clock().xmas   (falls back to the real date when missing)
//   hour         NEW: new Date().getHours()   (falls back to the real clock when missing)
import { LANG } from "./i18n.js";

const KO = {
  villager: "마을 주민",
  welcome: ["반가워!", "새 친구다!", "💛", "어서 와!", "털이 복슬복슬해!", "같이 놀자!"],   // villagers near a new fluff (operator 12-02 mockup 5 C)
  moods: [
    // 0 sleepy
    ["하암… 불 앞에 앉으면 눈이 저절로 감겨.", "멍때리는 것도 재능이래. 난 천재야.", "트리 자라는 소리 들려? …나도 안 들려.", "조금만 더 앉아 있다 갈게. 아마 한참.", "꿈에서도 멍때렸어. 두 배로 쉰 셈이지.", "눈 감고 있던 거 아니야. 생각한 거야.", "담요 한 장만 있으면 여기서 살 수 있어.", "불멍 오 분이면 낮잠 한 시간이래.", "말 걸어 줘서 깼다. 고마워… 아마도.", "하품 옮았지? 방금 너도 했어.", "오늘 목표: 아무것도 안 하기. 순항 중.", "눈이 소복소복… 자장가 같지 않아?"],
    // 1 curious
    ["저 꼭대기 별, 누가 달았는지 알아?", "장식 몇 개인지 세다가 까먹었어. 또.", "산타 썰매는 어디서 충전할까?", "눈송이는 다 모양이 다르대. 우리도 그래!", "너 어디서 왔어? 거기도 눈 와?", "눈사람은 밤에 뭐 할까? 궁금해.", "털뭉치들은 왜 맨날 저 들판에만 있지?", "저 집 창문은 왜 항상 노랄까?", "모닥불은 왜 셋이야? 넷이면 안 되나?", "네 장식엔 뭐 그렸어? 나만 알려 줘.", "루돌프 코는 건전지일까, 자가발전일까?", "눈 맛 본 적 있어? 난 방금 봤어."],
    // 2 shy
    ["아… 안녕.", "내 장식 저기 있어. 찾지 마…", "말 걸어 줘서 고마워.", "같이 앉아 있어도 돼?", "…눈 예쁘다.", "나 원래 말 잘 안 해. 오늘은 해 볼게.", "사람 많으면 트리 뒤에 숨어 있어.", "너 옆에 있으니까 덜 추워.", "방금 웃은 거 아니야. 추워서 그래.", "또 말 걸어 줘도 돼. 진짜로.", "눈싸움은 무서워. 구경만 할래.", "…(고개 끄덕)"],
    // 3 gossip
    ["들었어? 산타가 눈밭에서 넘어졌대. 괜찮대.", "모닥불 중에 하나가 제일 따뜻해. 비밀.", "어제 털뭉치가 내 모자 물고 갔어.", "눈사람 하나가 자꾸 방향을 바꾼대.", "산타는 아침마다 수염을 백 번 빗는대.", "저 굴뚝 연기 냄새 맡아 봤어? 코코아야.", "루돌프가 썰매 끌다 졸았대. 쉿.", "꼭대기 별이 밤마다 조금씩 돈대.", "누가 장식 하나에 하트만 열 개 그렸대.", "가로등 하나가 혼자 깜빡거려. 수줍은가 봐.", "산타가 눈덩이 맞고 웃었대. 진짜야.", "너만 알아. 나 눈사람이랑 친해."],
    // 4 warm
    ["추운데 와 줘서 고마워.", "오늘 하루 수고했어.", "여기선 아무것도 안 해도 돼.", "같이 멍때리면 트리가 더 빨리 자라.", "따뜻한 데 앉아. 저기 불 옆.", "바쁜 날이었지? 여기선 천천히 해.", "잘하고 있어. 그냥 그렇다고.", "손 시리면 불 쬐고 가.", "네가 오니까 마을이 좀 밝아졌어.", "쉬는 것도 일이야. 오늘 일 잘했네.", "말 안 해도 괜찮아. 옆에 있을게.", "오늘 제일 잘한 일? 여기 온 거."],
    // 5 playful
    ["눈싸움 할래? 눈덩이 버튼 눌러 봐!", "나 잡아 봐라~", "산타 수염 진짜일까? 당겨 볼까?", "너 등에 눈 묻었어. 히히.", "내가 제일 말랑해. …농담이야. 진짜야.", "눈사람한테 코 하나 더 붙였어. 쉿.", "술래잡기 하자. 네가 술래!", "트리 뒤에서 놀래키려다 실패했어.", "눈밭에 누워서 천사 만들었어. 동그란 거.", "털뭉치 사이에 숨으면 아무도 몰라.", "굴러가면 더 빨라. 해 봐!", "진지하게 말하는 건데… 히히 장난이야."],
    // 6 snacks
    ["불 앞엔 군고구마가 딱인데.", "코코아에 마시멜로 몇 개 넣어? 난 일곱.", "눈이 설탕이면 좋겠다.", "귤 까먹으면서 멍때리면 최고야.", "붕어빵은 머리부터? 꼬리부터?", "산타 쿠키 몰래 하나 먹었어. 비밀.", "눈사람 당근 코가 맛있어 보여.", "따끈한 우유 한 잔이면 겨울도 괜찮아.", "진저브레드 쿠키는 왜 다 웃고 있을까?", "불 냄새 맡으니까 배고파졌어.", "저녁 뭐 먹었어? 난 귤 세 개.", "산타 배는 쿠키로 만든 거래."],
    // 7 dreamy
    ["눈 오는 소리, 들어 본 적 있어?", "불꽃은 매번 다른 춤을 춰.", "창문 불빛마다 이야기가 하나씩 있어.", "눈은 하늘이 보내는 조용한 편지야.", "별이 장식이면 하늘도 트리일까?", "가만히 있으면 마음도 눈처럼 쌓여.", "발자국이 금방 지워지는 게 좋아.", "오늘 공기에선 솔잎 냄새가 나.", "장식 하나하나가 누군가의 하루야.", "불빛이 흔들리면 나도 흔들려.", "겨울은 조용해서 좋아. 너도 조용하고.", "멍때리다 보면 시간이 눈처럼 녹아."],
    // 8 grumpy about the cold
    ["추워. 진짜 추워. 근데 좋아.", "누가 자꾸 눈을 뿌려? 아, 하늘이구나.", "눈덩이 맞았어. 범인 너야?", "발이 시려서 계속 깡총거리는 중.", "불 앞자리는 내 거야. …반 줄게.", "겨울 싫어. 트리 보러 매일 오긴 하지만.", "털뭉치들은 털 있어서 좋겠다.", "산타는 안 추운가? 수염 덕분인가.", "투덜거리는 거 아니야. 입이 얼었어.", "눈사람 표정이 나보다 밝아. 억울해.", "따뜻한 데 어디야? 거기 갈래.", "됐어, 그냥 같이 앉아 있자."],
    // 9 tree keeper
    ["트리는 우리가 다 같이 키우는 거야.", "가만히 앉아 있으면 트리가 쑥쑥 커.", "오늘 트리 몇 cm 컸는지 재 봤어.", "장식 걸어 봤어? 네가 그린 거로.", "트리 밑동은 내가 매일 봐. 잘 크고 있어.", "멍때린 시간이 다 트리 키가 돼.", "장식이 늘수록 무거워 보여. 행복한 무게.", "꼭대기 별 보려면 고개 아파.", "누가 그린 건지 몰라도 다 예뻐.", "트리 둘레를 세 바퀴 돌았어. 산책이야.", "사진 찍을 땐 트리 앞이 제일이야.", "너도 이제 트리 키우는 사람이야."],
  ],
  ctx: {
    night: ["밤엔 별이 진짜 많아. 위 봐 봐.", "창문마다 불 켜졌다. 다들 집에 있나 봐.", "밤 눈은 더 반짝여. 왜일까.", "이 시간까지 안 자? 나도.", "밤에 보는 불은 두 배로 따뜻해.", "쉿, 눈사람들 자는 중이야."],
    morning: ["좋은 아침! 눈 새로 쌓였어.", "아침 공기 차갑지? 정신 번쩍 들어.", "아침부터 멍때리러 왔어? 부지런하다.", "아침 해에 눈이 반짝반짝해.", "일어나자마자 트리부터 보러 왔어.", "아침엔 발자국이 없어. 네가 처음이야."],
    evening: ["해가 지니까 하늘이 분홍색이야.", "저녁엔 불이 더 예뻐 보여.", "오늘도 저물었네. 수고했어.", "슬슬 가로등 켜질 시간이야.", "저녁 냄새 나. 누가 뭐 굽나 봐.", "하루 끝엔 멍때리기가 최고야."],
    tall: ["트리가 {m}m래! 우리가 키운 거야.", "{m}m라니, 올려다보면 목 아파.", "트리 {m}m 됐어. 다 같이 앉아 있던 덕분이야.", "{m}m 트리라니, 자랑해도 되겠다.", "처음엔 작았는데 벌써 {m}m야.", "{m}m! 누가 이만큼 멍때렸어?"],
    mine: ["네 장식 봤어. 예쁘더라!", "트리에서 네 장식 반짝이더라.", "그거 네가 그린 거지? 딱 보면 알아.", "내 장식이 네 거 옆이야. 이웃이네.", "네 장식 보러 일부러 돌아왔어.", "저 장식 주인이 너구나! 반가워."],
    newbie: ["처음 왔구나! 불 앞에 가만히 앉아 봐.", "어서 와. 여긴 서두를 거 없어.", "새 얼굴이다! 반가워.", "처음엔 그냥 걸어 다녀도 돼.", "산타한테 말 걸어 봤어? 꼭 해 봐.", "트리 앞에 앉으면 트리가 자라. 해 봐."],
    sky: ["저기 봐! 산타 썰매 날아간다!", "썰매 방울 소리 들려? 하늘에서 나.", "산타 지금 하늘이야. 조금 기다려 봐.", "루돌프 코 불빛 보여? 저기!", "썰매가 트리 위를 빙 돌았어.", "산타가 위에서 손 흔든다! 흔들어 줘."],
    xmas: ["메리 크리스마스! 오늘이야, 오늘!", "불꽃 봤어? 크리스마스라서 그래.", "크리스마스엔 멍때려도 반짝반짝해.", "오늘은 다들 기분이 좋아 보여.", "메리 크리스마스. 와 줘서 고마워.", "크리스마스에 같이 있어서 좋다."],
    sit: ["쉿… 멍때리는 중이지? 나도.", "같이 가만히 있자. 말 안 해도 돼.", "앉은 자세 좋은데? 멍 고수야.", "불 보고 있으면 시간 금방 가.", "네가 앉아 있으니까 트리가 좋아해.", "방해 안 할게. 한마디만. 따뜻하지?"],
    snow: ["눈싸움 중이야? 나도 끼워 줘!", "휙! 피했다! …아, 맞았다.", "눈덩이는 꽉 뭉쳐야 멀리 가.", "나 말고 산타 맞혀 봐. 히히.", "휴전! 손 시려. …속았지?", "눈싸움은 맞아도 웃는 게 규칙이야."],
  },
  more: "또 얘기해", bye: "안녕", talkTo: "말 걸기",
  santa: {
    name: "산타",
    first: "호호호! 처음 왔구나. 환영 선물을 주마.",
    ready: "호호! 1분이나 멍때렸구나. 착한 아이에게 주는 선물이란다.",
    needMung: "모닥불이나 트리 앞에 1분만 가만히 앉아 있다 오렴. 그럼 선물을 주마.",
    done: "오늘 선물은 벌써 줬단다. 내일 또 오렴. 호호.",
    soon: "선물 꾸러미를 싸는 중이란다. 조금 있다 다시 오렴. 호호.",
    chat: ["썰매는 힘들단다. 걷는 게 더 좋아.", "루돌프는 지금 낮잠 자는 중이란다.", "올해 착한 아이 목록에 네 이름이 있더구나.", "네가 그린 장식, 트리에서 잘 보이더구나.", "눈싸움은 좋지만 나한텐 살살 던지렴.", "호호, 수염은 진짜란다. 당기지 말렴.", "쿠키는 하나만 먹었단다. 아마 둘.", "가만히 앉아 있는 것도 멋진 일이란다.", "이 마을 불빛은 늘 따뜻하구나.", "굴뚝은 좁단다. 배가 걸리거든. 호호.", "털뭉치들이 내 모자를 노리더구나.", "눈사람들은 내 오랜 친구란다.", "선물 포장은 내가 제일 서툴단다. 쉿.", "추우면 불 옆에 앉으렴. 나도 그럴 거란다.", "호호, 네 얼굴 보니 기분이 좋구나.", "썰매에서 보면 트리가 꼭 등불 같단다."],
    take: "선물 받기", got: "자, 받으렴! 장식함에 넣어 두었단다.",
    sky: "호호호! 지금은 썰매 타는 중이란다. {s}초 뒤에 내려가마.",
    hit: ["호호! 차갑구나!", "요 녀석!", "수염에 눈 들어갔다!", "호호, 산타도 맞으면 춥단다!", "좋아, 나도 던지마! 호호호!"],
  },
  hitBack: ["앗 차가워!", "받아라!", "히히 맞았지?", "으악!", "나도 던진다!", "반칙이야! …뭐, 괜찮아.", "코에 맞았어!", "복수다~", "아깝다, 거의 피했는데!", "눈 먹었어. 퉤퉤."],
};

const EN = {
  villager: "Villager",
  welcome: ["Hi there!", "A new friend!", "💛", "Welcome!", "So fluffy!", "Let's play!"],   // villagers near a new fluff (operator 12-02 mockup 5 C)
  moods: [
    ["Yawn… by the fire my eyes just close.", "Zoning out is a talent. I'm a genius.", "Can you hear the tree grow? …Me neither.", "I'll sit a little longer. Maybe a lot.", "I zoned out in my dream too. Double rest.", "My eyes weren't closed. I was thinking.", "Give me one blanket and I'll live here.", "Five minutes by the fire beats a nap.", "You woke me up. Thanks… I think.", "You just yawned. It's contagious.", "Today's goal: nothing. Going great.", "Falling snow sounds like a lullaby."],
    ["Who put the star on top? Any idea?", "I lost count of the ornaments. Again.", "Where does Santa charge his sleigh?", "No two snowflakes match. Same with us!", "Where are you from? Does it snow there?", "What do snowmen do at night, I wonder?", "Why do the fluffs only stay in that field?", "Why are those windows always so yellow?", "Why three fires? Why not four?", "What did you draw on your ornament? Tell me.", "Does Rudolph's nose run on batteries?", "Ever tasted snow? I just did."],
    ["Oh… hi.", "My ornament is up there. Don't look…", "Thanks for talking to me.", "Can I sit with you?", "…the snow is pretty.", "I don't talk much. I'll try today.", "When it's busy I hide behind the tree.", "It's less cold with you around.", "I wasn't smiling. It's just cold.", "You can talk to me again. Really.", "Snowball fights scare me. I'll watch.", "…(nods)"],
    ["Did you hear? Santa slipped in the snow. He's fine.", "One of the fires is the warmest. Secret.", "A fluff ran off with my hat yesterday.", "They say one snowman keeps turning around.", "Santa brushes his beard 100 times every morning.", "Smell that chimney? It's cocoa.", "Rudolph dozed off pulling the sleigh. Shh.", "The star on top turns a little each night.", "Someone drew ten hearts on one ornament.", "One lamp keeps blinking. Shy, maybe.", "Santa got hit by a snowball and laughed.", "Just between us: I'm friends with a snowman."],
    ["Thanks for coming out in the cold.", "You did well today.", "You don't have to do anything here.", "Zone out together and the tree grows faster.", "Sit somewhere warm. By the fire.", "Busy day? Take it slow here.", "You're doing fine. Just saying.", "Cold hands? Warm them by the fire.", "The village got brighter when you came.", "Resting counts. Good work today.", "No need to talk. I'll sit right here.", "Best thing you did today? Coming here."],
    ["Snowball fight? Press the snowball button!", "Catch me if you can~", "Is Santa's beard real? Should I tug it?", "You've got snow on your back. Hehe.", "I'm the softest one. …Kidding. Not kidding.", "I gave a snowman a second nose. Shh.", "Let's play tag. You're it!", "Tried to surprise you behind the tree. Failed.", "Made a snow angel. A round one.", "Hide among the fluffs and nobody finds you.", "Rolling is faster than walking. Try it!", "I'm being serious… hehe, no I'm not."],
    ["A fire like this needs roasted sweet potatoes.", "Marshmallows in your cocoa? I do seven.", "I wish snow were sugar.", "Clementines and zoning out. Perfect.", "Cookies: dunk or no dunk? Dunk.", "I sneaked one of Santa's cookies. Secret.", "That snowman's carrot nose looks tasty.", "A cup of warm milk fixes winter.", "Why are gingerbread men always smiling?", "The smell of the fire made me hungry.", "What was dinner? I had three clementines.", "They say Santa's belly is made of cookies."],
    ["Ever heard snow falling?", "The flames dance differently every time.", "Every lit window has a story.", "Snow is a quiet letter from the sky.", "If stars are ornaments, is the sky a tree?", "Sit still and thoughts pile up like snow.", "I like how footprints fill in so fast.", "The air smells like pine today.", "Every ornament is someone's day.", "When the firelight sways, so do I.", "Winter is quiet. So are you. I like it.", "Zoning out, time melts like snow."],
    ["Cold. So cold. But I like it.", "Who keeps throwing snow? Oh. The sky.", "I got hit by a snowball. Was it you?", "My feet are cold, so I keep hopping.", "The seat by the fire is mine. …Half is yours.", "I hate winter. I still come see the tree.", "The fluffs have fur. Lucky them.", "Isn't Santa cold? Must be the beard.", "I'm not grumbling. My mouth froze.", "That snowman looks happier than me. Unfair.", "Where's the warm spot? I'm going there.", "Fine. Let's just sit together."],
    ["We all grow this tree together.", "Sit still and the tree shoots up.", "I measured how much the tree grew today.", "Hung an ornament yet? One you drew?", "I check the trunk every day. Growing well.", "Every minute we zone out becomes tree.", "More ornaments, heavier tree. Happy weight.", "Looking up at the star hurts my neck.", "Don't know who drew them. All lovely.", "Walked around the tree three times. Exercise.", "For photos, in front of the tree is best.", "You're a tree grower now too."],
  ],
  ctx: {
    night: ["So many stars at night. Look up.", "Every window's lit. Everyone's home.", "Snow sparkles more at night. Why?", "Still up? Me too.", "A fire at night is twice as warm.", "Shh, the snowmen are sleeping."],
    morning: ["Good morning! Fresh snow.", "Cold morning air, huh? Wakes you right up.", "Zoning out this early? Impressive.", "The morning sun makes the snow glitter.", "First thing I did today: check the tree.", "No footprints yet. You're the first."],
    evening: ["The sky's going pink.", "The fires look prettier in the evening.", "Another day done. Nice work.", "Almost time for the lamps.", "Smells like dinner. Someone's baking.", "Zoning out is best at the end of the day."],
    tall: ["The tree is {m} m! We grew that.", "{m} m? My neck hurts looking up.", "{m} m now, thanks to everyone sitting.", "A {m} m tree. We can brag a little.", "It was tiny once. Now it's {m} m.", "{m} m! Who zoned out this much?"],
    mine: ["I saw your ornament. Lovely!", "Your ornament's sparkling on the tree.", "You drew that one, right? I can tell.", "Mine hangs next to yours. Neighbors!", "I walked back just to see your ornament.", "So that ornament's yours! Nice to meet you."],
    newbie: ["First time? Sit still by a fire.", "Welcome. No hurry here.", "A new face! Hi!", "You can just wander around at first.", "Talked to Santa yet? You should.", "Sit by the tree and it grows. Try it."],
    sky: ["Look! Santa's sleigh!", "Hear the sleigh bells? Up there.", "Santa's in the sky. Give him a bit.", "See Rudolph's nose glowing? There!", "The sleigh just circled the tree.", "Santa's waving! Wave back."],
    xmas: ["Merry Christmas! It's today, today!", "See the fireworks? It's Christmas.", "Even zoning out sparkles on Christmas.", "Everyone looks happy today.", "Merry Christmas. Glad you came.", "Nice to spend Christmas together."],
    sit: ["Shh… zoning out? Me too.", "Let's just be still. No need to talk.", "Nice sitting form. You're a pro.", "Watching the fire, time flies.", "The tree likes it when you sit.", "I won't bother you. Just: warm, right?"],
    snow: ["Snowball fight? Let me in!", "Dodged! …Oh. No I didn't.", "Pack it tight and it flies farther.", "Hit Santa, not me. Hehe.", "Truce! Cold hands. …Gotcha.", "Rule one: laugh when you get hit."],
  },
  more: "Talk more", bye: "Bye", talkTo: "talk",
  santa: {
    name: "Santa",
    first: "Ho ho ho! First time here? A welcome gift for you.",
    ready: "Ho ho! A whole minute of zoning out. A gift for you, little one.",
    needMung: "Sit still by a fire or the tree for a minute, then come back for a gift.",
    done: "You had today's gift already. Come back tomorrow. Ho ho.",
    soon: "I'm still wrapping your next present. Come back a little later. Ho ho.",
    chat: ["The sleigh is tiring. I like walking.", "Rudolph is having a nap right now.", "Your name is on this year's nice list.", "Your ornament looks lovely on the tree.", "Snowballs are fine, but go easy on me.", "Ho ho, the beard is real. No tugging.", "I only ate one cookie. Maybe two.", "Sitting still is a fine thing to do.", "This village's lights are always warm.", "Chimneys are narrow. My belly gets stuck. Ho ho.", "The fluffs have their eyes on my hat.", "The snowmen are old friends of mine.", "I'm the worst gift wrapper here. Shh.", "Cold? Sit by the fire. I would.", "Ho ho, seeing you cheers me up.", "From the sleigh, the tree looks like a lantern."],
    take: "Take the gift", got: "Here you go! It's in your ornament box.",
    sky: "Ho ho ho! I'm on the sleigh. Down in {s} s.",
    hit: ["Ho ho! That's cold!", "Why, you!", "Snow in my beard!", "Ho ho, Santa gets cold too!", "Right, my turn! Ho ho ho!"],
  },
  hitBack: ["Cold!", "Take that!", "Hehe, got you?", "Argh!", "My turn!", "Foul! …Okay, fine.", "Right on the nose!", "Revenge~", "So close, I almost dodged!", "Snow in my mouth. Pfft."],
};

const JA = {
  villager: "村の人",
  welcome: ["よろしくね!", "新しい友だちだ!", "💛", "いらっしゃい!", "もふもふだ!", "あそぼ!"],   // villagers near a new fluff (operator 12-02 mockup 5 C)
  moods: [
    ["ふわぁ…火の前だと目が勝手に閉じちゃう。", "ぼーっとするのも才能だって。ぼく天才。", "ツリーが伸びる音、聞こえる？…ぼくも聞こえない。", "もうちょっと座ってく。たぶん、だいぶ。", "夢の中でもぼーっとしてた。休み二倍。", "目つぶってたんじゃないよ。考えてたの。", "毛布一枚あれば、ここに住めるな。", "たき火を五分見るのは昼寝一時間ぶん。", "話しかけられて起きた。ありがと…たぶん。", "今あくびしたでしょ。うつったね。", "今日の目標：なにもしない。順調。", "しんしん降る雪、子守歌みたいだよね。"],
    ["てっぺんの星、だれが付けたか知ってる？", "飾りを数えてたら忘れちゃった。また。", "サンタのソリってどこで充電するのかな？", "雪の結晶はぜんぶ形がちがうんだって。ぼくらもね！", "どこから来たの？そっちも雪ふる？", "雪だるまって夜なにしてるんだろう。", "毛玉たち、なんであの原っぱにばかりいるの？", "あの家の窓、なんでいつも黄色いのかな。", "たき火はなんで三つ？四つじゃだめ？", "きみの飾り、なに描いたの？ないしょで教えて。", "赤鼻のトナカイの鼻って電池式かな？", "雪の味、知ってる？ぼくは今知った。"],
    ["あ…こんにちは。", "ぼくの飾り、あそこにあるの。見ないで…", "話しかけてくれてありがとう。", "いっしょに座ってもいい？", "…雪、きれいだね。", "あんまりしゃべらないんだ。今日はがんばる。", "人が多いとツリーのうしろに隠れてる。", "きみがいると、ちょっとあったかい。", "笑ってないよ。寒いだけ。", "また話しかけてもいいよ。ほんとに。", "雪合戦はこわい。見てるだけにする。", "…（こくり）"],
    ["聞いた？サンタが雪で転んだって。平気だって。", "たき火の一つがいちばんあったかい。ないしょね。", "昨日、毛玉にぼうしを持っていかれた。", "雪だるまが一つ、勝手に向きを変えるらしい。", "サンタは毎朝ひげを百回とかすんだって。", "あの煙突のにおい、かいだ？ココアだよ。", "トナカイがソリを引きながら居眠りしたって。しーっ。", "てっぺんの星、毎晩ちょっとずつ回るんだって。", "飾りにハートを十個描いた人がいるらしい。", "街灯が一本だけチカチカしてる。照れ屋かな。", "サンタ、雪玉当てられて笑ってたって。ほんと。", "きみにだけ言うね。雪だるまと友だちなんだ。"],
    ["寒いのに来てくれてありがとう。", "今日もおつかれさま。", "ここでは何もしなくていいんだよ。", "いっしょにぼーっとするとツリーが早く伸びるよ。", "あったかい所に座って。あの火のそば。", "忙しい日だった？ここではゆっくりね。", "ちゃんとやれてるよ。言いたかっただけ。", "手が冷たいなら火にあたっていって。", "きみが来て、村がちょっと明るくなった。", "休むのも大事な仕事。今日はよくできました。", "しゃべらなくていいよ。となりにいるね。", "今日いちばんの正解？ここに来たこと。"],
    ["雪合戦する？雪玉ボタンを押してみて！", "つかまえてごらん～", "サンタのひげって本物かな？引っぱってみる？", "背中に雪ついてるよ。ふふ。", "ぼくがいちばんふわふわ。…じょうだん。ほんと。", "雪だるまに鼻をもう一個つけた。しーっ。", "おにごっこしよ。きみがおに！", "ツリーのうしろで驚かそうとして失敗した。", "雪に寝ころんで天使つくった。まんまるの。", "毛玉にまざったらだれにも見つからないよ。", "転がったほうが速いよ。やってみて！", "まじめな話なんだけど…ふふ、うそ。"],
    ["たき火には焼きいもがいちばん。", "ココアにマシュマロ何個？ぼくは七個。", "雪がお砂糖だったらいいのに。", "みかん食べながらぼーっと。さいこう。", "たい焼きは頭から？しっぽから？", "サンタのクッキー、こっそり一枚食べた。", "雪だるまのにんじんの鼻、おいしそう。", "あったかいミルクがあれば冬も平気。", "ジンジャーブレッドマンってなんでみんな笑顔？", "火のにおいでおなかすいてきた。", "晩ごはん何だった？ぼくはみかん三つ。", "サンタのおなかはクッキーでできてるんだって。"],
    ["雪の降る音、聞いたことある？", "炎って毎回ちがうダンスをするね。", "窓の明かりには一つずつ物語があるよ。", "雪は空からの静かな手紙だね。", "星が飾りなら、空もツリーなのかな。", "じっとしてると、心も雪みたいに積もる。", "足あとがすぐ消えるの、好きなんだ。", "今日の空気、松の葉のにおいがする。", "飾りの一つ一つが、だれかの一日なんだね。", "火がゆれると、ぼくもゆれる。", "冬は静かでいいね。きみも静かでいい。", "ぼーっとしてると時間が雪みたいにとける。"],
    ["寒い。ほんとに寒い。でも好き。", "だれが雪をまいてるの？…空か。", "雪玉当たった。犯人はきみ？", "足が冷たくてぴょんぴょんしてる。", "火の前の席はぼくの。…半分あげる。", "冬はきらい。ツリーは毎日見に来るけど。", "毛玉たちは毛があっていいなあ。", "サンタは寒くないのかな。ひげのおかげ？", "文句じゃないよ。口がこおっただけ。", "雪だるまのほうが顔が明るい。くやしい。", "あったかい所どこ？そこ行く。", "もういいや、いっしょに座ってよ。"],
    ["このツリーはみんなで育ててるんだよ。", "じっと座ってるとツリーがぐんぐん伸びる。", "今日ツリーが何センチ伸びたか測った。", "飾り、もうかけた？自分で描いたやつ。", "根もとは毎日見てる。すくすく育ってる。", "ぼーっとした時間がぜんぶツリーの背になる。", "飾りが増えると重そう。しあわせな重さ。", "てっぺんの星を見ると首がいたい。", "だれが描いたか知らないけど、みんなかわいい。", "ツリーのまわりを三周した。散歩だよ。", "写真はツリーの前がいちばん。", "きみももうツリーを育てる仲間だね。"],
  ],
  ctx: {
    night: ["夜は星がほんとに多いよ。上を見て。", "どの窓にも明かりがついた。みんな家にいるんだね。", "夜の雪のほうがキラキラする。なんでだろ。", "まだ起きてるの？ぼくも。", "夜のたき火は二倍あったかい。", "しーっ、雪だるまたちが寝てるよ。"],
    morning: ["おはよう！雪が新しく積もったよ。", "朝の空気つめたいね。目がさめる。", "朝からぼーっとしに来たの？えらい。", "朝日で雪がキラキラしてる。", "起きてすぐツリーを見に来た。", "朝はまだ足あとがないね。きみが一番乗り。"],
    evening: ["日が沈んで空がピンク色。", "夕方のたき火はいちだんときれい。", "今日も暮れたね。おつかれさま。", "そろそろ街灯がつく時間だね。", "夕ごはんのにおいがする。だれか焼いてる。", "一日の終わりはぼーっとするのがいちばん。"],
    tall: ["ツリーが{m}mだって！みんなで育てたんだ。", "{m}mもあると見上げて首がいたい。", "ツリー{m}m。みんなで座ってたおかげだね。", "{m}mのツリーだよ。自慢していいね。", "最初は小さかったのに、もう{m}m。", "{m}m！だれがこんなにぼーっとしたの？"],
    mine: ["きみの飾り見たよ。かわいかった！", "ツリーできみの飾りが光ってたよ。", "あれ、きみが描いたでしょ？見ればわかる。", "ぼくの飾り、きみのとなり。お隣さんだね。", "きみの飾りを見にわざわざ戻ってきた。", "あの飾りの持ち主、きみだったんだ！"],
    newbie: ["初めてだね！火の前でじっと座ってみて。", "いらっしゃい。ここは急がなくていいよ。", "新しい顔だ！よろしくね。", "最初はただ歩きまわるだけでいいよ。", "サンタに話しかけた？ぜひ。", "ツリーの前に座るとツリーが伸びるよ。"],
    sky: ["見て！サンタのソリが飛んでる！", "鈴の音、聞こえる？空からだよ。", "サンタは今お空の上。ちょっと待ってて。", "トナカイの赤い鼻、見える？あそこ！", "ソリがツリーの上をくるっと回った。", "サンタが手をふってる！ふりかえして。"],
    xmas: ["メリークリスマス！今日だよ、今日！", "花火見た？クリスマスだからね。", "クリスマスはぼーっとしてもキラキラ。", "今日はみんなごきげんだね。", "メリークリスマス。来てくれてありがとう。", "クリスマスをいっしょに過ごせてうれしい。"],
    sit: ["しーっ…ぼーっとしてる？ぼくも。", "いっしょにじっとしてよう。話さなくていいよ。", "座り方がいいね。ぼーっとの達人だ。", "火を見てると時間があっという間。", "きみが座ってるとツリーがうれしそう。", "じゃましないよ。ひとことだけ。あったかいね。"],
    snow: ["雪合戦中？ぼくもまぜて！", "よけた！…あ、当たった。", "雪玉はぎゅっとにぎると遠くまで飛ぶよ。", "ぼくじゃなくてサンタを狙って。ふふ。", "休戦！手が冷たい。…うそだよ。", "当たっても笑うのがルールだよ。"],
  },
  more: "もっと話す", bye: "またね", talkTo: "話しかける",
  santa: {
    name: "サンタ",
    first: "ホッホッホー！初めてだね。歓迎のプレゼントをあげよう。",
    ready: "ホッホー！1分ぼーっとしたね。いい子にプレゼントじゃ。",
    needMung: "たき火かツリーの前で1分じっと座っておいで。そしたらプレゼントをあげよう。",
    done: "今日のプレゼントはもうあげたよ。また明日おいで。ホッホー。",
    soon: "次のプレゼントを包んでいるところだよ。少ししたらまたおいで。ホッホー。",
    chat: ["ソリは疲れるんじゃよ。歩くほうが好きでな。", "トナカイは今お昼寝中じゃよ。", "今年のいい子リストに、きみの名前があったよ。", "きみの描いた飾り、ツリーでよく見えるのう。", "雪合戦はいいが、わしにはやさしくな。", "ホッホー、ひげは本物じゃよ。引っぱらんでおくれ。", "クッキーは一枚だけ食べた。たぶん二枚。", "じっと座っているのも、すてきなことじゃよ。", "この村の明かりはいつもあったかいのう。", "煙突はせまくてな。おなかがつかえるんじゃ。", "毛玉たちがわしの帽子をねらっておる。", "雪だるまたちとは古い友だちなんじゃ。", "プレゼントの包装はわしがいちばん下手でな。ないしょじゃよ。", "寒ければ火のそばにお座り。わしもそうする。", "ホッホー、きみの顔を見ると元気が出るのう。", "ソリから見ると、ツリーはまるで灯りのようじゃ。"],
    take: "プレゼントをもらう", got: "さあ、どうぞ！飾り箱に入れておいたよ。",
    sky: "ホッホッホー！今はソリの上。{s}秒後に降りるよ。",
    hit: ["ホッホー！冷たいな！", "こらっ！", "ひげに雪が入った！", "ホッホー、サンタだって冷たいんじゃよ！", "よし、わしも投げるぞ！ホッホッホー！"],
  },
  hitBack: ["つめたっ！", "おかえしだ！", "ふふ、当たった？", "うわぁ！", "ぼくも投げる！", "反則！…まあいいか。", "鼻に当たった！", "しかえしだ～", "おしい、よけたと思ったのに！", "雪が口に入った。ぺっぺっ。"],
};

const ZH = {
  villager: "村民",
  welcome: ["你好呀!", "新朋友!", "💛", "欢迎!", "好毛茸茸!", "一起玩吧!"],   // villagers near a new fluff (operator 12-02 mockup 5 C)
  moods: [
    ["哈欠…坐在火边眼睛就自己闭上了。", "发呆也是一种天赋。我是天才。", "听得到树长高的声音吗？…我也听不到。", "我再坐一会儿。可能是一大会儿。", "我在梦里也在发呆。双倍休息。", "我没闭眼，我在思考。", "给我一条毯子，我就住这儿了。", "看火五分钟，顶得上睡一小时。", "你把我叫醒了。谢谢…大概吧。", "你刚才打哈欠了。会传染的。", "今天的目标：什么都不做。进展顺利。", "雪簌簌地下，像不像摇篮曲？"],
    ["树顶的星星是谁挂的？你知道吗？", "数装饰数到一半忘了。又忘了。", "圣诞老人的雪橇在哪儿充电呢？", "每片雪花都不一样。我们也是！", "你从哪儿来？那边也下雪吗？", "雪人晚上都在干什么呢？", "毛球们为什么总待在那片草地？", "那家的窗户为什么一直是黄的？", "为什么是三堆篝火？四堆不行吗？", "你的装饰画了什么？偷偷告诉我。", "驯鹿的红鼻子是装电池的吗？", "你尝过雪吗？我刚尝了。"],
    ["啊…你好。", "我的装饰在那边。别找…", "谢谢你跟我说话。", "可以一起坐吗？", "…雪真好看。", "我平时不太说话。今天试试。", "人多的时候我就躲在树后面。", "有你在旁边，没那么冷了。", "我没在笑，是冻的。", "你可以再来找我说话。真的。", "打雪仗好可怕，我看着就好。", "…（点点头）"],
    ["听说了吗？圣诞老人在雪地摔了一跤，没事。", "有一堆篝火最暖和。秘密哦。", "昨天一团毛球把我的帽子叼走了。", "听说有个雪人老是自己转方向。", "圣诞老人每天早上梳胡子一百下。", "闻到那个烟囱的味道了吗？是可可。", "驯鹿拉雪橇的时候打瞌睡了。嘘。", "树顶的星星每晚都会转一点点。", "有人在一个装饰上画了十颗心。", "有盏路灯老是一闪一闪，大概害羞吧。", "圣诞老人被雪球砸中还笑了。真的。", "只告诉你：我和雪人是朋友。"],
    ["这么冷还来，谢谢你。", "今天辛苦啦。", "在这里什么都不用做。", "一起发呆，树会长得更快。", "坐到暖和的地方吧，火旁边。", "今天很忙吧？在这儿慢慢来。", "你做得很好。就是想说一声。", "手冷的话，烤烤火再走。", "你来了，村子都亮了一点。", "休息也是正事。今天做得很棒。", "不说话也没关系，我陪着你。", "今天最对的事？就是来这儿。"],
    ["打雪仗吗？按一下雪球按钮！", "来抓我呀～", "圣诞老人的胡子是真的吗？拽一下？", "你背上有雪哦。嘻嘻。", "我是最软的。…开玩笑。不是开玩笑。", "我给雪人多安了一个鼻子。嘘。", "玩捉人吧。你来抓！", "本来想在树后吓你，失败了。", "躺在雪地上做了个雪天使。圆的。", "躲进毛球堆里，谁也找不到。", "滚着走更快。试试看！", "我说正经的…嘻嘻，骗你的。"],
    ["有火就该烤红薯。", "可可里放几颗棉花糖？我放七颗。", "要是雪是白糖就好了。", "边剥橘子边发呆，最棒了。", "糖葫芦先咬哪颗？最上面的！", "我偷吃了一块圣诞老人的饼干。秘密。", "雪人的胡萝卜鼻子看起来好好吃。", "一杯热牛奶，冬天就不怕了。", "姜饼人为什么都在笑？", "闻到火的味道，肚子饿了。", "你晚饭吃了啥？我吃了三个橘子。", "听说圣诞老人的肚子是饼干做的。"],
    ["你听过下雪的声音吗？", "火苗每次跳的舞都不一样。", "每扇亮着的窗户里都有一个故事。", "雪是天空寄来的安静的信。", "星星要是装饰，天空也是一棵树吗？", "静静坐着，心事也像雪一样积起来。", "我喜欢脚印很快就被盖住。", "今天的空气里有松针的味道。", "每个装饰都是某个人的一天。", "火光一晃，我也跟着晃。", "冬天很安静。你也是。真好。", "发着呆，时间像雪一样化掉了。"],
    ["冷。真冷。但我喜欢。", "谁一直在撒雪？哦，是天。", "我被雪球砸了。是你干的吗？", "脚太冷了，只好一直蹦。", "火前的位子是我的。…分你一半。", "我讨厌冬天。不过树还是天天来看。", "毛球们有毛，真好。", "圣诞老人不冷吗？靠胡子吧。", "我不是在抱怨，是嘴冻住了。", "雪人的表情比我还开心。不服。", "哪儿暖和？我去那儿。", "算了，一起坐着吧。"],
    ["这棵树是我们大家一起养的。", "静静坐着，树就噌噌长。", "我量了今天树长了几厘米。", "挂装饰了吗？挂你自己画的。", "树根我每天都看，长得很好。", "发呆的每一分钟都会变成树的高度。", "装饰越多树越沉。幸福的重量。", "看树顶的星星，脖子好酸。", "不知道是谁画的，但都好看。", "绕着树走了三圈。散步。", "拍照的话，树前面最好。", "你现在也是养树的人啦。"],
  ],
  ctx: {
    night: ["晚上星星真多，抬头看看。", "每扇窗都亮了，大家都在家呢。", "夜里的雪更亮。为什么呢？", "还没睡？我也是。", "晚上的火暖和两倍。", "嘘，雪人们在睡觉。"],
    morning: ["早上好！又积了新雪。", "早上的空气好冰，一下就清醒了。", "一大早就来发呆？真勤快。", "晨光照得雪亮晶晶的。", "一起床就先来看树。", "早上还没有脚印，你是第一个。"],
    evening: ["太阳下山了，天变成粉色。", "傍晚的篝火更好看。", "又一天过去了。辛苦啦。", "路灯快亮了。", "有饭香，谁在烤东西吧。", "一天结束时发呆最舒服。"],
    tall: ["树已经{m}米啦！是我们一起养大的。", "{m}米，抬头看脖子都酸。", "树{m}米了，多亏大家一起坐着。", "{m}米的树，可以炫耀一下了。", "一开始那么小，现在都{m}米了。", "{m}米！谁发了这么久的呆？"],
    mine: ["我看到你的装饰了，好可爱！", "你的装饰在树上闪闪发光。", "那个是你画的吧？一看就知道。", "我的装饰挨着你的。邻居！", "我特地绕回来看你的装饰。", "原来那个装饰是你的！幸会。"],
    newbie: ["第一次来呀！在火边静静坐一会儿吧。", "欢迎。这里不用着急。", "新面孔！你好呀。", "一开始随便走走就好。", "跟圣诞老人说过话了吗？去试试。", "坐在树前，树就会长。试试看。"],
    sky: ["快看！圣诞老人的雪橇在飞！", "听到铃铛声了吗？从天上来的。", "圣诞老人在天上呢，等一会儿。", "看到驯鹿的红鼻子了吗？那儿！", "雪橇刚绕着树飞了一圈。", "圣诞老人在挥手！快挥回去。"],
    xmas: ["圣诞快乐！就是今天，今天！", "看到烟花了吗？因为是圣诞节呀。", "圣诞节连发呆都闪闪发光。", "今天大家心情都好好。", "圣诞快乐。谢谢你来。", "能一起过圣诞真好。"],
    sit: ["嘘…在发呆吗？我也是。", "一起静静待着吧，不用说话。", "坐姿不错嘛，发呆高手。", "看着火，时间过得好快。", "你坐着，树好像很开心。", "不打扰你。就一句：暖和吧？"],
    snow: ["在打雪仗？带我一个！", "躲开了！…啊，被打中了。", "雪球捏紧一点能扔更远。", "别打我，去打圣诞老人。嘻嘻。", "停战！手冷了。…骗你的。", "打雪仗的规矩：被打中也要笑。"],
  },
  more: "再聊聊", bye: "再见", talkTo: "搭话",
  santa: {
    name: "圣诞老人",
    first: "吼吼吼！第一次来吧？送你一份见面礼。",
    ready: "吼吼！你发呆了一分钟呢。好孩子的礼物。",
    needMung: "去篝火或树前静静坐一分钟再来吧，我就送你礼物。",
    done: "今天的礼物已经给过啦。明天再来吧。吼吼。",
    soon: "我还在包下一份礼物呢。过一会儿再来吧。吼吼。",
    chat: ["坐雪橇好累呀，我更喜欢走路。", "驯鹿们正在午睡呢。", "今年的好孩子名单上有你的名字哦。", "你画的装饰，在树上很显眼呢。", "打雪仗可以，对我要轻一点哦。", "吼吼，胡子是真的，别拽呀。", "饼干我只吃了一块。大概两块。", "静静坐着，也是很棒的事呢。", "这个村子的灯光总是那么暖。", "烟囱太窄了，肚子会卡住。吼吼。", "毛球们一直盯着我的帽子。", "雪人们是我的老朋友了。", "包礼物我最不在行了。嘘。", "冷的话就坐到火边去，我也会的。", "吼吼，看到你我就高兴。", "从雪橇上看，这棵树像一盏灯。"],
    take: "收下礼物", got: "来，拿着！放进你的装饰盒了。",
    sky: "吼吼吼！我正在坐雪橇，{s}秒后下来。",
    hit: ["吼吼！好冰！", "你这小家伙！", "雪进胡子里了！", "吼吼，圣诞老人也怕冷呀！", "好，轮到我了！吼吼吼！"],
  },
  hitBack: ["好冰！", "看招！", "嘻嘻，打中了吧？", "哇啊！", "轮到我了！", "犯规！…算了。", "正中鼻子！", "报仇啦～", "差一点就躲开了！", "雪进嘴里了。呸呸。"],
};

const ES = {
  villager: "Vecino",
  welcome: ["¡Hola!", "¡Un amigo nuevo!", "💛", "¡Bienvenido!", "¡Qué peludito!", "¡A jugar!"],   // villagers near a new fluff (operator 12-02 mockup 5 C)
  moods: [
    ["Bostezo… junto al fuego se me cierran los ojos.", "Quedarse en blanco es un talento. Soy un genio.", "¿Oyes crecer el árbol? …Yo tampoco.", "Me quedo un ratito más. O un ratote.", "Soñé que me quedaba en blanco. Doble descanso.", "No tenía los ojos cerrados. Estaba pensando.", "Con una manta, me mudo aquí.", "Cinco minutos de fuego valen una siesta.", "Me despertaste. Gracias… creo.", "Acabas de bostezar. Se contagia.", "Meta de hoy: nada. Voy muy bien.", "La nieve cayendo suena a nana."],
    ["¿Quién puso la estrella de arriba? ¿Sabes?", "Perdí la cuenta de los adornos. Otra vez.", "¿Dónde cargará Papá Noel su trineo?", "No hay dos copos iguales. ¡Como nosotros!", "¿De dónde vienes? ¿Allí también nieva?", "¿Qué harán los muñecos de nieve de noche?", "¿Por qué las pelusas solo están en ese prado?", "¿Por qué esas ventanas siempre son amarillas?", "¿Por qué tres hogueras? ¿Por qué no cuatro?", "¿Qué dibujaste en tu adorno? Cuéntame.", "¿La nariz de Rodolfo lleva pilas?", "¿Has probado la nieve? Yo acabo de hacerlo."],
    ["Ah… hola.", "Mi adorno está allá arriba. No lo mires…", "Gracias por hablarme.", "¿Me puedo sentar contigo?", "…la nieve es bonita.", "No hablo mucho. Hoy lo intento.", "Si hay mucha gente, me escondo tras el árbol.", "Contigo cerca hace menos frío.", "No me estoy riendo. Es el frío.", "Puedes volver a hablarme. De verdad.", "Las guerras de nieve me asustan. Solo miro.", "…(asiente)"],
    ["¿Sabías? Papá Noel se resbaló en la nieve. Está bien.", "Una de las hogueras es la más cálida. Secreto.", "Ayer una pelusa se llevó mi gorro.", "Dicen que un muñeco de nieve se gira solo.", "Papá Noel se peina la barba cien veces cada mañana.", "¿Hueles esa chimenea? Es chocolate.", "Rodolfo se durmió tirando del trineo. Shh.", "La estrella de arriba gira un poquito cada noche.", "Alguien dibujó diez corazones en un adorno.", "Una farola parpadea sola. Será tímida.", "A Papá Noel le dieron un bolazo y se rio.", "Entre nosotros: soy amigo de un muñeco de nieve."],
    ["Gracias por venir con este frío.", "Hoy lo hiciste bien.", "Aquí no tienes que hacer nada.", "En blanco juntos, el árbol crece más rápido.", "Siéntate en un sitio cálido. Junto al fuego.", "¿Día largo? Aquí, con calma.", "Lo estás haciendo bien. Solo eso.", "¿Manos frías? Caliéntalas en el fuego.", "Desde que llegaste, el pueblo brilla más.", "Descansar también cuenta. Buen trabajo hoy.", "No hace falta hablar. Me quedo a tu lado.", "¿Lo mejor que hiciste hoy? Venir aquí."],
    ["¿Guerra de nieve? ¡Pulsa el botón de la bola!", "¡Atrápame si puedes!", "¿La barba de Papá Noel es de verdad? ¿Tiramos?", "Tienes nieve en la espalda. Jiji.", "Soy el más blandito. …Es broma. No es broma.", "Le puse otra nariz a un muñeco de nieve. Shh.", "¿Jugamos a perseguirnos? ¡Te toca!", "Quise asustarte detrás del árbol. Fallé.", "Hice un ángel de nieve. Redondito.", "Escóndete entre las pelusas y nadie te ve.", "Rodando se va más rápido. ¡Prueba!", "Te lo digo en serio… jiji, no."],
    ["Este fuego pide unas castañas asadas.", "¿Malvaviscos en tu chocolate? Yo, siete.", "Ojalá la nieve fuera azúcar.", "Mandarinas y quedarse en blanco. Perfecto.", "¿Churros con chocolate? Siempre.", "Me comí a escondidas una galleta de Papá Noel.", "La nariz de zanahoria del muñeco se ve rica.", "Una leche calentita y el invierno se arregla.", "¿Por qué los hombrecitos de jengibre sonríen?", "El olor del fuego me dio hambre.", "¿Qué cenaste? Yo, tres mandarinas.", "Dicen que la panza de Papá Noel es de galletas."],
    ["¿Alguna vez oíste caer la nieve?", "Las llamas bailan distinto cada vez.", "Cada ventana encendida tiene una historia.", "La nieve es una carta silenciosa del cielo.", "Si las estrellas son adornos, ¿el cielo es un árbol?", "Quieto, los pensamientos se apilan como nieve.", "Me gusta que las huellas se borren rápido.", "Hoy el aire huele a pino.", "Cada adorno es el día de alguien.", "Cuando la llama se mece, yo también.", "El invierno es tranquilo. Tú también. Me gusta.", "En blanco, el tiempo se derrite como nieve."],
    ["Frío. Mucho frío. Pero me gusta.", "¿Quién tira tanta nieve? Ah. El cielo.", "Me dieron un bolazo. ¿Fuiste tú?", "Tengo los pies fríos, por eso salto.", "El sitio junto al fuego es mío. …Te doy la mitad.", "Odio el invierno. Igual vengo a ver el árbol.", "Las pelusas tienen pelo. Qué suerte.", "¿Papá Noel no tiene frío? Será la barba.", "No me quejo. Se me congeló la boca.", "Ese muñeco de nieve está más feliz que yo. Injusto.", "¿Dónde hace calor? Voy para allá.", "Bueno, sentémonos juntos y ya."],
    ["Este árbol lo hacemos crecer entre todos.", "Siéntate quieto y el árbol pega un estirón.", "Medí cuánto creció el árbol hoy.", "¿Ya colgaste un adorno? Uno dibujado por ti.", "Reviso el tronco cada día. Crece bien.", "Cada minuto en blanco se vuelve árbol.", "Más adornos, árbol más pesado. Peso feliz.", "Mirar la estrella me deja el cuello tieso.", "No sé quién los dibujó, pero todos son lindos.", "Di tres vueltas al árbol. Es mi paseo.", "Para fotos, delante del árbol es lo mejor.", "Ahora tú también haces crecer el árbol."],
  ],
  ctx: {
    night: ["De noche hay muchísimas estrellas. Mira arriba.", "Todas las ventanas encendidas. Todos en casa.", "De noche la nieve brilla más. ¿Por qué será?", "¿Todavía despierto? Yo también.", "Un fuego de noche calienta el doble.", "Shh, los muñecos de nieve duermen."],
    morning: ["¡Buenos días! Nieve nueva.", "El aire de la mañana despierta, ¿eh?", "¿En blanco tan temprano? Qué madrugador.", "El sol de la mañana hace brillar la nieve.", "Lo primero que hice hoy: ver el árbol.", "Aún no hay huellas. Eres el primero."],
    evening: ["El cielo se está poniendo rosa.", "Al atardecer el fuego se ve más bonito.", "Se acabó otro día. Buen trabajo.", "Ya casi encienden las farolas.", "Huele a cena. Alguien está horneando.", "Al final del día, quedarse en blanco es lo mejor."],
    tall: ["¡El árbol mide {m} m! Lo hicimos crecer juntos.", "¿{m} m? Mirar arriba me duele el cuello.", "Ya {m} m, gracias a todos los que se sientan.", "Un árbol de {m} m. Podemos presumir.", "Era chiquito. Ahora mide {m} m.", "¡{m} m! ¿Quién se quedó tanto en blanco?"],
    mine: ["Vi tu adorno. ¡Precioso!", "Tu adorno brilla en el árbol.", "Ese lo dibujaste tú, ¿no? Se nota.", "Mi adorno está junto al tuyo. ¡Vecinos!", "Volví solo para ver tu adorno.", "¡Así que ese adorno es tuyo! Encantado."],
    newbie: ["¡Primera vez! Siéntate quieto junto al fuego.", "Bienvenido. Aquí no hay prisa.", "¡Una cara nueva! Hola.", "Al principio puedes solo pasear.", "¿Ya hablaste con Papá Noel? Hazlo.", "Siéntate frente al árbol y crece. Prueba."],
    sky: ["¡Mira! ¡El trineo de Papá Noel!", "¿Oyes los cascabeles? Allá arriba.", "Papá Noel está en el cielo. Espera un poco.", "¿Ves la nariz de Rodolfo? ¡Ahí!", "El trineo dio una vuelta sobre el árbol.", "¡Papá Noel saluda! Salúdalo tú también."],
    xmas: ["¡Feliz Navidad! ¡Es hoy, hoy!", "¿Viste los fuegos artificiales? Es Navidad.", "En Navidad hasta quedarse en blanco brilla.", "Hoy todos se ven contentos.", "Feliz Navidad. Qué bueno que viniste.", "Qué lindo pasar la Navidad juntos."],
    sit: ["Shh… ¿en blanco? Yo también.", "Quedémonos quietos. No hace falta hablar.", "Qué buena postura. Eres un experto.", "Mirando el fuego, el tiempo vuela.", "Al árbol le gusta que te sientes.", "No te molesto. Solo esto: qué calentito, ¿no?"],
    snow: ["¿Guerra de nieve? ¡Yo juego!", "¡Esquivada! …Ay, no.", "Apriétala bien y llega más lejos.", "A mí no, a Papá Noel. Jiji.", "¡Tregua! Manos frías. …Caíste.", "Regla uno: si te dan, te ríes."],
  },
  more: "Hablar más", bye: "Adiós", talkTo: "hablar",
  santa: {
    name: "Papá Noel",
    first: "¡Jo, jo, jo! ¿Primera vez aquí? Un regalo de bienvenida.",
    ready: "¡Jo, jo! Te quedaste un minuto en blanco. Un regalo para ti.",
    needMung: "Siéntate quieto un minuto junto al fuego o al árbol y vuelve por tu regalo.",
    done: "Hoy ya te di tu regalo. Vuelve mañana. Jo, jo.",
    soon: "Todavía estoy envolviendo tu próximo regalo. Vuelve un poco más tarde. Jo jo.",
    chat: ["El trineo cansa. Prefiero caminar.", "Rodolfo está durmiendo la siesta.", "Tu nombre está en la lista de los buenos.", "Tu adorno se ve precioso en el árbol.", "Bolas de nieve sí, pero suavecito conmigo.", "Jo, jo, la barba es de verdad. No tires.", "Solo comí una galleta. Bueno, dos.", "Quedarse quieto también es algo bonito.", "Las luces de este pueblo siempre son cálidas.", "Las chimeneas son estrechas. Se me atora la panza.", "Las pelusas le tienen ganas a mi gorro.", "Los muñecos de nieve son viejos amigos míos.", "Envuelvo regalos fatal. Que no se sepa.", "¿Frío? Siéntate junto al fuego. Yo lo haría.", "Jo, jo, verte me alegra el día.", "Desde el trineo, el árbol parece un farol."],
    take: "Recibir el regalo", got: "¡Toma! Está en tu caja de adornos.",
    sky: "¡Jo, jo, jo! Estoy en el trineo. Bajo en {s} s.",
    hit: ["¡Jo, jo! ¡Qué frío!", "¡Pero bueno!", "¡Nieve en mi barba!", "¡Jo, jo, Papá Noel también siente el frío!", "¡Muy bien, me toca! ¡Jo, jo, jo!"],
  },
  hitBack: ["¡Frío!", "¡Toma esa!", "Jiji, ¿te di?", "¡Aah!", "¡Me toca!", "¡Trampa! …Bueno, vale.", "¡En toda la nariz!", "Venganza~", "¡Casi la esquivo!", "Me entró nieve en la boca. Puaj."],
};

const PT = {
  villager: "Morador",
  welcome: ["Oi!", "Amigo novo!", "💛", "Bem-vindo!", "Que fofinho!", "Vamos brincar!"],   // villagers near a new fluff (operator 12-02 mockup 5 C)
  moods: [
    ["Bocejo… perto do fogo meus olhos fecham sozinhos.", "Ficar viajando é um talento. Sou um gênio.", "Dá pra ouvir a árvore crescer? …Nem eu.", "Vou ficar mais um pouquinho. Ou um poucão.", "Sonhei que tava viajando. Descanso em dobro.", "Eu não tava de olho fechado. Tava pensando.", "Com um cobertor, eu me mudo pra cá.", "Cinco minutos de fogueira valem uma soneca.", "Você me acordou. Obrigado… acho.", "Você bocejou agora. Pega, viu?", "Meta de hoje: nada. Indo muito bem.", "Neve caindo parece canção de ninar."],
    ["Quem pôs a estrela lá em cima? Sabe?", "Perdi a conta dos enfeites. De novo.", "Onde o Papai Noel carrega o trenó?", "Não tem dois flocos iguais. Igual a gente!", "De onde você é? Lá também neva?", "O que os bonecos de neve fazem de noite?", "Por que os pompons só ficam naquele campo?", "Por que aquelas janelas são sempre amarelas?", "Por que três fogueiras? Por que não quatro?", "O que você desenhou no seu enfeite? Conta.", "O nariz do Rudolph funciona a pilha?", "Já provou neve? Eu acabei de provar."],
    ["Ah… oi.", "Meu enfeite tá lá em cima. Não olha…", "Obrigado por falar comigo.", "Posso sentar com você?", "…a neve tá bonita.", "Eu não falo muito. Hoje vou tentar.", "Quando lota, eu me escondo atrás da árvore.", "Com você aqui faz menos frio.", "Não tô rindo. É o frio.", "Pode falar comigo de novo. Sério.", "Guerra de neve me dá medo. Só olho.", "…(faz que sim)"],
    ["Soube? O Papai Noel escorregou na neve. Tá bem.", "Uma das fogueiras é a mais quentinha. Segredo.", "Ontem um pompom levou meu gorro.", "Dizem que um boneco de neve vira sozinho.", "O Papai Noel penteia a barba cem vezes toda manhã.", "Sentiu o cheiro da chaminé? É chocolate quente.", "O Rudolph cochilou puxando o trenó. Psiu.", "A estrela lá de cima gira um tiquinho toda noite.", "Alguém desenhou dez corações num enfeite só.", "Um poste fica piscando sozinho. Deve ser tímido.", "O Papai Noel levou uma bolada e riu.", "Só entre nós: sou amigo de um boneco de neve."],
    ["Obrigado por vir nesse frio.", "Você mandou bem hoje.", "Aqui você não precisa fazer nada.", "Viajando juntos, a árvore cresce mais rápido.", "Senta num lugar quentinho. Perto do fogo.", "Dia corrido? Aqui é com calma.", "Você tá indo bem. Só isso.", "Mão gelada? Esquenta no fogo.", "Desde que você chegou, a vila ficou mais clara.", "Descansar também conta. Bom trabalho hoje.", "Não precisa falar. Fico aqui do lado.", "A melhor coisa que você fez hoje? Vir aqui."],
    ["Guerra de neve? Aperta o botão da bola!", "Me pega se puder!", "A barba do Papai Noel é de verdade? Vamos puxar?", "Tem neve nas suas costas. Hihi.", "Eu sou o mais molinho. …Brincadeira. Não é.", "Pus outro nariz num boneco de neve. Psiu.", "Vamos brincar de pega-pega? Tá com você!", "Tentei te assustar atrás da árvore. Falhei.", "Fiz um anjo na neve. Redondinho.", "Se esconde entre os pompons e ninguém acha.", "Rolando é mais rápido. Tenta!", "Falando sério… hihi, mentira."],
    ["Fogueira assim pede pinhão quentinho.", "Quantos marshmallows no seu chocolate? Eu, sete.", "Queria que a neve fosse açúcar.", "Tangerina e ficar viajando. Perfeito.", "Pipoca na fogueira? Bora.", "Comi escondido um biscoito do Papai Noel.", "O nariz de cenoura do boneco parece gostoso.", "Um leite quentinho resolve o inverno.", "Por que os bonecos de gengibre vivem sorrindo?", "O cheiro do fogo me deu fome.", "O que você jantou? Eu, três tangerinas.", "Dizem que a barriga do Papai Noel é de biscoito."],
    ["Você já ouviu a neve cair?", "As chamas dançam diferente toda vez.", "Cada janela acesa tem uma história.", "A neve é uma carta silenciosa do céu.", "Se as estrelas são enfeites, o céu é uma árvore?", "Quietinho, os pensamentos se acumulam feito neve.", "Gosto que as pegadas somem rápido.", "Hoje o ar tem cheiro de pinheiro.", "Cada enfeite é o dia de alguém.", "Quando a chama balança, eu balanço junto.", "O inverno é quieto. Você também. Gosto.", "Viajando, o tempo derrete feito neve."],
    ["Frio. Muito frio. Mas eu gosto.", "Quem fica jogando neve? Ah. O céu.", "Levei uma bolada. Foi você?", "Meu pé tá gelado, por isso fico pulando.", "O lugar perto do fogo é meu. …Metade é sua.", "Odeio inverno. Mas venho ver a árvore.", "Os pompons têm pelo. Sortudos.", "O Papai Noel não sente frio? Deve ser a barba.", "Não tô reclamando. Minha boca congelou.", "Aquele boneco de neve tá mais feliz que eu. Injusto.", "Onde tá quentinho? Vou pra lá.", "Tá bom, vamos só sentar juntos."],
    ["Essa árvore a gente faz crescer junto.", "Senta quietinho e a árvore dá um pulo.", "Medi quanto a árvore cresceu hoje.", "Já pendurou um enfeite? Um desenhado por você?", "Olho o tronco todo dia. Tá crescendo bem.", "Cada minuto viajando vira árvore.", "Mais enfeites, árvore mais pesada. Peso feliz.", "Olhar a estrela me dá torcicolo.", "Não sei quem desenhou, mas todos são lindos.", "Dei três voltas na árvore. É meu passeio.", "Pra foto, na frente da árvore é o melhor.", "Agora você também faz a árvore crescer."],
  ],
  ctx: {
    night: ["À noite tem um monte de estrelas. Olha pra cima.", "Todas as janelas acesas. Tá todo mundo em casa.", "De noite a neve brilha mais. Por quê?", "Ainda acordado? Eu também.", "Fogueira de noite esquenta em dobro.", "Psiu, os bonecos de neve tão dormindo."],
    morning: ["Bom dia! Neve fresquinha.", "O ar da manhã acorda, né?", "Viajando logo cedo? Que madrugador.", "O sol da manhã faz a neve brilhar.", "A primeira coisa que fiz hoje: ver a árvore.", "Ainda não tem pegadas. Você é o primeiro."],
    evening: ["O céu tá ficando rosa.", "No fim de tarde o fogo fica mais bonito.", "Mais um dia acabando. Mandou bem.", "Já já acendem os postes.", "Cheiro de janta. Alguém tá assando algo.", "No fim do dia, viajar é o melhor."],
    tall: ["A árvore tem {m} m! Fomos nós que fizemos crescer.", "{m} m? Olhar pra cima dói o pescoço.", "Já são {m} m, graças a todo mundo sentado.", "Uma árvore de {m} m. Dá pra se gabar.", "Era pequenininha. Agora tem {m} m.", "{m} m! Quem viajou tanto assim?"],
    mine: ["Vi seu enfeite. Lindo!", "Seu enfeite tá brilhando na árvore.", "Foi você que desenhou aquele, né? Dá pra ver.", "Meu enfeite tá do lado do seu. Vizinhos!", "Voltei só pra ver seu enfeite.", "Então aquele enfeite é seu! Prazer."],
    newbie: ["Primeira vez! Senta quietinho perto do fogo.", "Bem-vindo. Aqui não tem pressa.", "Cara nova! Oi!", "No começo dá pra só passear.", "Já falou com o Papai Noel? Vai lá.", "Senta na frente da árvore e ela cresce. Tenta."],
    sky: ["Olha! O trenó do Papai Noel!", "Tá ouvindo os sininhos? Lá de cima.", "O Papai Noel tá no céu. Espera um pouco.", "Tá vendo o nariz do Rudolph? Ali!", "O trenó deu uma volta em cima da árvore.", "O Papai Noel tá acenando! Acena de volta."],
    xmas: ["Feliz Natal! É hoje, hoje!", "Viu os fogos? É Natal.", "No Natal até viajar brilha.", "Hoje tá todo mundo feliz.", "Feliz Natal. Que bom que você veio.", "Que bom passar o Natal juntos."],
    sit: ["Psiu… viajando? Eu também.", "Vamos ficar quietinhos. Não precisa falar.", "Que postura boa. Você é profissional.", "Olhando o fogo, o tempo voa.", "A árvore gosta quando você senta.", "Não vou atrapalhar. Só isso: quentinho, né?"],
    snow: ["Guerra de neve? Me chama!", "Desviei! …Ah, não.", "Aperta bem que ela vai mais longe.", "Em mim não, no Papai Noel. Hihi.", "Trégua! Mão gelada. …Te peguei.", "Regra número um: levou bolada, ri."],
  },
  more: "Falar mais", bye: "Tchau", talkTo: "falar",
  santa: {
    name: "Papai Noel",
    first: "Ho, ho, ho! Primeira vez aqui? Um presente de boas-vindas.",
    ready: "Ho, ho! Você ficou um minuto viajando. Um presente pra você.",
    needMung: "Fica sentado quietinho um minuto perto do fogo ou da árvore e volta pelo presente.",
    done: "Hoje você já ganhou o presente. Volta amanhã. Ho, ho.",
    soon: "Ainda estou embrulhando seu próximo presente. Volte daqui a pouco. Ho ho.",
    chat: ["O trenó cansa. Prefiro andar.", "O Rudolph tá tirando um cochilo.", "Seu nome tá na lista dos bonzinhos.", "Seu enfeite tá lindo na árvore.", "Bola de neve pode, mas devagar comigo.", "Ho, ho, a barba é de verdade. Não puxa.", "Só comi um biscoito. Tá, dois.", "Ficar quietinho também é uma coisa bonita.", "As luzes dessa vila são sempre quentinhas.", "Chaminé é apertada. A barriga entala. Ho, ho.", "Os pompons estão de olho no meu gorro.", "Os bonecos de neve são velhos amigos meus.", "Sou péssimo embrulhando presente. Segredo.", "Frio? Senta perto do fogo. Eu sentaria.", "Ho, ho, te ver me alegra.", "Do trenó, a árvore parece uma lanterna."],
    take: "Pegar o presente", got: "Aqui está! Guardei na sua caixa de enfeites.",
    sky: "Ho, ho, ho! Estou no trenó. Desço em {s} s.",
    hit: ["Ho, ho! Que frio!", "Ora, ora!", "Neve na minha barba!", "Ho, ho, Papai Noel também sente frio!", "Muito bem, minha vez! Ho, ho, ho!"],
  },
  hitBack: ["Frio!", "Toma!", "Hihi, acertei?", "Aaah!", "Minha vez!", "Falta! …Tá, deixa.", "Bem no nariz!", "Vingança~", "Quase desviei!", "Entrou neve na boca. Eca."],
};

export const LINES = { ko: KO, en: EN, ja: JA, zh: ZH, es: ES, pt: PT }[LANG] || EN;
export const fill = (s, v = {}) => s.replace(/\{(\w+)\}/g, (_, k) => v[k] ?? "");

// A deck deals every line once in shuffled order before reshuffling, so a line rarely repeats in a session.
// Decks are shared per key: villagers with the same mood, and all villagers for a context pool.
const decks = new Map();
function deal(key, lines) {
  let d = decks.get(key);
  if (!d) decks.set(key, d = { left: [], last: null });
  if (!d.left.length) {
    d.left = lines.slice();
    for (let i = d.left.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [d.left[i], d.left[j]] = [d.left[j], d.left[i]]; }
    if (d.left.length > 1 && d.left[d.left.length - 1] === d.last) d.left.unshift(d.left.pop());   // no repeat across a reshuffle
  }
  return d.last = d.left.pop();
}

/** A villager: mood from its index (deterministic), label "villager"; ~35% of lines come from a context pool that applies. */
export function villager(i) {
  const m = i % LINES.moods.length;
  return {
    name: LINES.villager,
    line(ctx = {}) {
      const now = new Date(), h = ctx.hour ?? now.getHours();
      const night = ctx.night ?? (h >= 19 || h < 6);
      const xmas = ctx.xmas ?? (now.getMonth() === 11 && now.getDate() === 25);
      const pools = [];
      if (night) pools.push("night");
      else if (h >= 5 && h < 11) pools.push("morning");
      else if (h >= 17) pools.push("evening");
      if (ctx.treeM >= 5) pools.push("tall");
      if (ctx.hasMine) pools.push("mine");
      if (ctx.newbie) pools.push("newbie");
      if (ctx.santaFlying) pools.push("sky");
      if (xmas) pools.push("xmas");
      if (ctx.sitting) pools.push("sit");
      if (ctx.snow) pools.push("snow");
      if (pools.length && Math.random() < 0.35) {
        const k = pools[Math.floor(Math.random() * pools.length)];
        return fill(deal(k, LINES.ctx[k]), { m: ctx.treeM?.toFixed(1) });
      }
      return deal("mood" + m, LINES.moods[m]);
    },
  };
}
export const santaChat = () => deal("santaChat", LINES.santa.chat);
export const santaHit = () => deal("santaHit", LINES.santa.hit);
export const hitBack = () => deal("hitBack", LINES.hitBack);
