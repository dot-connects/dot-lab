"""Search Wikimedia Commons videos: python commons.py "query" -> title | duration | size | WxH | licence | author"""
import json, sys, urllib.parse, urllib.request
sys.stdout.reconfigure(encoding="utf-8")
UA = {"User-Agent": "seg-bench/0.1 (research script)"}
def api(**p):
    p.update(format="json")
    u = "https://commons.wikimedia.org/w/api.php?" + urllib.parse.urlencode(p)
    return json.load(urllib.request.urlopen(urllib.request.Request(u, headers=UA), timeout=30))
for q in sys.argv[1:]:
    r = api(action="query", generator="search", gsrsearch=f"{q} filetype:video", gsrnamespace=6, gsrlimit=50,
            prop="imageinfo", iiprop="size|mediatype|extmetadata|url", iiextmetadatafilter="LicenseShortName|Artist")
    print("##", q)
    for p in (r.get("query", {}).get("pages", {}) or {}).values():
        ii = p["imageinfo"][0]; md = ii.get("extmetadata", {})
        lic = md.get("LicenseShortName", {}).get("value", "?"); art = md.get("Artist", {}).get("value", "?")[:40]
        if ii.get("duration", 0) > 150 or ii["size"] > 60e6 or (ii.get("width") or 0) < 600: continue
        print(f'{p["title"][5:]} | {ii.get("duration", 0):.0f}s | {ii["size"]/1e6:.1f}MB | {ii.get("width")}x{ii.get("height")} | {lic} | {art}')
