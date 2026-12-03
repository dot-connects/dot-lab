"""Builds r39/index.html (A 미리보기, B 되돌리기, C 문구 확대, D 책 고르기, E 선물받은 책). Run: python build.py"""
import pathlib

H = pathlib.Path(__file__).parent
A = "../../app/assets"
S = lambda n: f"{A}/samples/s{n:02d}.jpg"
CV = lambda t: f"{A}/covers/{t}.jpg"

CSS = r"""
@font-face{font-family:"Pretendard";font-weight:45 920;src:url(../../app/assets/book/fonts/PretendardVariable.ttf)}
@font-face{font-family:"Inter Tight";font-weight:100 900;src:url(../../app/assets/book/fonts/InterTightwght.ttf)}
:root{--paper:#F4EFE7;--ink:#2B2621;--ink2:#655C51;--oak1:#C69C6D;--oak2:#9A6F45;--line:#CCC7BC;--body:#4D463E;--card:#F9F5EE;
--edge:rgba(90,70,48,.14);--tint:#E7DCCB;--tonal:#E9E1D4;--hair:#E0D8CB;--grid:#DDD3C4;--bookbg:#1F1C19;--red:#A3261B}
*{box-sizing:border-box}
html,body{margin:0;background:#E9E2D6;color:var(--ink);font-family:"Pretendard",sans-serif;-webkit-font-smoothing:antialiased}
body{padding:28px 16px 80px;overflow-x:hidden}
.wrap{max-width:420px;margin:0 auto}
.n{font-family:"Inter Tight","Pretendard",sans-serif}
.k{font:600 12.5px "Inter Tight";color:var(--ink2);letter-spacing:.04em}
h1{font-size:25px;font-weight:800;letter-spacing:-.6px;margin:6px 0 8px}
.intro{font-size:14.5px;line-height:1.6;color:var(--body);margin:0;word-break:keep-all}
h2{font-size:20px;font-weight:800;margin:52px 0 6px;letter-spacing:-.4px;display:flex;gap:9px;align-items:center}
h2 b{display:inline-grid;place-items:center;width:28px;height:28px;border-radius:8px;background:var(--ink);color:var(--paper);font:700 15px "Inter Tight"}
.sec{font-size:14.5px;line-height:1.6;color:var(--body);margin:0 0 6px;word-break:keep-all}
.shot{margin:26px auto 0;width:360px}
.tag{display:inline-block;font-size:12px;font-weight:700;border-radius:7px;padding:3px 9px;margin:0 0 9px;background:var(--ink2);color:#fff}
.tag.rec{background:var(--oak2)}.tag.now{background:#8A8076}
.cap{margin-top:13px;font-size:14px;line-height:1.6;color:var(--body);word-break:keep-all}
.cap b{display:block;font-size:15px;color:var(--ink);margin-bottom:2px}
.spec{margin:18px 0 0;padding:14px 16px;border-radius:14px;background:var(--card);border:.8px solid var(--edge);font-size:13.5px;line-height:1.65;color:var(--body);word-break:keep-all}
.spec b{color:var(--ink)}.spec table{border-collapse:collapse;width:100%;font-size:13px}.spec td{padding:5px 6px 5px 0;vertical-align:top;border-top:1px solid var(--hair)}
.spec tr:first-child td{border-top:0}.spec td:first-child{white-space:nowrap;font-weight:700;color:var(--ink)}
.replay{display:inline-block;margin-top:10px;font-size:13px;font-weight:700;padding:8px 14px;border-radius:18px;background:var(--ink);color:var(--paper)}

/* phone */
.phone{position:relative;width:360px;height:780px;overflow:hidden;background:var(--paper);border-radius:26px;box-shadow:0 0 0 1px rgba(60,40,20,.10),0 22px 46px -22px rgba(60,40,20,.45)}
.phone.long{height:auto;padding-bottom:0}
.phone.land{width:360px;height:auto;border-radius:16px}
.sb{height:28px;display:flex;align-items:center;justify-content:space-between;padding:0 20px 0 24px;font:600 12.5px "Inter Tight";color:var(--ink);position:relative;z-index:6;background:var(--paper)}
.sb i{display:block;width:16px;height:9px;border:1.5px solid var(--ink);border-radius:2px}
svg{display:block}
.btn{height:50px;border-radius:25px;background:var(--ink);color:var(--paper);display:flex;align-items:center;justify-content:center;gap:7px;font-size:15px;font-weight:600;white-space:nowrap}
.btn.ghost{background:transparent;color:var(--ink);border:1.5px solid var(--ink)}
.btn small{font-size:13px;font-weight:500;color:#D6CDC0}
.gbar{position:absolute;left:50%;bottom:6px;width:108px;margin-left:-54px;height:4px;border-radius:2px;background:rgba(43,38,33,.55)}

/* book pages (stand-ins for the runtime) */
.pg{position:relative;overflow:hidden;background:#F4F3EF;box-shadow:0 6px 18px rgba(40,26,10,.25);container-type:inline-size;flex:none}
.pg img{display:block;width:100%;object-fit:cover}
.pg.cover img{position:absolute;inset:0;height:100%}
.pg.cover::after{content:"";position:absolute;inset:0;background:linear-gradient(rgba(0,0,0,0) 50%,rgba(0,0,0,.5))}
.pg.cover .ti{position:absolute;left:8cqw;bottom:9cqw;z-index:1;color:#fff;font-weight:800;font-size:19cqw;letter-spacing:-.04em;line-height:1}
.pg.cover .dt{position:absolute;left:8.6cqw;bottom:31cqw;z-index:1;color:#fff;font:500 3.6cqw "Inter Tight","Pretendard"}
.pg.in .pi{padding:9cqw 8cqw 0;height:100%}
.pg.in .ph{position:relative}
.pg.in .ph+.ph{margin-top:3cqw}
.pg.in .ph.sel{outline:.9cqw solid #fff;box-shadow:0 0 0 1.6cqw var(--ink)}
.pg.in .wh{position:absolute;left:3cqw;bottom:2.6cqw;color:#fff;font:600 3cqw "Inter Tight","Pretendard";text-shadow:0 1px 3px rgba(0,0,0,.5)}
.pg.in .cp{margin-top:4.4cqw;font-size:3.9cqw;line-height:1.5;color:#2B2B2D;white-space:nowrap}
.pg.in .bd{margin-top:2cqw;font-size:3.2cqw;line-height:1.65;color:#55504A}
.pg.in .no{position:absolute;right:8cqw;bottom:5cqw;font:500 3cqw "Inter Tight";color:#8A847B}
.ed{outline:1.2px dashed rgba(43,38,33,.75);outline-offset:1.4cqw;border-radius:1cqw}
.ed.cur{outline:1.6px solid var(--ink);background:rgba(43,38,33,.08)}

/* reader (A) */
.rd{position:absolute;inset:28px 0 0 0;background:var(--bookbg)}
.rbar{position:absolute;left:0;right:0;top:0;height:44px;background:var(--paper);display:flex;align-items:center;padding:0 12px 0 6px;box-shadow:0 2px 8px rgba(60,40,20,.1);z-index:3}
.rbar .bk{width:36px;height:44px;display:grid;place-items:center}
.rbar .t{flex:1;font-size:14.5px;font-weight:700}
.rbar .sp{display:flex;align-items:center;gap:4px;font-size:12px;font-weight:600;margin-right:54px}
.rpill{position:absolute;left:50%;transform:translateX(-50%);padding:6px 14px;border-radius:14px;background:rgba(43,38,33,.78);color:var(--paper);font:600 12.5px "Inter Tight","Pretendard";white-space:nowrap;z-index:2}
.sheet{position:absolute;left:0;right:0;bottom:0;background:var(--paper);border-radius:22px 22px 0 0;box-shadow:0 -4px 18px rgba(60,40,20,.18);padding:16px 18px 18px;z-index:4}
.sheet .t{font-size:14.5px;font-weight:800;line-height:1.35}
.sheet .s{font-size:12px;line-height:1.45;color:var(--body);margin-top:3px;word-break:keep-all}
.sheet .btn{margin-top:12px}.sheet .btn+.btn{margin-top:8px}
.sheet.slim{padding:13px 16px 22px}
.sheet.slim .r{display:flex;gap:8px;margin-top:11px}
.sheet.slim .r .btn{margin:0;flex:1.5;font-size:14.5px}
.sheet.slim .r .btn.ghost{flex:1;font-size:14px;border-width:1.3px}
.fit{position:absolute;left:0;right:0;display:grid;place-items:center}

/* edit (B, C, E4) */
.tb{height:44px;display:flex;align-items:center;padding:0 14px 0 2px}
.tb .x{width:46px;height:44px;display:grid;place-items:center}
.tb .t{flex:1;font-size:16px;font-weight:700;letter-spacing:-.2px}
.tb .sv{height:32px;padding:0 13px;border-radius:16px;border:1px solid #B5AA99;font-size:13px;font-weight:600;display:flex;align-items:center}
.steps{display:flex;padding:0 8px;height:38px;border-bottom:1px solid var(--hair)}
.steps span{flex:1;display:grid;place-items:center;font-size:13.5px;color:var(--ink2);position:relative;font-weight:500;padding-bottom:2px}
.steps .on{color:var(--ink);font-weight:800}
.steps .on::after{content:"";position:absolute;left:50%;bottom:-1px;width:28px;margin-left:-14px;height:3px;border-radius:2px 2px 0 0;background:var(--ink)}
.pv{position:relative;background:var(--grid);overflow:hidden}
.pv .pg{position:absolute;left:50%;transform:translateX(-50%)}
.nv{position:absolute;top:50%;width:36px;height:36px;margin-top:-18px;border-radius:18px;background:rgba(244,239,231,.92);display:grid;place-items:center;box-shadow:0 1px 3px rgba(60,40,20,.2)}
.nv.l{left:6px}.nv.r{right:6px}
.pc{position:absolute;bottom:8px;left:50%;transform:translateX(-50%);padding:4px 10px;border-radius:12px;background:rgba(43,38,33,.72);color:var(--paper);font:500 12px "Inter Tight","Pretendard";white-space:nowrap;height:24px;display:flex;align-items:center}
.tip{position:absolute;top:8px;left:50%;transform:translateX(-50%);padding:5px 10px;border-radius:12px;background:rgba(43,38,33,.72);color:var(--paper);font-size:11.5px;white-space:nowrap}
.undo{position:absolute;right:10px;bottom:5px;height:30px;padding:0 11px 0 8px;border-radius:15px;background:rgba(244,239,231,.94);display:flex;align-items:center;gap:4px;font-size:12.5px;font-weight:700;color:var(--ink);box-shadow:0 1px 3px rgba(60,40,20,.22)}
.snack{position:absolute;left:12px;right:12px;bottom:44px;height:44px;border-radius:12px;background:var(--ink);display:flex;align-items:center;padding:0 16px 0 14px;font-size:13px;color:var(--paper)}
.snack b{margin-left:auto;font-weight:700;color:var(--oak1)}
.pn{padding:12px 20px 0}
.rst{display:flex;justify-content:flex-end;align-items:center;gap:3px;font-size:12.5px;font-weight:600;color:var(--ink2);height:18px;margin-bottom:6px}
.acts{display:flex;gap:8px}
.acts div{height:48px;border-radius:14px;background:var(--tonal);display:flex;align-items:center;justify-content:center;gap:7px;font-size:14.5px;font-weight:600}
.acts .a1{flex:1}.acts .a2{width:96px;color:var(--red)}
.lockn{border-radius:14px;background:var(--card);border:.8px solid var(--edge);padding:11px 14px;display:flex;gap:10px;align-items:center}
.lockn b{display:block;font-size:13.5px;font-weight:700}.lockn span{display:block;font-size:12px;color:var(--ink2);margin-top:2px}
.bb{position:absolute;left:0;right:0;bottom:0;height:80px;padding:10px 20px 18px;display:flex;gap:8px;background:var(--paper)}
.bb .bk2{width:80px;height:52px;border-radius:26px;background:var(--tonal);display:grid;place-items:center;font-size:15px;font-weight:600}
.bb .nx{flex:1;height:52px;border-radius:26px;background:var(--ink);color:var(--paper);display:flex;align-items:center;justify-content:center;gap:7px;font-size:16px;font-weight:700}
.bb .nx small{font-size:13.5px;font-weight:500;color:#D6CDC0}
.bb .nx small::before{content:"·";margin-right:7px}
.note{position:absolute;z-index:9;font-size:11.5px;font-weight:700;color:#fff;background:#C2452F;border-radius:6px;padding:3px 7px;white-space:nowrap}

/* C: typing */
.fs{display:flex;gap:9px;overflow:hidden;padding:4px 0 0 2px;margin-right:-20px}
.fs>div{flex:none;display:flex;flex-direction:column;align-items:center;gap:5px;font:500 11.5px "Inter Tight","Pretendard";color:var(--ink2)}
.fs .pg{box-shadow:0 1px 4px rgba(40,25,10,.28)}
.fs>div.on{color:var(--ink);font-weight:700}.fs>div.on .pg{outline:2.5px solid var(--ink);outline-offset:2px}
.acc{position:absolute;left:0;right:0;bottom:250px;height:96px;background:var(--paper);box-shadow:0 -4px 14px rgba(40,25,10,.12);padding:8px 12px 10px;z-index:3}
.acc .r1{display:flex;align-items:center;height:32px;font-size:13px;font-weight:700;padding-left:6px}
.acc .r1 em{font-style:normal;font-weight:500;color:var(--ink2);margin-left:7px;font-family:"Inter Tight","Pretendard"}
.acc .r1 .hop{margin-left:auto;display:flex;gap:6px;font-size:12.5px;font-weight:600}
.acc .r1 .hop span{height:30px;padding:0 11px;border-radius:15px;background:var(--tonal);display:flex;align-items:center}
.acc .r2{display:flex;gap:8px;margin-top:6px}
.acc .inp{flex:1;height:40px;border-radius:13px;border:1.8px solid var(--ink);background:var(--card);display:flex;align-items:center;padding:0 12px;font-size:14.5px;white-space:nowrap}
.acc .inp u{display:block;width:1.5px;height:18px;background:var(--oak2);margin-left:1px}
.acc .ok{width:60px;height:40px;border-radius:13px;background:var(--ink);color:var(--paper);display:grid;place-items:center;font-size:14px;font-weight:700}
.kb{position:absolute;left:0;right:0;bottom:0;height:250px;background:#DDD6CA;padding:8px 5px 0;z-index:3}
.kr{display:flex;justify-content:center;gap:5px;margin-bottom:9px}
.kr span{flex:1;max-width:31px;height:44px;border-radius:6px;background:#FBF8F3;display:grid;place-items:center;font-size:17px;box-shadow:0 1px 0 rgba(0,0,0,.18)}
.kr .fn{max-width:46px;flex:1.5;background:#C9C0B2;font-size:13px}.kr .sp{flex:6;max-width:none;font-size:12px;color:var(--ink2)}.kr .go{max-width:46px;flex:1.5;background:var(--ink);color:#fff}
.cbars{position:absolute;left:0;right:0;top:28px;background:var(--paper);z-index:2}
.cpv{position:absolute;left:0;right:0;top:110px;height:410px;background:var(--grid);overflow:hidden}
.cpv .pg{position:absolute;left:68px;top:6px;transform-origin:50% 84.5%}
.cpn{position:absolute;left:0;right:0;top:520px;bottom:0;background:var(--paper)}
.tw i{font-style:normal}
/* base = the typing state (what the PNG shows); the loops below run only in the live page */
.typing .cbars{opacity:0;transform:translateY(-82px)}
.typing .cpv{top:28px;height:406px}
.typing .cpv .pg{transform:translateY(-100px) scale(1.5)}
.typing .cpn{opacity:0}
.typing .acc,.typing .kb{transform:none}
html:not(.still) .typing.new .cbars{animation:nBars 7s infinite}
html:not(.still) .typing.new .cpv{animation:nPv 7s infinite}
html:not(.still) .typing.new .cpv .pg{animation:nPg 7s infinite;will-change:transform}
html:not(.still) .typing.new .cpn{animation:nPn 7s infinite}
html:not(.still) .typing.new .acc,html:not(.still) .typing.new .kb{animation:nKb 7s infinite}
html:not(.still) .typing.old .cbars{animation:oBars 7s infinite}
html:not(.still) .typing.old .cpv{animation:oPv 7s infinite}
html:not(.still) .typing.old .cpv .pg{animation:oPg 7s infinite}
html:not(.still) .typing.old .cpn{animation:oPn 7s infinite}
html:not(.still) .typing.old .acc,html:not(.still) .typing.old .kb{animation:nKb 7s infinite}
html.rest .typing *{animation-play-state:paused!important}
/* proposed: one move in (320 ms, decelerate), still while typing, one move out (260 ms) */
@keyframes nPg{0%,16%{transform:none;animation-timing-function:cubic-bezier(.2,.8,.2,1)}20.6%,72%{transform:translateY(-100px) scale(1.5);animation-timing-function:cubic-bezier(.3,0,.2,1)}75.7%,100%{transform:none}}
@keyframes nPv{0%,16%{top:110px;height:410px;animation-timing-function:cubic-bezier(.2,.8,.2,1)}20.6%,72%{top:28px;height:406px;animation-timing-function:cubic-bezier(.3,0,.2,1)}75.7%,100%{top:110px;height:410px}}
@keyframes nBars{0%,16%{opacity:1;transform:none;animation-timing-function:ease-out}19%,72%{opacity:0;transform:translateY(-82px);animation-timing-function:ease-out}75.7%,100%{opacity:1;transform:none}}
@keyframes nPn{0%,16%{opacity:1}18%,73%{opacity:0}76%,100%{opacity:1}}
@keyframes nKb{0%,16%{transform:translateY(346px);animation-timing-function:cubic-bezier(.2,.8,.2,1)}20.6%,72%{transform:none;animation-timing-function:cubic-bezier(.3,0,.2,1)}75.7%,100%{transform:translateY(346px)}}
/* today (from the code): bars pop, each resize frame re-aims the zoom, and the scale follows the text width */
@keyframes oPg{0%,16%{transform:none}17.5%{transform:translateY(-40px) scale(1.5)}18.2%{transform:translateY(-12px) scale(1.25)}19.6%{transform:translateY(-120px) scale(2.1)}20.3%{transform:translateY(-96px) scale(1.9)}22%,32%{transform:translateY(-100px) scale(2.3)}33.4%,40%{transform:translateY(-100px) scale(2.1)}41.4%,48%{transform:translateY(-100px) scale(1.92)}49.4%,56%{transform:translateY(-100px) scale(1.76)}57.4%,72%{transform:translateY(-100px) scale(1.62)}72.6%{transform:translateY(-230px) scale(1.62)}73.4%{transform:translateY(-60px) scale(1.2)}75%,100%{transform:none}}
@keyframes oPv{0%,16%{top:110px;height:410px}16.01%{top:28px;height:492px}20.6%,72%{top:28px;height:406px}72.01%,100%{top:110px;height:410px}}
@keyframes oBars{0%,16%{opacity:1;transform:none}16.01%,72%{opacity:0;transform:translateY(-82px)}72.01%,100%{opacity:1;transform:none}}
@keyframes oPn{0%,16%{opacity:1}16.01%,72%{opacity:0}72.01%,100%{opacity:1}}
html:not(.still) .typing .tw i{animation:7s infinite}
html:not(.still) .typing .tw i:nth-child(1){animation-name:t1}html:not(.still) .typing .tw i:nth-child(2){animation-name:t2}
html:not(.still) .typing .tw i:nth-child(3){animation-name:t3}html:not(.still) .typing .tw i:nth-child(4){animation-name:t4}
@keyframes t1{0%,32.9%{opacity:0}33%,74%{opacity:1}74.1%,100%{opacity:0}}@keyframes t2{0%,40.9%{opacity:0}41%,74%{opacity:1}74.1%,100%{opacity:0}}
@keyframes t3{0%,48.9%{opacity:0}49%,74%{opacity:1}74.1%,100%{opacity:0}}@keyframes t4{0%,56.9%{opacity:0}57%,74%{opacity:1}74.1%,100%{opacity:0}}

/* D: choose */
.top{height:44px;display:flex;align-items:center;padding:0 6px}
.top .b{width:44px;height:44px;display:grid;place-items:center}
.top .rr{margin-left:auto;padding-right:14px;font-size:12.5px;font-weight:600;color:var(--ink2)}
.nb{padding:0 20px}
.nb h3{font-size:21px;font-weight:700;letter-spacing:-.4px;line-height:1.25;margin:6px 0 5px}
.nb h3 small{font-size:12.5px;font-weight:500;color:var(--ink2);margin-left:6px;letter-spacing:0}
.lead{font-size:12px;line-height:1.5;color:var(--body);margin:0 0 12px;word-break:keep-all}
.chips{display:flex;gap:8px;overflow:hidden;margin-right:-20px}
.chip{flex:none;width:84px}
.chip .c{padding:2px;border-radius:5px;border:1.5px solid transparent}
.chip.on .c{border-color:var(--ink)}
.chip img{display:block;width:78px;height:104px;object-fit:cover;border-radius:3px}
.chip b{display:block;margin-top:5px;font-size:12.5px;font-weight:600;white-space:nowrap}.chip.on b{font-weight:800}
.chip b em{font-style:normal;font-size:9.5px;font-weight:700;color:var(--oak2);margin-left:3px}
.chip span{display:block;font-size:10.5px;line-height:1.3;color:var(--ink2)}
.hero{display:grid;place-items:center;margin-top:12px}
.dots{display:flex;gap:4px;width:150px;margin:11px auto 6px}.dots i{flex:1;height:3px;border-radius:2px;background:var(--line)}.dots i.on{background:var(--ink)}
.ctr{text-align:center}
.ctr .p{font-size:11px;color:var(--ink2)}
.ctr .nm{font-size:17px;font-weight:700;margin-top:6px;display:flex;justify-content:center;align-items:center;gap:6px}
.ctr .nm em{font-style:normal;font-size:10.5px;font-weight:700;color:var(--paper);background:var(--ink);border-radius:6px;padding:2px 6px 3px}
.ctr .f1{font-size:12.5px;color:var(--body);line-height:1.45}.ctr .f1 b{color:var(--ink)}
.ctr .f2{font-size:11.5px;color:var(--ink2);line-height:1.4}
.ol{display:flex;align-items:baseline;font-size:12.5px;font-weight:700;margin:12px 0 6px}
.ol em{font-style:normal;font-weight:400;font-size:11px;color:var(--ink2);margin-left:auto}
.sg{display:flex;gap:6px}
.sg span{flex:1;min-height:44px;border-radius:12px;background:var(--card);border:.8px solid var(--edge);display:flex;flex-direction:column;align-items:center;justify-content:center;font-size:12.5px;font-weight:600;line-height:1.25;text-align:center;padding:5px 2px}
.sg span em{font-style:normal;font-size:9.5px;font-weight:700;color:var(--oak2);margin-left:3px}
.sg span small{font:500 10.5px "Inter Tight","Pretendard";color:var(--ink2);line-height:1.3}
.sg span.on{background:var(--ink);color:var(--paper);border-color:var(--ink)}.sg span.on small{color:#CFC6B9}.sg span.on em{color:var(--oak1)}
.more{text-align:right;font-size:12px;font-weight:600;color:var(--ink2);padding:10px 2px 2px}
.foot{padding:12px 20px 22px;position:relative}
.fold{position:absolute;left:0;right:0;top:779px;height:0;z-index:8}
.fold::before,.fold::after{content:"";position:absolute;top:0;width:12px;border-top:2.5px solid #C2452F}.fold::after{right:0}
/* D-A: one line per option */
.set{margin-top:14px;border-radius:16px;background:var(--card);border:.8px solid var(--edge);padding:4px 12px}
.sr{display:flex;align-items:center;min-height:50px;border-top:1px solid var(--hair);gap:8px}
.sr:first-child{border-top:0}
.sr>b{width:56px;flex:none;font-size:13px;font-weight:700}
.sr>b small{display:block;font:500 10.5px "Inter Tight","Pretendard";color:var(--ink2);margin-top:1px}
.seg{flex:1;display:flex;height:36px;padding:3px;border-radius:11px;background:var(--tonal);gap:2px}
.seg span{flex:1;border-radius:8.5px;display:flex;align-items:center;justify-content:center;font-size:12.5px;font-weight:600;white-space:nowrap;gap:3px}
.seg span.on{background:var(--ink);color:var(--paper)}
.seg span i{width:4px;height:4px;border-radius:2px;background:var(--oak2);display:block}.seg span.on i{background:var(--oak1)}
.seg span small{font:500 11px "Inter Tight";opacity:.75}
.hint{font-size:11px;color:var(--ink2);display:flex;align-items:center;gap:5px;margin:8px 2px 0}.hint i{width:4px;height:4px;border-radius:2px;background:var(--oak2);display:block}
.mrow{margin-top:4px;height:40px;display:flex;align-items:center;gap:6px;font-size:12.5px;color:var(--ink2)}
.mrow b{font-weight:700;color:var(--ink)}.mrow svg{margin-left:auto}
/* D-B: summary rows */
.sum .sr{min-height:46px}
.sum .sr>b{width:auto;flex:1;font-weight:600}
.sum .v{font-size:13px;font-weight:700;display:flex;align-items:center;gap:4px}
.sum .v em{font-style:normal;font-size:9.5px;font-weight:700;color:var(--oak2)}
.sum .open{display:block;padding:10px 0 12px}
.sum .open .h{display:flex;align-items:center;margin-bottom:8px;font-size:13px;font-weight:700}
.sum .open .h svg{margin-left:auto}
/* D more screen */
.tg{display:flex;gap:10px;align-items:center;padding:10px 0;border-top:1px solid var(--line)}
.tg:first-of-type{border-top:0;padding-top:2px}
.tg .x{flex:1}.tg .x b{display:block;font-size:13px;font-weight:600}.tg .x span{display:block;font-size:11px;color:var(--ink2);line-height:1.4;margin-top:1px;word-break:keep-all}
.tg .sw{width:42px;height:25px;border-radius:13px;background:#D8CDBC;position:relative;flex:none}
.tg .sw::after{content:"";position:absolute;left:3px;top:3px;width:19px;height:19px;border-radius:10px;background:#fff}
.tg .sw.on{background:var(--ink)}.tg .sw.on::after{left:20px}
.th{display:flex;flex-wrap:wrap;gap:4px;margin-top:6px}
.th i{font-style:normal;font-size:10.5px;font-weight:600;padding:2px 7px;border-radius:8px;background:var(--tonal);color:var(--ink2)}
.th i.me{background:var(--ink);color:var(--paper)}.th i.all{background:transparent;border:1px solid var(--line)}
.eg{font-size:11px;color:var(--ink2);margin-top:7px}.eg b{font-weight:500;color:var(--ink)}

/* E */
.chat{position:absolute;inset:28px 0 0 0;background:#E4E7EA}
.chat .hd{height:48px;background:#F3F4F5;display:flex;align-items:center;padding:0 14px;gap:10px;font-size:15px;font-weight:700;color:#23272B}
.chat .who{font-size:12px;color:#5B636B;margin:16px 0 5px 58px}
.chat .av{position:absolute;left:14px;width:36px;height:36px;border-radius:14px;background:#B9C4CE}
.bub{margin:0 0 6px 58px;width:max-content;max-width:232px;background:#fff;border-radius:4px 14px 14px 14px;padding:9px 12px;font-size:14px;line-height:1.45;color:#23272B}
.bub.file{display:flex;gap:10px;align-items:center;width:236px;padding:12px}
.bub.file .f{width:40px;height:40px;border-radius:10px;background:#EEF0F2;display:grid;place-items:center;flex:none}
.bub.file b{display:block;font-size:13.5px}.bub.file span{display:block;font:500 11.5px "Inter Tight","Pretendard";color:#6D757D;margin-top:2px}
.tapr{position:absolute;width:54px;height:54px;border-radius:27px;border:2px solid rgba(194,69,47,.85);background:rgba(194,69,47,.14)}
.openw{position:absolute;left:0;right:0;bottom:0;background:#fff;border-radius:20px 20px 0 0;padding:18px 20px 26px;box-shadow:0 -6px 24px rgba(0,0,0,.18)}
.openw .h{font-size:13px;color:#5B636B;margin-bottom:12px}
.openw .a{display:flex;align-items:center;gap:12px;font-size:15px;font-weight:600;color:#23272B}
.openw .a .ic{width:44px;height:44px;border-radius:12px;background:var(--ink);display:grid;place-items:center;color:var(--paper);font-size:11px;font-weight:800;line-height:1.1;text-align:center}
.openw .o{display:flex;gap:22px;justify-content:flex-end;margin-top:16px;font-size:14px;font-weight:700;color:#3C6FD6}
.gift{position:absolute;inset:28px 0 0 0;background:var(--paper);display:flex;flex-direction:column;align-items:center;padding:0 28px}
.gift .from{margin-top:74px;font-size:13.5px;font-weight:700;color:var(--oak2)}
.gift h4{font-size:23px;font-weight:800;letter-spacing:-.5px;margin:6px 0 30px;text-align:center;line-height:1.3}
.gift .bk{position:relative}
.gift .bk .pg{border-radius:3px 6px 6px 3px;box-shadow:0 18px 34px -12px rgba(40,26,10,.5),0 2px 6px rgba(40,26,10,.2)}
.rib{position:absolute;z-index:2;right:-7px;top:16px;background:var(--oak2);color:#fff;font-size:11px;font-weight:700;padding:4px 9px 4px 10px;border-radius:3px 0 0 3px;box-shadow:0 2px 4px rgba(40,26,10,.3)}
.rib::after{content:"";position:absolute;right:0;top:100%;border:3.5px solid transparent;border-top-color:#6E4E2E;border-left-color:#6E4E2E}
.gift .meta{margin-top:22px;font:500 13px "Inter Tight","Pretendard";color:var(--ink2)}
.gift .bar{width:200px;height:4px;border-radius:2px;background:var(--line);margin-top:26px;overflow:hidden}.gift .bar i{display:block;width:62%;height:100%;background:var(--ink)}
.gift .st{font-size:12.5px;color:var(--body);margin-top:10px}
.gift .ft{position:absolute;left:20px;right:20px;bottom:26px}
.gift .ft p{font-size:12px;color:var(--ink2);text-align:center;margin:0 0 12px;line-height:1.5}
.shelf{position:absolute;inset:28px 0 0 0;background:radial-gradient(120% 60% at 50% 0,#F7F2EA,#EFE8DC)}
.shelf .hd{display:flex;align-items:flex-start;padding:10px 14px 0 24px}
.shelf .hd .t{flex:1}.shelf .hd .t b{display:block;font-size:25px;font-weight:800;letter-spacing:-.7px;line-height:1.2}
.shelf .hd .t span{display:block;font:500 13px "Inter Tight","Pretendard";color:var(--ink2);margin-top:3px}
.shelf .hd .i{width:44px;height:44px;display:grid;place-items:center;color:var(--ink2)}
.rowb{display:flex;gap:22px;padding:0 30px;align-items:flex-end;margin-top:26px}
.rowb .bkk{position:relative}
.rowb .pg{border-radius:2px 5px 5px 2px;box-shadow:0 10px 18px -8px rgba(40,26,10,.5),inset 3px 0 0 rgba(0,0,0,.12)}
.plank{height:10px;margin:0 16px;border-radius:2px;background:linear-gradient(#C69C6D,#A97C4E);box-shadow:0 6px 10px -4px rgba(40,26,10,.4)}
.subs{display:flex;gap:22px;padding:9px 30px 0}
.subs div{font-size:12.5px;font-weight:700;line-height:1.35}.subs span{display:block;font:500 11.5px "Inter Tight","Pretendard";color:var(--ink2)}
.subs span.g{color:var(--oak2);font-weight:600}
.fab{position:absolute;right:20px;bottom:24px;height:52px;padding:0 20px 0 16px;border-radius:26px;background:var(--ink);color:var(--paper);display:flex;align-items:center;gap:6px;font-size:15px;font-weight:700;box-shadow:0 8px 18px -6px rgba(40,26,10,.5)}
.empty{position:absolute;left:0;right:0;top:250px;text-align:center}
.empty b{display:block;font-size:17px;font-weight:700}.empty p{font-size:13px;color:var(--body);margin:6px 0 0;line-height:1.55}
.glink{position:absolute;left:20px;bottom:30px;font-size:13px;font-weight:700;color:var(--ink);display:flex;align-items:center;gap:6px;height:40px;padding:0 14px 0 11px;border-radius:20px;border:1.3px solid #B5AA99;background:rgba(249,245,238,.8)}
.dim{position:absolute;inset:0;background:rgba(30,22,14,.42);z-index:5}
.dlg{position:absolute;left:28px;right:28px;top:50%;transform:translateY(-50%);background:var(--paper);border-radius:22px;padding:22px 22px 12px;z-index:6}
.dlg h5{font-size:17px;font-weight:800;margin:0 0 8px}.dlg p{font-size:13.5px;line-height:1.5;color:var(--body);margin:0;word-break:keep-all}
.dlg .ac{display:flex;justify-content:flex-end;gap:4px;margin-top:14px}
.dlg .ac span{height:40px;padding:0 12px;display:flex;align-items:center;font-size:14px;font-weight:700;color:var(--ink)}
.dlg .ac span.q{color:var(--ink2);font-weight:600}
.dlg .mini{display:flex;gap:12px;align-items:center;margin:0 0 12px}
.dlg .mini b{display:block;font-size:14px}.dlg .mini span{display:block;font:500 12px "Inter Tight","Pretendard";color:var(--ink2);margin-top:2px}
.dlg .fld{height:48px;border-radius:10px;border:1px solid #B5AA99;margin-top:12px;padding:6px 12px;font-size:14.5px}
.dlg .fld i{display:block;font-style:normal;font-size:10.5px;color:var(--ink2)}
.dlg .chk{display:flex;gap:9px;align-items:flex-start;margin-top:12px;font-size:13px;line-height:1.45;color:var(--body)}
.dlg .chk u{flex:none;width:20px;height:20px;border-radius:6px;background:var(--ink);display:grid;place-items:center;margin-top:1px}
.sett{position:absolute;inset:28px 0 0 0;background:var(--paper)}
.sett .li{display:flex;align-items:center;gap:12px;padding:0 20px;height:58px;border-bottom:1px solid var(--hair);font-size:15px;font-weight:600}
.sett .li span{display:block;font-size:12px;font-weight:400;color:var(--ink2);margin-top:1px}
.sett .li svg:last-child{margin-left:auto}
"""

