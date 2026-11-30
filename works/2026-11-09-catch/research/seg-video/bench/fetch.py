"""Download Commons originals into ../raw/ (python fetch.py "File name.webm" ...). Appends licence/author to raw/meta.jsonl."""
import json, os, re, sys, time, urllib.error, urllib.parse, urllib.request
sys.stdout.reconfigure(encoding="utf-8")
UA = {"User-Agent": "seg-bench/0.1 (research script)"}
RAW = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "raw"); os.makedirs(RAW, exist_ok=True)


def get(url, timeout=60):
    for k in range(6):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=timeout) as r: return r.read()
        except urllib.error.HTTPError as e:
            if e.code != 429: raise
            time.sleep(30 * (k + 1))
    raise RuntimeError("429 " + url)


for t in sys.argv[1:]:
    out = os.path.join(RAW, t)
    u = "https://commons.wikimedia.org/w/api.php?" + urllib.parse.urlencode(dict(action="query", titles="File:" + t, prop="imageinfo",
        iiprop="url|extmetadata", iiextmetadatafilter="LicenseShortName|Artist", format="json"))
    p = list(json.loads(get(u))["query"]["pages"].values())[0]
    ii = p["imageinfo"][0]; md = ii["extmetadata"]
    art = re.sub("<[^>]+>", "", md.get("Artist", {}).get("value", "?")).strip()
    row = {"file": t, "url": ii["descriptionurl"], "licence": md["LicenseShortName"]["value"], "author": art}
    print(json.dumps(row, ensure_ascii=False))
    with open(os.path.join(RAW, "meta.jsonl"), "a", encoding="utf-8") as f: f.write(json.dumps(row, ensure_ascii=False) + "\n")
    if not os.path.exists(out):
        data = get(ii["url"], 300)
        with open(out, "wb") as f: f.write(data)
    time.sleep(5)
