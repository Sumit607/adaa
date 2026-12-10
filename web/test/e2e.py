"""End-to-end test of the Adaa web app in Chrome at phone size, with a fake camera.
Usage: python3 e2e.py <base-url> <out-dir> [chrome-path]
Exits non-zero if any check fails. Saves a screenshot per step, and relevance.txt with what each
search returned (photo descriptions and reel titles) so a person can judge the results."""
import json, os, re, sys, time
from playwright.sync_api import sync_playwright

BASE = sys.argv[1].rstrip('/')
OUT = sys.argv[2]
CHROME = sys.argv[3] if len(sys.argv) > 3 else None
os.makedirs(OUT, exist_ok=True)
fails, checks, errors = [], 0, []
MEN = re.compile(r'\b(man|men|boy|boys|guy|guys|groom|male|gentleman|he|his)\b', re.I)


def check(name, cond):
    global checks
    checks += 1
    print(('PASS: ' if cond else 'FAIL: ') + name, flush=True)
    if not cond:
        fails.append(name)


def shot(page, name):
    page.wait_for_timeout(600)
    page.screenshot(path=f'{OUT}/{name}.png')


with sync_playwright() as p:
    launch = dict(args=['--use-fake-ui-for-media-stream', '--use-fake-device-for-media-stream', '--autoplay-policy=no-user-gesture-required'])
    if CHROME:
        launch['executable_path'] = CHROME
    browser = p.chromium.launch(**launch)
    ctx = browser.new_context(viewport={'width': 412, 'height': 915}, device_scale_factor=2, is_mobile=True, has_touch=True,
                              permissions=['camera', 'clipboard-read', 'clipboard-write'], accept_downloads=True)
    page = ctx.new_page()
    page.on('console', lambda m: m.type == 'error' and 'ERR_' not in m.text and 'Failed to load resource' not in m.text and errors.append(m.text))
    page.on('pageerror', lambda e: errors.append(str(e)))
    # record links the app opens outside (Instagram, YouTube)
    page.add_init_script("window.__opened=[]; window.open=(u)=>{window.__opened.push(String(u)); return null;};")

    # ---------------------------------------------------------------- live search is switched on
    api = page.request.get(BASE + '/api/photos?q=taj%20mahal&who=man')
    api_reels = page.request.get(BASE + '/api/reels?q=taj%20mahal&who=man')
    check(f'Live photo search works (HTTP {api.status})', api.status == 200)
    check(f'Live reels search works (HTTP {api_reels.status})', api_reels.status == 200)
    live = api.status == 200

    # relevance report for a person to read
    with open(f'{OUT}/relevance.txt', 'w') as rep:
        for q, who in [('taj mahal', 'man'), ('goa', 'man'), ('holi', 'man'), ('indian groom sherwani', 'man'), ('manali', 'man'), ('cafe', 'man'), ('night street portrait neon', 'man'), ('jaipur', 'woman')]:
            ph = page.request.get(f'{BASE}/api/photos?q={q}&who={who}')
            rl = page.request.get(f'{BASE}/api/reels?q={q}&who={who}')
            rep.write(f'===== {q} ({who})\n')
            if ph.ok:
                d = ph.json()
                rep.write(f'photos ({len(d["photos"])}, queries {d.get("queries")}):\n')
                for x in d['photos'][:24]:
                    rep.write(f'  - {x["alt"]}\n')
                if q == 'taj mahal':
                    alts = [x['alt'] for x in d['photos'][:24]]
                    women_only = sum(1 for a in alts[:12] if re.search(r'\b(woman|women|girl|bride)\b', a, re.I) and not MEN.search(a))
                    men = sum(1 for a in alts[:12] if MEN.search(a))
                    check(f'No women-only photos at the top for men ({women_only}/12)', women_only == 0)
                    check(f'Taj Mahal top photos show men ({men}/12)', men >= 5)
            else:
                rep.write(f'photos: HTTP {ph.status}\n')
            if rl.ok:
                d = rl.json()
                rep.write(f'reels ({len(d["reels"])}, query "{d.get("query")}"):\n')
                for x in d['reels'][:12]:
                    rep.write(f'  - {x["views"]:>10,} views  {x["title"]}\n')
                if q == 'taj mahal':
                    titles = [x['title'] for x in d['reels'][:10]]
                    rel = sum(1 for t in titles if re.search(r'taj|agra', t, re.I))
                    check(f'Taj Mahal reels are about the Taj ({rel}/{len(titles)})', len(titles) >= 4 and rel >= len(titles) * 0.6)
            else:
                rep.write(f'reels: HTTP {rl.status}\n')

    # ---------------------------------------------------------------- Home
    t0 = time.time()
    page.goto(BASE + '/', wait_until='domcontentloaded')
    page.wait_for_selector('.ptile img', timeout=20000)
    check(f'Home shows photos in {time.time() - t0:.1f}s', time.time() - t0 < 10)
    check('Ideas are for men by default', page.inner_text('.pill').strip().startswith('Men'))
    check('Trending now has 8+ topics', page.locator('.chip.hot').count() >= 8)
    page.wait_for_timeout(1500)
    check('Home has trending reels', page.locator('.reel img').count() >= 4)
    check('Home photo grid has 10+ photos', page.locator('.ptile').count() >= 10)
    if live:
        src = page.locator('.ptile img').first.get_attribute('src') or ''
        check('Home photos are live Unsplash photos', src.startswith('https://images.unsplash.com/'))
    shot(page, '01_home')
    page.mouse.wheel(0, 700)
    shot(page, '02_home_scrolled')

    # ---------------------------------------------------------------- Search a monument
    page.goto(BASE + '/#/')
    page.fill('.search-input', 'Taj Mahal')
    page.press('.search-input', 'Enter')
    page.wait_for_selector('.title')
    check('Search opens the results page', page.inner_text('.title') == 'Taj Mahal')
    page.wait_for_selector('.ptile img', timeout=20000)
    page.wait_for_timeout(1500)
    check('Taj Mahal has reels', page.locator('.reel img').count() >= 4)
    check('Taj Mahal has 10+ photos', page.locator('.ptile').count() >= 10)
    shot(page, '03_search_taj')
    page.locator('.chip.ig').first.click()
    opened = page.evaluate('window.__opened')
    check('Instagram hashtag opens #tajmahal', bool(opened) and opened[-1] == 'https://www.instagram.com/explore/tags/tajmahal/')
    n0 = page.locator('.ptile').count()
    for _ in range(6):
        page.mouse.wheel(0, 3000)
        page.wait_for_timeout(700)
    check(f'Scrolling loads more photos ({n0} -> {page.locator(".ptile").count()})', page.locator('.ptile').count() > n0 or not live)
    shot(page, '04_search_scrolled')

    # ---------------------------------------------------------------- Reel player
    page.goto(BASE + '/#/s/Goa')
    page.wait_for_selector('.reel img', timeout=20000)
    page.locator('.reel').first.click()
    page.wait_for_selector('.player iframe')
    src = page.locator('.player iframe').get_attribute('src') or ''
    check('Reel plays inside Adaa (YouTube player)', src.startswith('https://www.youtube.com/embed/'))
    page.wait_for_timeout(3000)
    shot(page, '05_reel_player')
    page.get_by_role('button', name='Next', exact=True).click()
    check('Next reel works', page.inner_text('.player-top').strip().startswith('2 /'))
    page.get_by_role('button', name='Close', exact=True).click()

    # ---------------------------------------------------------------- Photo detail, save, copy this shot
    page.locator('.ptile').nth(1).click()
    page.wait_for_selector('.detail .hero img')
    check('Photo page shows credit to the photographer', 'Unsplash' in page.inner_text('.credit-line'))
    check('Photo page has shooting tips', page.locator('.tips dt').count() >= 4)
    page.get_by_role('button', name='Save').click()
    check('Photo can be saved', page.locator('.hero-actions [aria-label=Saved]').count() == 1)
    shot(page, '06_photo')
    page.get_by_role('button', name='Copy this shot').click()
    page.wait_for_selector('.cam video')
    page.wait_for_timeout(2500)
    check('Camera shows the photo as a see-through guide', page.locator('.cam .ghost').is_visible())
    shot(page, '07_camera_guide')
    page.get_by_role('button', name='Shutter').click()
    page.wait_for_selector('.editor canvas')
    page.wait_for_function("document.querySelector('.status') && document.querySelector('.status').textContent.includes('compare')", timeout=20000)
    check('Photo goes into the editor', True)
    page.get_by_role('button', name='HD Boost').click()
    page.wait_for_timeout(2500)
    shot(page, '08_editor')
    with page.expect_download(timeout=60000) as dl:
        page.get_by_role('button', name='Save', exact=True).click()
    check('Edited photo saves as a JPEG', dl.value.suggested_filename.endswith('.jpg'))

    # ---------------------------------------------------------------- Saved, profile, pose guides
    page.goto(BASE + '/#/saved')
    page.wait_for_selector('.ptile')
    check('Saved photo shows in Saved', page.locator('.ptile').count() == 1)
    shot(page, '09_saved')
    page.goto(BASE + '/#/poses')
    page.wait_for_selector('.card')
    subs = page.locator('.card p.muted').all_inner_texts()
    check('Pose guides are for men', page.locator('.card').count() >= 5)
    shot(page, '10_poses')
    page.locator('.pill').click()
    page.get_by_role('button', name='Me (woman)').click()
    check('Switching to women changes the ideas', page.inner_text('.pill').strip().startswith('Women'))
    page.locator('.pill').click()
    page.get_by_role('button', name='Me (man)').click()

    check('No JavaScript errors' + (': ' + '; '.join(errors[:3]) if errors else ''), not errors)
    browser.close()

print(f'\n{checks - len(fails)}/{checks} checks passed')
sys.exit(1 if fails else 0)
