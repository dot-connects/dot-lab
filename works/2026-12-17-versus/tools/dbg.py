import asyncio, subprocess, sys, pathlib, json
from playwright.async_api import async_playwright
HERE = pathlib.Path(__file__).parent
async def main():
    srv = subprocess.Popen([sys.executable, "-m", "http.server", "8766", "--bind", "127.0.0.1"], cwd=str(HERE.parent), stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        async with async_playwright() as p:
            b = await p.chromium.launch(channel="chrome", args=["--use-angle=swiftshader", "--enable-unsafe-swiftshader"])
            pg = await b.new_page(viewport={"width": 390, "height": 760})
            pg.on("pageerror", lambda e: print("ERR", e, flush=True))
            await pg.goto("http://127.0.0.1:8766/proto/index.html"); await pg.wait_for_timeout(1500)
            print(await pg.evaluate(sys.argv[1]))
            await b.close()
    finally: srv.terminate()
asyncio.run(main())