P = {
    "left": "M15 5l-7 7 7 7", "right": "M9 5l7 7-7 7", "x": "M5 5l14 14M19 5L5 19", "down": "M5 9l7 7 7-7", "up": "M5 15l7-7 7 7",
    "undo": "M9 14L4 9l5-5M4 9h10.5a5.5 5.5 0 010 11H11", "swap": "M4 8h14l-3-3M20 16H6l3 3", "del": "M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13",
    "lock": "M7 11V8a5 5 0 0110 0v3M5 11h14v10H5z", "gift": "M4 11h16v10H4zM3 7h18v4H3zM12 7v14M12 7c-2-4-7-3-5 0M12 7c2-4 7-3 5 0",
    "gear": "M12 9a3 3 0 100 6 3 3 0 000-6zM12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M19 5l-2 2M7 17l-2 2", "grid": "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z",
    "plus": "M12 5v14M5 12h14", "spread": "M3 6c3-1 6-1 9 1 3-2 6-2 9-1v13c-3-1-6-1-9 1-3-2-6-2-9-1zM12 7v13", "file": "M6 3h8l4 4v14H6zM14 3v4h4", "check": "M5 12l5 5 9-10",
    "more": "M5 12h.01M12 12h.01M19 12h.01",
}


def ic(name: str, size: int = 20, w: float = 2, color: str = "currentColor") -> str:
    return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"><path d="{P[name]}"/></svg>'


