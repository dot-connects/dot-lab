import json, subprocess, sys, urllib.request
cred = subprocess.run(["git", "credential", "fill"], input="protocol=https\nhost=github.com\n\n", capture_output=True, text=True, timeout=30).stdout
tok = dict(l.split("=", 1) for l in cred.splitlines() if "=" in l).get("password")
method, path = sys.argv[1], sys.argv[2]
body = json.dumps(json.loads(sys.argv[3])).encode() if len(sys.argv) > 3 else None
req = urllib.request.Request("https://api.github.com" + path, data=body, method=method, headers={"Authorization": "token " + tok, "Accept": "application/vnd.github+json", "User-Agent": "dot-lab"})
try:
    r = urllib.request.urlopen(req, timeout=30); print(r.status); t = r.read().decode(); print(t[:600])
except urllib.error.HTTPError as e:
    print(e.code, e.read().decode()[:600])
