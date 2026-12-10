"""Find Shot Card photos through the official Unsplash API (free licence, demo key: 50 requests/hour).
One search request per Shot Card (47 total). Writes shots.json with Unsplash's own image URLs, which the
app shows directly (Unsplash's hotlinking rule), plus small preview copies for reviewing the matches."""
import io, json, os, sys, time, urllib.parse, urllib.request
from pathlib import Path
from PIL import Image

key = os.environ.get("UNSPLASH_ACCESS_KEY", "").strip()
if not key:
    sys.exit("UNSPLASH_ACCESS_KEY secret is missing")
out = Path(sys.argv[2]); (out / "preview").mkdir(parents=True, exist_ok=True)
per_shot = int(sys.argv[3]) if len(sys.argv) > 3 else 5
api_headers = {"Authorization": f"Client-ID {key}", "Accept-Version": "v1", "User-Agent": "Adaa/1.1"}
result, log = {}, []

def get(url, headers):
    with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=60) as r:
        return r.read(), dict(r.headers)

for line in open(sys.argv[1], encoding="utf-8"):
    line = line.strip()
    if not line or line.startswith("#"): continue
    shot, query = line.split("|", 1)
    try:
        q = urllib.parse.urlencode({"query": query, "per_page": per_shot, "orientation": "portrait", "content_filter": "high"})
        data, hdr = get("https://api.unsplash.com/search/photos?" + q, api_headers)
        left = hdr.get("X-Ratelimit-Remaining", "?")
        items = []
        for p in json.loads(data).get("results", []):
            if p.get("premium") or p.get("plus"): continue
            items.append({"id": p["id"], "regular": p["urls"]["regular"], "small": p["urls"]["small"],
                          "name": p["user"]["name"], "profile": p["user"]["links"]["html"],
                          "page": p["links"]["html"], "download_location": p["links"]["download_location"],
                          "alt": p.get("alt_description") or ""})
            img, _ = get(p["urls"]["small"], {"User-Agent": "Adaa/1.1"})   # CDN, not counted
            im = Image.open(io.BytesIO(img)).convert("RGB"); im.thumbnail((400, 500))
            im.save(out / "preview" / f"{shot}__{p['id']}.jpg", quality=80)
        result[shot] = items
        log.append(f"OK   {shot} {len(items)} photos (rate left {left})")
    except Exception as e:
        log.append(f"FAIL {shot} {e}")
    time.sleep(0.3)
(out / "candidates.json").write_text(json.dumps(result, indent=1, ensure_ascii=False), encoding="utf-8")
(out / "fetch-log.txt").write_text("\n".join(log) + "\n", encoding="utf-8")
print("\n".join(log))