SB = '<div class="sb"><span>9:41</span><i></i></div>'


def cover(w: int, photo: str = S(1), title: str = "발리", date: str = "2026. 5. 1 – 5. 8", style: str = "") -> str:
    return f'<div class="pg cover" style="width:{w}px;height:{round(w * 16 / 9)}px;{style}"><img src="{photo}"><div class="dt">{date}</div><div class="ti">{title}</div></div>'


def inner(w: int, photos: list[tuple[str, str]], cap: str, no: int, body: str = "", sel: int = -1, ratio: str = "4/3", ed: str = "", style: str = "", where: str = "") -> str:
    ph = "".join(f'<div class="ph{" sel" if i == sel else ""}"><img src="{p}" style="aspect-ratio:{ratio};object-position:{pos}">{f"<div class=wh>{where}</div>" if where and i == 0 else ""}</div>' for i, (p, pos) in enumerate(photos))
    return f'<div class="pg in" style="width:{w}px;height:{round(w * 16 / 9)}px;{style}"><div class="pi">{ph}<div class="cp"><span class="{ed}">{cap}</span></div>{f"<div class=bd>{body}</div>" if body else ""}</div><div class="no">{no}</div></div>'


def shot(sid: str, tag: str, kind: str, phone: str, cap: str) -> str:
    return f'<div class="shot" id="{sid}"><span class="tag {kind}">{tag}</span>{phone}<div class="cap">{cap}</div></div>'


