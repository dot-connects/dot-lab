"""Runs index.html?check in headless Chrome and prints, per theme, where r34 is worse / better than the app CSS."""
import json, subprocess, sys, collections, pathlib
HERE = pathlib.Path(__file__).parent
url = (HERE / "index.html").as_uri() + "?check"
out = subprocess.run([sys.executable, str(HERE / "shot.py"), url, "-", "1000", "800", "--js",
    "new Promise(r=>{const t=setInterval(()=>{if(window.CHECK){clearInterval(t);r(window.CHECK)}},300)})"], capture_output=True)
d = json.loads(out.stdout.decode("utf-8"))
only = sys.argv[1] if len(sys.argv) > 1 else None
worse = collections.defaultdict(list); nb = 0
for k, v in d.items():
    nb += len(v["better"])
    if v["worse"] and (not only or k.startswith(only + "/")): worse[k.split(" ")[0]].append(k.split(" ", 1)[1] + " " + ",".join(v["worse"]))
for k, v in worse.items():
    print(k); [print("   ", x) for x in v]
base=collections.Counter()
for k,v in d.items():
    for x in v.get("before",[]):
        if " phone " in k and " lim " in k: base[k.split("/")[0]+" x"+k.split("x")[-1]+" "+x.split(":")[1].rstrip("0123456789")]+=1
print("before (phone, lim):", dict(sorted(base.items())))
print("worse cases:", sum(len(v) for v in worse.values()), "| better items:", nb)
