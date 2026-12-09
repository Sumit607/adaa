"""Fetch Shot Card photo candidates through the official Pexels API (free licence).
Runs in GitHub Actions with the repository secret PEXELS_API_KEY. Saves 1080px JPEGs and credits."""
import io, json, os, sys, time, urllib.parse, urllib.request
from pathlib import Path
from PIL import Image

key = os.environ.get("PEXELS_API_KEY", "").strip()
if not key:
    sys.exit("PEXELS_API_KEY secret is missing - add it in the repo's Settings > Secrets and variables > Actions")
out = Path(sys.argv[2]); out.mkdir(parents=True, exist_ok=True)
per_shot = int(sys.argv[3]) if len(sys.argv) > 3 else 4
credits, log = {}, []

def get(url, headers=None):
    req = urllib.request.Request(url, headers={"User-Agent": "AdaaApp/1.0", **(headers or {})})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read(), r.headers.get("Content-Type", "")

for line in open(sys.argv[1], encoding="utf-8"):
    line = line.strip()
    if not line or line.startswith("#"): continue
    shot, query = line.split("|", 1)
    try:
        q = urllib.parse.urlencode({"query": query, "per_page": per_shot, "orientation": "portrait"})
        data, _ = get("https://api.pexels.com/v1/search?" + q, {"Authorization": key})
        photos = json.loads(data).get("photos", [])
        if not photos: log.append(f"NONE {shot} '{query}'")
        for p in photos:
            img, ctype = get(p["src"]["original"] + "?auto=compress&cs=tinysrgb&w=1080")
            if "image" not in ctype: raise ValueError("not an image")
            im = Image.open(io.BytesIO(img)).convert("RGB")
            im.thumbnail((1080, 1350))
            name = f"{shot}__{p['id']}.jpg"
            im.save(out / name, quality=82, optimize=True, progressive=True)
            credits[name] = {"shot": shot, "pexels_id": p["id"], "photographer": p["photographer"],
                             "photographer_url": p["photographer_url"], "url": p["url"], "alt": p.get("alt", "")}
            log.append(f"OK   {shot} {p['id']} {im.size} {p['photographer']} | {p.get('alt','')}")
    except Exception as e:
        log.append(f"FAIL {shot} {e}")
    time.sleep(0.4)
(out / "credits.json").write_text(json.dumps(credits, indent=1, ensure_ascii=False), encoding="utf-8")
(out / "fetch-log.txt").write_text("\n".join(log) + "\n", encoding="utf-8")
print("\n".join(log))