def phone(inner_html: str, cls: str = "") -> str:
    return f'<div class="phone {cls}">{SB}{inner_html}</div>'


# ---------------------------------------------------------------- A 미리보기
RBAR = f'<div class="rbar"><div class="bk">{ic("left", 20)}</div><div class="t">발리</div><div class="sp">{ic("spread", 18, 1.7)}두 쪽으로</div></div>'
a0 = phone(f"""<div class="rd">{RBAR}<div class="fit" style="top:52px">{cover(342)}</div>
<div class="sheet"><div class="t">아직 확정 전이에요 · 마음에 안 들면 지울 수 있어요</div><div class="s">표지와 3쪽까지 미리 볼 수 있어요. 확정하면 나머지 쪽이 열리고 바로 다듬을 수 있어요.</div>
<div class="btn">확정하고 다듬기</div><div class="btn ghost">취소하고 지우기</div></div></div>""")
SLIM = lambda t, s, ok, no: f'<div class="sheet slim"><div class="t">{t}</div><div class="s">{s}</div><div class="r"><div class="btn ghost">{no}</div><div class="btn">{ok}</div></div><div class="gbar"></div></div>'
a1 = phone(f"""<div class="rd">{RBAR}<div class="fit" style="top:54px;bottom:auto">{cover(288)}</div><div class="rpill" style="bottom:149px">표지 · 24쪽</div>
{SLIM("아직 확정 전이에요", "표지와 3쪽까지 보여요. 마음에 안 들면 지울 수 있어요.", "확정하고 다듬기", "취소하고 지우기")}</div>""")
a2 = phone(f"""<div class="rd">{RBAR}<div class="fit" style="top:54px;bottom:auto">{inner(288, [(S(1), "50% 50%"), (S(6), "50% 40%")], "물이 생각보다 차갑다.", 2, body="첫날은 숙소 앞 바다에서 해가 질 때까지 있었다.", where="사누르 · 5.1 16:20")}</div><div class="rpill" style="bottom:150px">2 / 24</div>
{SLIM("아직 결제 확정 전이에요", "표지와 3쪽까지 보여요. 마음에 안 들면 전액 환불돼요.", "결제 확정하고 다듬기", "취소하고 환불받기")}</div>""")
a3 = f"""<div class="phone land" style="height:204px">
<div style="position:absolute;inset:0;background:var(--bookbg)"></div>
<div class="rbar" style="height:30px;padding:0 8px 0 2px"><div class="bk" style="height:30px;width:28px">{ic("left", 15)}</div><div class="t" style="font-size:11.5px">발리</div><div class="sp" style="font-size:10px;margin-right:6px">한 쪽으로</div></div>
<div style="position:absolute;left:0;top:30px;bottom:0;width:232px;display:flex;justify-content:center;align-items:center;gap:1px">{cover(92)}{inner(92, [(S(6), "50% 40%")], "물이 생각보다 차갑다.", 1)}</div>
<div style="position:absolute;right:0;top:30px;bottom:0;width:128px;background:var(--paper);padding:12px 10px 0;border-radius:12px 0 0 0">
<div style="font-size:11px;font-weight:800;line-height:1.35">아직 확정 전이에요</div><div style="font-size:9.5px;line-height:1.45;color:var(--body);margin-top:3px;word-break:keep-all">표지와 3쪽까지 보여요. 마음에 안 들면 지울 수 있어요.</div>
<div class="btn" style="height:30px;font-size:10.5px;margin-top:9px">확정하고 다듬기</div><div class="btn ghost" style="height:30px;font-size:10.5px;margin-top:5px;border-width:1px">취소하고 지우기</div></div></div>"""

