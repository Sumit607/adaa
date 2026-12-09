"""Download Unsplash candidates (free licence) and save 1080px JPEGs. Runs in GitHub Actions."""
import io, sys, time, urllib.request
from pathlib import Path
from PIL import Image

out = Path(sys.argv[2]); out.mkdir(parents=True, exist_ok=True)
log = []
for line in open(sys.argv[1], encoding="utf-8"):
    line = line.strip()
    if not line or line.startswith("#"): continue
    shot, pid, who = line.split("|")
    url = f"https://unsplash.com/photos/{pid}/download?force=true&w=1080"
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 AdaaApp/1.0"})
        with urllib.request.urlopen(req, timeout=60) as r:
            data, ctype = r.read(), r.headers.get("Content-Type", "")
        if "image" not in ctype: raise ValueError("not an image: " + ctype)
        im = Image.open(io.BytesIO(data)).convert("RGB")
        im.thumbnail((1080, 1080))
        im.save(out / f"{shot}__{pid}.jpg", quality=82, optimize=True, progressive=True)
        log.append(f"OK   {shot} {pid} {im.size}")
    except Exception as e:
        log.append(f"FAIL {shot} {pid} {e}")
    time.sleep(0.5)
(out / "fetch-log.txt").write_text("\n".join(log) + "\n", encoding="utf-8")
print("\n".join(log))
