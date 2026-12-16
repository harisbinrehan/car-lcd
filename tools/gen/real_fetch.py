# real_fetch.py <photoDir>: downloads the Real backgrounds' photos listed in real.json (Wikimedia's 1920 px copies) into
# photoDir, which real.py then reads. The photos stay outside the repo; only the graded results are in the app.
import json, os, sys, time, urllib.request
HERE = os.path.dirname(os.path.abspath(__file__))
out = os.path.expanduser(sys.argv[1]); os.makedirs(out, exist_ok=True)
UA = {"User-Agent": "CarLCD-backgrounds/1.0 (hobby launcher)"}
for p in json.load(open(os.path.join(HERE, "real.json")))["photos"]:
    for name, url in ((p["src"], p.get("get")), (p.get("night"), p.get("nget"))):
        if not name or not url or os.path.exists(os.path.join(out, name)): continue
        for t in range(6):
            try:
                data = urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=120).read(); break
            except urllib.error.HTTPError as e:
                if e.code not in (429, 503): raise
                time.sleep(4 + 5 * t)
        open(os.path.join(out, name), "wb").write(data)
        print(name, len(data) // 1024, "KB"); time.sleep(1)