# ---------------------------------------------------------------- B 되돌리기
TB = f'<div class="tb"><div class="x">{ic("x", 22)}</div><div class="t">다듬기</div><div class="sv">바로 저장</div></div>'
STEPS = lambda i: '<div class="steps">' + "".join(f'<span class="{"on" if k == i else ""}">{n}</span>' for k, n in enumerate(["표지", "색", "글자", "문구", "사진", "확인"])) + "</div>"
NAV = f'<div class="nv l">{ic("left", 20)}</div><div class="nv r">{ic("right", 20)}</div>'
PAGE2 = lambda w, top: inner(w, [(S(6), "50% 40%"), (S(1), "50% 50%")], "성산에서 배를 타고 우도로", 2, sel=1, ratio="16/10", style=f"top:{top}px")
ACTS = f'<div class="acts"><div class="a1">{ic("swap", 19)}다른 사진으로</div><div class="a2">{ic("del", 18)}빼기</div></div>'
BB = lambda nxt, prev=True: f'<div class="bb">{"<div class=bk2>이전</div>" if prev else ""}<div class="nx">다음<small>{nxt}</small></div></div>'
TIP = '<div class="tip">끌어서 옮기고 · 두 손가락으로 키워요</div>'
b0 = phone(f"""{TB}{STEPS(4)}<div class="pv" style="height:492px">{PAGE2(244, 42)}{TIP}{NAV}<div class="pc">2쪽 / 23</div></div>
<div class="pn"><div class="rst">{ic("undo", 15)}원본으로</div>{ACTS}</div>{BB("확인")}
<div class="note" style="right:86px;top:607px">이 줄이 생기면서 쪽이 24px 줄어요</div>""")
b1 = phone(f"""{TB}{STEPS(4)}<div class="pv" style="height:516px">{PAGE2(256, 42)}{TIP}{NAV}<div class="pc">2쪽 / 23</div>
<div class="snack">사진을 바꿨어요<b>취소</b></div><div class="undo">{ic("undo", 15, 2.2)}되돌리기</div></div>
<div class="pn">{ACTS}</div>{BB("확인")}""")
b2 = phone(f"""{TB}{STEPS(4)}<div class="pv" style="height:516px">{inner(256, [(S(6), "50% 40%"), (S(2), "50% 50%")], "성산에서 배를 타고 우도로", 2, ratio="16/10", style="top:42px")}{TIP}{NAV}<div class="pc">2쪽 / 23</div>
<div class="snack">사진을 처음대로 되돌렸어요<b>취소</b></div></div>
<div class="pn">{ACTS}</div>{BB("확인")}""")
b3 = phone(f"""{TB}{STEPS(1)}<div class="pv" style="height:440px">
<div style="position:absolute;left:50%;top:22px;transform:translateX(-50%);display:flex;gap:2px">{inner(170, [(S(3), "50% 50%")], "골목마다 색이 달랐다", 3, ratio="4/5", style="position:static;transform:none;background:#EFE6D8")}{inner(170, [(S(4), "50% 50%"), (S(5), "50% 50%")], "저녁은 꼬치 두 개", 4, style="position:static;transform:none;background:#EFE6D8")}</div>
<div style="position:absolute;left:0;right:0;bottom:5px;display:flex;justify-content:center;align-items:center;gap:8px"><div class="nv" style="position:static;margin:0;width:32px;height:32px">{ic("left", 18)}</div><div class="pc" style="position:static;transform:none">3–4쪽</div><div class="nv" style="position:static;margin:0;width:32px;height:32px">{ic("right", 18)}</div></div>
<div class="undo">{ic("undo", 15, 2.2)}되돌리기</div></div>
<div class="pn"><div class="ol" style="margin-top:2px">종이 색</div><div style="display:grid;grid-template-columns:repeat(7,38px);justify-content:space-between;row-gap:10px">
{"".join(f'<i style="display:block;width:38px;height:38px;border-radius:19px;background:{c};box-shadow:inset 0 0 0 1px rgba(60,40,20,.16);{"outline:2.5px solid var(--ink);outline-offset:3px" if c == "#EFE6D8" else ""}"></i>' for c in ["#F9F5EE", "#EFE6D8", "#E3E8E1", "#DCE4EA", "#EADFE0", "#2B2B2D", "#1F3A6E", "#F4F3EF", "#E8DCC4", "#C9D5C4", "#B9CAD8", "#D9BFC2", "#4A4640", "#6E3B2E"])}</div></div>{BB("글자")}""")

