"""Headless check of the versus prototype: screenshots over time + state dump.
Run: uv run --with playwright python shots.py [pick] [seconds...]"""
import asyncio, subprocess, sys, pathlib, json
from playwright.async_api import async_playwright
HERE = pathlib.Path(__file__).parent
OUT = pathlib.Path(r"C:/Users/ehdck/AppData/Local/Temp/claude/s/268108666858/scratchpad/vs"); OUT.mkdir(parents=True, exist_ok=True)
async def main():
    pick = sys.argv[1] if len(sys.argv) > 1 else "pickA"
    times = [float(x) for x in sys.argv[2:]] or [0.8, 2, 3.5, 5, 7, 10]
    srv = subprocess.Popen([sys.executable, "-m", "http.server", "8766", "--bind", "127.0.0.1"], cwd=str(HERE.parent), stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        async with async_playwright() as p:
            b = await p.chromium.launch(channel="chrome", args=["--use-angle=swiftshader", "--enable-unsafe-swiftshader"])
            pg = await b.new_page(viewport={"width": 390, "height": 760}, device_scale_factor=1)
            pg.on("pageerror", lambda e: print("ERR", e, flush=True))
            pg.on("console", lambda m: print("LOG", m.text, flush=True) if m.type in ("error", "warning") else None)
            await pg.goto("http://127.0.0.1:8766/proto/index.html"); await pg.wait_for_timeout(2500)
            await pg.screenshot(path=str(OUT / "0-intro.png"))
            await pg.click("#" + pick)
            prev = 0
            for t in times:
                await pg.wait_for_function(f"window.__v && (__v.t >= {t} || __v.over)", timeout=120000)
                st = await pg.evaluate("({t:__v.t,over:__v.over,A:[__v.A.alive,__v.A.state,+__v.A.hpHead.toFixed(0),+__v.A.hpBody.toFixed(0),__v.A.hits,+__v.A.P('chest').position.y.toFixed(2),+__v.A.P('chest').position.x.toFixed(2)],B:[__v.B.alive,__v.B.state,+__v.B.hpHead.toFixed(0),+__v.B.hpBody.toFixed(0),__v.B.hits,+__v.B.P('chest').position.y.toFixed(2),+__v.B.P('chest').position.x.toFixed(2)],tip:+(__v.stats.tip*3.6).toFixed(0)})")
                print(json.dumps(st, ensure_ascii=False), flush=True)
                await pg.screenshot(path=str(OUT / f"t{t:05.1f}.png"))
                if st["over"]: break
            await pg.wait_for_timeout(3000); await pg.screenshot(path=str(OUT / "z-end.png"))
            await b.close()
    finally:
        srv.terminate()
asyncio.run(main())