# ---------------------------------------------------------------- C 문구 확대
keys = lambda s: "".join(f"<span>{c}</span>" for c in s)
KB = f"""<div class="kb"><div class="kr">{keys("ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔ")}</div><div class="kr">{keys("ㅁㄴㅇㄹㅎㅗㅓㅏㅣ")}</div>
<div class="kr"><span class="fn">⇧</span>{keys("ㅋㅌㅊㅍㅠㅜㅡ")}<span class="fn">⌫</span></div><div class="kr"><span class="fn">!#1</span><span>,</span><span class="sp">한국어</span><span>.</span><span class="go">↵</span></div><div class="gbar"></div></div>"""
TW = '협재, 물빛이<span class="tw"><i> 맑던</i><i> 첫</i><i> 오</i><i>후</i></span>'
STRIP = '<div class="fs">' + "".join(f'<div class="{"on" if i == 1 else ""}">{(cover(40, S(1), "제주", "") if i == 0 else inner(40, [(S((i * 3) % 10 + 1), "50% 50%")], "", i))}{"표지" if i == 0 else i}</div>' for i in range(7)) + "</div>"


def cphone(kind: str) -> str:
    return phone(f"""<div class="cbars">{TB}{STEPS(3)}</div>
<div class="cpv">{inner(224, [(S(1), "50% 50%")], TW, 1, ratio="3/4", ed="ed cur", where="협재 해변 · 6.12 14:20")}</div>
<div class="cpn"><div class="pn">{STRIP}</div>{BB("사진")}</div>
<div class="acc"><div class="r1">1쪽 · 한 줄<em>14 / 40</em><div class="hop"><span>이전 글</span><span>다음 글</span></div></div><div class="r2"><div class="inp"><span>{TW}</span><u></u></div><div class="ok">완료</div></div></div>{KB}""", f"typing {kind}")


# ---------------------------------------------------------------- D 어떤 책으로
TH = [("a", "여백의 책", "큰 사진, 넓은 여백"), ("photo", "사진만", "글 없이 꽉 채워서"), ("album", "앨범", "인화 사진에 손메모"), ("b", "기록 카드", "장소마다 번호 카드")]
CHIPS = '<div class="chips">' + "".join(f'<div class="chip{" on" if i == 0 else ""}"><div class="c"><img src="{CV(t)}"></div><b>{n}{"<em>추천</em>" if i == 0 else ""}</b><span>{c}</span></div>' for i, (t, n, c) in enumerate(TH)) + "</div>"
HEAD = f"""<div class="top"><div class="b">{ic("left", 20)}</div></div><div class="nb"><h3>어떤 책으로 만들까요?</h3><p class="lead">샘플 사진으로 모양을 미리 봐요. 책은 고른 86장으로 만들어요</p>{CHIPS}
<div class="hero"><div style="filter:drop-shadow(0 6px 14px rgba(40,26,10,.25))"><img src="{CV("a")}" style="display:block;width:150px;height:200px;object-fit:cover;border-radius:3px"></div></div>
<div class="dots"><i class="on"></i><i></i><i></i><i></i></div><div class="ctr"><div class="p">1 / 4 · 표지</div><div class="nm">여백의 책<em>추천</em></div><div class="f1"><b>풍경이 좋았던 여행</b>에 어울려요</div><div class="f2">큰 사진 · 넓은 여백 · 한 줄 캡션</div></div>"""
sg = lambda items, on: '<div class="sg">' + "".join(f'<span class="{"on" if i == on else ""}"><div>{l}{"<em>추천</em>" if r else ""}</div>{f"<small>{s}</small>" if s else ""}</span>' for i, (l, s, r) in enumerate(items)) + "</div>"
FOOT = '<div class="foot"><div class="btn">이 모양으로 사진 고르기</div></div>'
LEN = sg([("짧게", "16쪽", 0), ("보통", "24쪽", 0), ("길게", "36쪽", 1)], 2)
TXT = sg([("사진만", "", 0), ("짧은 캡션", "", 1), ("캡션 + 글", "", 0)], 1)
VID = sg([("영상 포함", "", 0), ("사진만", "", 0)], 0)
PPL = sg([("섞어서", "", 1), ("풍경 위주", "", 0), ("사람 위주", "", 0)], 0)
QLT = sg([("조금 낮추기", "화면으로 볼 때", 1), ("원본 그대로", "인쇄용 · 2400px", 0)], 0)
d0 = phone(f"""{HEAD}<div class="ol">길이<em>사진 86장 · 8일</em></div>{LEN}<div class="ol">글</div>{TXT}<div class="ol">영상<em>영상 3개</em></div>{VID}
<div class="ol">사람 사진</div>{PPL}<div class="ol">사진·영상 화질</div>{QLT}<div class="more">말투·판형·영상 더 보기 ›</div></div>{FOOT}<div class="fold"></div>""", "long")
seg = lambda items, on: '<div class="seg">' + "".join(f'<span class="{"on" if i == on else ""}">{"<i></i>" if r else ""}{l}{f"<small>{s}</small>" if s else ""}</span>' for i, (l, s, r) in enumerate(items)) + "</div>"
ROWS = f"""<div class="sr"><b>길이</b>{seg([("짧게", "16", 0), ("보통", "24", 0), ("길게", "36", 1)], 2)}</div>
<div class="sr"><b>글</b>{seg([("사진만", "", 0), ("짧은 캡션", "", 1), ("캡션 + 글", "", 0)], 1)}</div>
<div class="sr"><b>사람 사진</b>{seg([("섞어서", "", 1), ("풍경 위주", "", 0), ("사람 위주", "", 0)], 0)}</div>
<div class="sr"><b>영상<small>3개</small></b>{seg([("넣기", "", 1), ("빼기", "", 0)], 0)}</div>
<div class="sr"><b>화질</b>{seg([("가볍게", "", 1), ("원본 · 인쇄용", "", 0)], 0)}</div>"""
MROW = lambda s: f'<div class="mrow"><b>더 고르기</b>{s}{ic("right", 16, 2, "#655C51")}</div>'
d1 = phone(f"""{HEAD}<div class="set">{ROWS}</div><div class="hint"><i></i>사진 86장 · 8일에 맞춘 추천이에요</div>{MROW("말투 · 장 나누기 · 넣을 쪽 · 판형")}</div>{FOOT}<div class="fold"></div>""", "long")
sumrow = lambda k, v, rec=True: f'<div class="sr"><b>{k}</b><div class="v">{v}{"<em>추천</em>" if rec else ""}</div>{ic("down", 16, 2, "#655C51")}</div>'
d2 = phone(f"""{HEAD}<div class="set sum">{sumrow("길이", "길게 · 36쪽")}
<div class="sr open"><div class="h">글{ic("up", 16, 2, "#655C51")}</div>{seg([("사진만", "", 0), ("짧은 캡션", "", 1), ("캡션 + 글", "", 0)], 2)}</div>
{sumrow("사람 사진", "섞어서")}{sumrow("영상 3개", "넣기")}{sumrow("화질", "가볍게")}</div>{MROW("말투 · 장 나누기 · 넣을 쪽 · 판형")}</div>{FOOT}<div class="fold"></div>""", "long")
tgl = lambda t, s, on, th: f'<div class="tg"><div class="x"><b>{t}</b><span>{s}</span><div class="th">{th}</div></div><div class="sw{" on" if on else ""}"></div></div>'
d3 = phone(f"""<div class="top"><div class="b">{ic("left", 20)}</div><div class="rr">추천으로 되돌리기</div></div><div class="nb"><h3>더 고르기<small>(안 바꿔도 돼요)</small></h3>
<div class="ol">말투<em>일기를 넣으면 그 말투로</em></div>{sg([("담담한 일기체", "", 0), ("다정한 존댓말", "", 0), ("유머", "", 0)], 0)}<div class="eg">예: <b>"물이 생각보다 차갑다."</b></div>
<div class="ol" style="margin-top:16px">장 나누기</div>{sg([("날짜별", "첫째 날 · 둘째 날", 0), ("장소별", "사누르 · 우붓 · 스미냑", 0)], 0)}
<div class="ol" style="margin-top:16px">넣을 쪽<em>지금 고른 테마: 여백의 책</em></div>
{tgl("동선 지도", "사진에 든 위치로 다닌 길을 그려요", True, '<i class="all">모든 테마</i>')}
{tgl("차례 쪽", "표지 다음에 날마다 들른 곳과 쪽수", False, '<i class="me">여백의 책</i><i>기록 카드</i><i>일기</i>')}
<div class="ol" style="margin-top:8px">판형<em>PDF는 고른 판형으로 다시 짜요</em></div>{sg([("폰 세로", "화면으로 볼 때", 0), ("A5 세로", "인쇄", 0), ("정사각", "20cm · 인쇄", 0)], 0)}
<div class="tg" style="border-top:0;margin-top:8px"><div class="x"><b>사진 톤 맞추기</b><span>켜면 한 권을 같은 느낌으로. 원본 파일은 안 바뀌어요</span></div><div class="sw"></div></div></div>
<div class="foot"><div class="btn">이대로 고르기</div></div>""", "long")

# ---------------------------------------------------------------- E 선물받은 책
e1 = phone(f"""<div class="chat"><div class="hd">{ic("left", 20, 2, "#23272B")}민지</div>
<div class="who">민지</div><div class="av" style="top:86px"></div><div class="bub">발리 사진으로 책 만들었어!<br>여행 한 권 앱으로 열면 돼</div>
<div class="bub file"><div class="f">{ic("file", 22, 1.8, "#5B636B")}</div><div><b>발리.tbook</b><span>48.2MB</span></div></div>
<div class="tapr" style="left:66px;top:150px"></div>
<div class="openw"><div class="h">다른 앱으로 열기</div><div class="a"><div class="ic">여행<br>한 권</div>여행 한 권</div><div class="o"><span>한 번만</span><span>항상</span></div></div></div>""")
GIFTBK = lambda w: f'<div class="bk"><div class="rib">선물</div>{cover(w)}</div>'
e2 = phone(f"""<div class="gift"><div class="from">민지 님이 보낸 책</div><h4>책이 도착했어요</h4>{GIFTBK(168)}<div class="meta">발리 · 24쪽 · 48MB</div>
<div class="bar"><i></i></div><div class="st">책장에 꽂는 중이에요</div></div>""")
e3 = phone(f"""<div class="gift"><div class="from">민지 님이 보낸 책</div><h4>책장에 꽂았어요</h4>{GIFTBK(168)}<div class="meta">발리 · 24쪽 · 5.1–5.8</div>
<div class="ft"><p>글·색·글자는 내 마음대로 다듬을 수 있어요.<br>사진은 받은 그대로예요.</p><div class="btn">펼쳐 보기</div></div></div>""")
SHD = lambda sub: f'<div class="hd"><div class="t"><b>내 책장</b><span>{sub}</span></div><div class="i">{ic("gear", 21, 1.6)}</div><div class="i">{ic("grid", 19, 1.6)}</div></div>'
BOOKS = f"""<div class="rowb"><div class="bkk"><div class="rib" style="top:12px;right:-6px;font-size:10px;padding:3px 7px">선물</div>{cover(128)}</div><div class="bkk">{cover(128, S(7), "교토", "")}</div></div><div class="plank"></div>
<div class="subs"><div style="width:128px">발리<span class="n">5.1 · 24쪽</span><span class="g">민지 님의 선물</span></div><div style="width:128px">교토<span class="n">3.14 · 36쪽</span></div></div>"""
e4 = phone(f"""<div class="shelf">{SHD("2권 · 사진 54장")}{BOOKS}<div class="fab">{ic("plus", 20, 2.4)}새 책</div></div>""")
e5 = phone(f"""<div class="shelf">{SHD("아직 비어 있어요")}<div class="empty"><b>여행 사진을 책 한 권으로</b><p>사진을 고르면 책으로 엮어 드려요</p></div>
<div class="glink">{ic("gift", 17, 1.8)}선물 받은 책 넣기</div><div class="fab">{ic("plus", 20, 2.4)}첫 책 만들기</div></div>""")
e6 = phone(f"""<div class="sett"><div class="top"><div class="b">{ic("left", 20)}</div><b style="font-size:16px">설정</b></div>
<div class="li">{ic("gift", 21, 1.7)}<div>선물 받은 책 넣기<span>받은 .tbook 파일을 골라요</span></div>{ic("right", 17, 2, "#655C51")}</div>
<div class="li">{ic("gear", 21, 1.6)}<div>사진 접근 권한</div>{ic("right", 17, 2, "#655C51")}</div><div class="li">{ic("file", 21, 1.6)}<div>이용 안내</div>{ic("right", 17, 2, "#655C51")}</div></div>""")
e7 = phone(f"""{TB}{STEPS(4)}<div class="pv" style="height:498px">{inner(246, [(S(6), "50% 40%"), (S(1), "50% 50%")], "성산에서 배를 타고 우도로", 2, sel=1, ratio="16/10", style="top:42px")}{TIP}{NAV}<div class="pc">2쪽 / 23</div></div>
<div class="pn"><div class="lockn">{ic("lock", 20, 1.8, "#655C51")}<div><b>선물받은 책은 사진을 바꾸거나 뺄 수 없어요</b><span>끌어서 옮기기, 키우기는 돼요</span></div></div></div>{BB("확인")}""")
SHELFBG = f'<div class="shelf">{SHD("2권 · 사진 54장")}{BOOKS}</div><div class="dim"></div>'
MINI = f'<div class="mini">{cover(44)}<div><b>발리</b><span>민지 님의 선물 · 12.1에 받음</span></div></div>'
e8 = phone(f"""{SHELFBG}<div class="dlg"><h5>이미 책장에 있는 책이에요</h5>{MINI}<p>같은 책을 한 권 더 꽂을 수도 있어요.</p>
<div class="ac"><span class="q">한 권 더 꽂기</span><span>있는 책 열기</span></div></div>""")
e9 = phone(f"""{SHELFBG}<div class="dlg"><h5>책을 열 수 없어요</h5><p>파일이 다 받아지지 않았어요. 메신저에서 다시 받거나, 보낸 사람에게 한 번 더 보내 달라고 해 주세요.</p>
<div class="ac"><span>확인</span></div></div>""")
e10 = phone(f"""{SHELFBG}<div class="dlg"><h5>책 선물하기</h5><p>책을 파일 하나로 묶어 보내요. 받는 사람도 여행 한 권 앱이 있어야 열 수 있어요.</p>
<div class="fld"><i>보내는 사람 이름 (선택)</i>민지</div><div class="chk"><u>{ic("check", 14, 3, "#F4EFE7")}</u><div>앱 설치 링크도 같이 보내기<br><span style="font-size:12px;color:var(--ink2)">파일 다음에 메시지로 한 번 더 보내요</span></div></div>
<p class="n" style="font-size:12.5px;color:var(--ink2);margin-top:12px">파일 크기 약 48MB</p><div class="ac"><span class="q">취소</span><span>보내기</span></div></div>""")

BODY = f"""<div class="wrap"><div class="k">R39 · 2026-12-03 · 시안 (앱 코드는 안 건드렸어요)</div><h1>여행 한 권 · 다섯 가지 손보기</h1>
<p class="intro">A 미리보기 · B 되돌리기 · C 문구 확대 · D 책 고르기 · E 선물받은 책. 화면은 360dp 폭 실제 크기예요. 근거는 같은 폴더 DESIGN.md.</p>

<h2><b>A</b>미리보기에서 책이 다 보이게</h2><p class="sec">확정 전 시트가 236dp를 덮어서 쪽 아래 1/4이 안 보였어요. 시트를 한 줄 버튼으로 낮추고, 쪽은 시트 위 남는 칸에 맞춰 줄여요.</p>
{shot("a0", "지금", "now", a0, "<b>시트가 책을 덮어요</b>제목이 가려지고, 쪽 번호 알약도 시트 밑에 깔려 있어요.")}
{shot("a1", "제안", "rec", a1, "<b>쪽 전체가 시트 위에</b>버튼 둘을 한 줄로(왼쪽 지우기, 오른쪽 확정). 시트 236→140dp, 쪽은 폭 342→288dp로 줄어요. 쪽 번호도 시트 위로 올렸어요.")}
{shot("a2", "제안 · 유료 책", "rec", a2, "<b>가장 긴 문구로 확인</b>「결제 확정하고 다듬기」「취소하고 환불받기」도 360dp에서 한 줄에 들어가요.")}
{shot("a3", "제안 · 두 쪽으로(가로)", "rec", a3, "<b>가로에서는 시트를 오른쪽으로</b>가로는 높이가 모자라서 아래 시트를 두면 책이 반도 안 보여요. 오른쪽 기둥으로 옮겨요. (그림은 축소)")}

<h2><b>B</b>「원본으로」→ 쪽 안 「되돌리기」</h2><p class="sec">바꾼 게 생기면 카드 위에 줄이 하나 생겨 쪽이 줄었다 늘었다 했어요. 쪽 미리보기 오른쪽 아래에 띄워서 자리 변화를 없애요.</p>
{shot("b0", "지금", "now", b0, "<b>카드 위에 「원본으로」 줄</b>바꾸는 순간 쪽이 24dp 작아지고, 되돌리면 다시 커져요.")}
{shot("b1", "제안 · 가장 붐비는 순간", "rec", b1, "<b>오른쪽 아래 「되돌리기」</b>쪽 번호 알약과 같은 줄, 오른쪽 화살표는 가운데 높이, 알림은 그 위 줄이라 서로 안 겹쳐요. 책의 쪽 번호(오른쪽 아래 작은 숫자)는 버튼에 가려질 수 있어요. 알림 속 한 번 취소는 「취소」로 이름을 바꿔 둘을 구분해요.")}
{shot("b2", "제안 · 누른 뒤", "rec", b2, "<b>이 단계에서 바꾼 것만 처음대로</b>확인 창 없이 바로 되돌리고, 알림의 「취소」로 4초 안에 다시 살릴 수 있어요. 바꾼 게 없으면 버튼은 사라져요(자리 변화 없음).")}
{shot("b3", "제안 · 색 단계", "rec", b3, "<b>화살표가 아래 줄에 있는 단계</b>‹ 3–4쪽 › 묶음과 24dp 떨어져요. 360dp가 가장 좁은 경우예요.")}

<h2><b>C</b>문구 — 글 칠 때 확대를 부드럽게</h2><p class="sec">아래 두 화면은 같은 동작이에요. 위가 제안, 아래가 지금 코드가 하는 일을 흉내 낸 것(실기기 녹화 아님). 7초마다 되풀이돼요.</p>
{shot("c1", "제안", "rec", cphone("new"), "<b>한 번에 들어가고, 치는 동안 가만히</b>쪽·자판·위 막대가 같은 곡선으로 320ms에 같이 움직여요. 치는 동안 배율은 그대로, 끝나면 260ms에 제자리로.")}
{shot("c0", "지금 (코드 기준 재현)", "now", cphone("old"), "<b>툭툭 끊기는 이유 셋</b>① 위 막대가 한 프레임에 사라져 쪽이 튀고 ② 자판이 올라오는 동안 매 프레임 목표를 다시 잡고 ③ 배율이 글 폭에 묶여 있어서 한 글자 칠 때마다 쪽이 줄어요.")}
<div class="spec"><table>
<tr><td>무엇을</td><td>쪽 하나만 <b>translate + scale</b>. 미리보기 칸 크기는 자판 높이가 정해진 뒤 한 번만 바꿔요.</td></tr>
<tr><td>배율</td><td>글 폭이 아니라 <b>글자 크기</b>로 정해요. 화면에서 16–18dp로 보이게, 1.0–1.8배 사이. 치는 동안 고정.</td></tr>
<tr><td>들어갈 때</td><td><b>320ms</b> · cubic-bezier(.2, .8, .2, 1) — 빨리 출발해 천천히 멈춤. 자판 올라오는 속도와 맞춰요.</td></tr>
<tr><td>나올 때</td><td><b>260ms</b> · cubic-bezier(.3, 0, .2, 1). 위 막대·아래 카드는 같은 시간에 서서히.</td></tr>
<tr><td>다음 글</td><td>배율은 그대로, 위치만 <b>220ms</b> 이동. 같은 쪽 안에서는 줄였다 키우지 않아요.</td></tr>
<tr><td>다시 잡기</td><td>크기 변화가 80ms 멈췄을 때, 그리고 글 줄 수가 바뀔 때만. 글자마다 다시 잡지 않아요.</td></tr>
<tr><td>움직임 줄이기</td><td>기기 설정이 켜져 있으면 움직임 없이 150ms 페이드.</td></tr></table></div>

<h2><b>D</b>어떤 책으로 만들까요?</h2><p class="sec">사람 사진·화질을 밖으로 꺼내면 고를 게 다섯으로 늘어요. 그래서 먼저 줄였어요: 설명 줄을 없애고 한 줄에 하나씩, 추천값을 미리 골라 두고, 겹치는 「영상 쪽」은 하나로 합쳤어요. 긴 그림은 스크롤 전체, 양옆 빨간 눈금이 첫 화면이 끝나는 곳이에요.</p>
{shot("d0", "그냥 꺼내면", "now", d0, "<b>지금 모양 그대로 둘을 더하면</b>옵션 다섯 묶음이 약 415dp. 버튼까지 한참 내려가요.")}
{shot("d1", "A안 · 한 줄에 하나", "rec", d1, "<b>추천: 이름 왼쪽, 선택 오른쪽</b>다섯 개가 카드 하나 260dp에 들어가요(지금 세 묶음 250dp와 거의 같음). 갈색 점이 추천값. 영상이 없으면 영상 줄이, 「사진만」 테마면 글 줄이 아예 안 나와요.")}
{shot("d2", "B안 · 요약 줄", "", d2, "<b>대안: 값만 보여 주고 누르면 펼침</b>더 조용하지만 바꿀 때마다 한 번 더 눌러야 해요. 거의 안 바꾸는 사람이 대부분이라는 게 확인되면 이쪽.")}
{shot("d3", "더 고르기 (A·B 공통)", "rec", d3, "<b>넣을 쪽에 들어가는 테마 표시</b>고른 테마는 먹색 칩. 고른 테마에 없는 쪽은 스위치를 흐리게 하고 「이 테마에는 없어요」. 영상 쪽은 바깥 「영상」과 같은 값이라 뺐고, 숫자 쪽은 지금 어느 테마에도 그 쪽이 없어서 뺐어요.")}

<h2><b>E</b>선물받은 책 등록</h2><p class="sec">파일을 누르면 바로 책장에 꽂히는 지금 흐름은 그대로 두고, 빠진 곳을 채워요: 도착 화면, 앱 안에서 넣는 길, 책장 표시, 겹침·실패·앱 없는 경우.</p>
{shot("e1", "1 · 메신저에서", "", e1, "<b>파일을 누르면 여행 한 권이 열려요</b>지금도 되는 길. 다만 내려받기 폴더처럼 파일 이름이 안 넘어오는 곳에서는 앱이 목록에 안 떠요 → 6번이 그 대비예요.")}
{shot("e2", "2 · 도착 (여는 중)", "rec", e2, "<b>누가 보냈는지 먼저</b>지금은 작은 진행 창만 떠요. 큰 파일은 몇 초 걸리니 그동안 표지와 보낸 사람을 보여 줘요.")}
{shot("e3", "3 · 도착 (다 됨)", "rec", e3, "<b>확인을 묻지 않고 꽂은 뒤 알려요</b>뭘 고칠 수 있고 없는지 한 번만 말해요. 처음 연 사람도 권한 안내보다 이 화면이 먼저예요.")}
{shot("e4", "4 · 책장", "rec", e4, "<b>표지에 「선물」 띠 + 보낸 사람</b>선물받은 책은 무료 권수에 안 들어가요(지금 코드 그대로).")}
{shot("e5", "5 · 앱 안에서 넣기 (빈 책장)", "rec", e5, "<b>「선물 받은 책 넣기」</b>누르면 파일 고르는 화면이 열려요. 앱을 선물 때문에 깐 사람이 제일 먼저 찾는 자리예요.")}
{shot("e6", "6 · 앱 안에서 넣기 (설정)", "rec", e6, "<b>책이 있는 책장에서는 설정 맨 위</b>자주 쓰는 길이 아니라 책장 화면은 그대로 둬요.")}
{shot("e7", "7 · 다듬기 (선물받은 책)", "rec", e7, "<b>사진 바꾸기·빼기 자리에 이유 한 줄</b>회색 버튼 대신 안 되는 이유를 보여 줘요. 옮기기·키우기·글·색·글자는 그대로 돼요.")}
{shot("e8", "8 · 같은 책을 또 받음", "rec", e8, "<b>먼저 있는 책을 열게</b>지금은 묻지 않고 한 권이 더 생겨요.")}
{shot("e9", "9 · 못 열 때", "rec", e9, "<b>이유 + 다음에 할 일</b>이유별 문구: 덜 받아짐 / 여행 한 권 파일이 아님 / 앱 업데이트 필요 / 저장 공간 부족 / 600MB 초과.")}
{shot("e10", "10 · 보내는 쪽 (앱 없는 사람 대비)", "rec", e10, "<b>받는 사람이 앱이 없으면 파일이 안 열려요</b>받는 쪽에서는 손쓸 수 없어서 보내는 창에서 알리고 설치 링크를 따로 한 번 더 보내요.")}
</div>"""

html = f"""<!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>R39 시안</title><style>{CSS}</style></head><body>{BODY}
<script>
if (location.search.includes("still")) document.documentElement.classList.add("still");
if (location.search.includes("rest")) document.documentElement.classList.add("rest");
const fit = () => {{ const z = Math.min(1, (innerWidth - 32) / 360); for (const s of document.querySelectorAll(".shot")) s.style.zoom = z; }};
fit(); addEventListener("resize", fit);
document.fonts.ready.then(() => Promise.all([...document.images].map(i => i.decode().catch(() => 0)))).then(() => (window.__ready = true));
</script></body></html>"""
(H / "index.html").write_text(html, encoding="utf-8")
print("ok", len(html))
