"""End-to-end test of the Adaa web app in Chrome at phone size, with a fake camera.
Usage: python3 e2e.py <base-url> <out-dir> [chrome-path]
Exits non-zero if any check fails. Saves a screenshot per step."""
import io, os, sys, time
from playwright.sync_api import sync_playwright

BASE = sys.argv[1].rstrip('/')
OUT = sys.argv[2]
CHROME = sys.argv[3] if len(sys.argv) > 3 else None
os.makedirs(OUT, exist_ok=True)
fails, checks, errors = [], 0, []


def check(name, cond):
    global checks
    checks += 1
    print(('PASS: ' if cond else 'FAIL: ') + name, flush=True)
    if not cond:
        fails.append(name)


def shot(page, name):
    page.screenshot(path=f'{OUT}/{name}.png')


with sync_playwright() as p:
    launch = dict(args=['--use-fake-ui-for-media-stream', '--use-fake-device-for-media-stream', '--autoplay-policy=no-user-gesture-required'])
    if CHROME:
        launch['executable_path'] = CHROME
    browser = p.chromium.launch(**launch)
    ctx = browser.new_context(viewport={'width': 412, 'height': 915}, device_scale_factor=2.6, is_mobile=True, has_touch=True,
                              permissions=['camera', 'clipboard-read', 'clipboard-write'], accept_downloads=True)
    page = ctx.new_page()
    page.on('console', lambda m: m.type == 'error' and 'images.unsplash.com' not in m.text and 'ERR_' not in m.text and errors.append(m.text))
    page.on('pageerror', lambda e: errors.append(str(e)))

    # ---------------------------------------------------------------- Discover
    t0 = time.time()
    page.goto(BASE + '/', wait_until='networkidle')
    page.wait_for_selector('.card')
    check(f'Discover ready in {time.time() - t0:.1f}s', time.time() - t0 < 10)
    check('Discover lists 47 ideas', page.inner_text('.count').startswith('47 ideas') and page.locator('.card').count() == 47)
    check('Shot Cards use real photos', page.locator('.card .thumb img').count() == 47)
    check('Inspiration banner is shown', page.locator('a.banner').is_visible())
    shot(page, '01_discover')
    page.get_by_role('button', name='Couple', exact=True).first.click()
    subs = page.locator('.card p.muted').all_inner_texts()
    check('Couple filter shows only couples', len(subs) > 0 and all(s.startswith('Couple') for s in subs[::2] if '·' in s))
    page.get_by_role('button', name='Beach', exact=True).click()
    check('Couple + Beach puts the beach walk first', page.locator('.card h3').first.inner_text().startswith('Holding hands on the shore'))
    shot(page, '02_couple_beach')

    # ---------------------------------------------------------------- Shot Card
    page.locator('.card').first.click()
    page.wait_for_selector('.hero')
    check('Shot Card shows the pose steps', page.locator('text=How to pose').is_visible() and page.locator('.step').count() == 3)
    src = page.locator('.hero > img').get_attribute('src') or ''
    check('Shot Card hero is an Unsplash photo with credit', src.startswith('https://images.unsplash.com/') and 'Unsplash' in page.inner_text('.hero .credit'))
    check('Pose outline inset is drawn', page.locator('.hero .inset canvas').count() == 1)
    page.get_by_role('button', name='♡ Save').click()
    check('Save toggles to Saved', page.get_by_role('button', name='♥ Saved').is_visible())
    shot(page, '03_shot_card')

    # ---------------------------------------------------------------- Camera
    page.get_by_role('link', name='Try this shot').click()
    page.wait_for_function("document.querySelector('.cam video') && document.querySelector('.cam video').videoWidth > 0", timeout=15000)
    check('Camera preview is live', page.evaluate("document.querySelector('.cam video').videoWidth") > 0)
    page.get_by_role('button', name='Timer').click()
    check('Timer cycles to 3s', page.get_by_role('button', name='Timer').inner_text() == 'Timer 3s')
    page.get_by_role('button', name='Timer').click(); page.get_by_role('button', name='Timer').click()
    time.sleep(1)
    shot(page, '04_camera')
    page.get_by_role('button', name='Shutter').click()
    page.wait_for_function("location.hash === '#/editor'", timeout=10000)
    page.wait_for_function("document.querySelector('.status') && document.querySelector('.status').textContent.includes('compare')", timeout=30000)
    check('Capture opens the editor with the photo', page.evaluate("document.querySelector('.stage canvas').width") > 100)
    check('Editor pre-selects the Shot Card grade', page.locator('.tile.on b').first.inner_text() == 'Sunset Glow')
    shot(page, '05_captured_in_editor')

    # ---------------------------------------------------------------- Editor with the sample photo
    page.goto(BASE + '/#/', wait_until='networkidle')
    page.goto(BASE + '/#/editor')
    page.wait_for_function("document.querySelector('.status') && document.querySelector('.status').textContent.includes('compare')", timeout=30000)
    check('Enhance suggestion for the small sample', 'HD Boost will' in page.inner_text('.panel'))
    shot(page, '06_editor_sample')

    def rendered():
        page.wait_for_timeout(150)
        page.wait_for_function("document.querySelector('.spinner').hidden", timeout=60000)

    for m in ['HD Boost', 'Night Fix', 'Natural']:
        t0 = time.time()
        page.locator(f'[aria-label="enhance {m}"]').click()
        rendered()
        print(f'   {m} preview took {time.time() - t0:.1f}s')
    shot(page, '07_natural')
    page.get_by_role('button', name='Grade', exact=True).click()
    check('Grade tab explains what it sees', 'Adaa sees:' in page.inner_text('.panel'))
    page.wait_for_timeout(800)
    page.locator('[aria-label="grade Warm Film"]').first.click()
    rendered()
    shot(page, '08_warm_film')
    page.get_by_role('button', name='Adjust', exact=True).click()
    s = page.locator('[aria-label="Exposure"]')
    s.fill('30'); s.dispatch_event('change'); rendered()
    page.get_by_role('button', name='Crop', exact=True).click()
    page.get_by_role('button', name='4:5 Portrait post').click()
    rendered()
    ratio = page.evaluate("document.querySelector('.stage canvas').width / document.querySelector('.stage canvas').height")
    check(f'4:5 crop applied ({ratio:.3f})', abs(ratio - 0.8) < 0.01)
    shot(page, '09_crop')
    with page.expect_download(timeout=60000) as dl:
        page.get_by_role('button', name='Save', exact=True).click()
    path = dl.value.path()
    from PIL import Image
    im = Image.open(path)
    check(f'Save downloads a JPEG ({im.size[0]}x{im.size[1]})', im.format == 'JPEG' and abs(im.size[0] / im.size[1] - 0.8) < 0.01 and im.size[0] >= 400)

    # ---------------------------------------------------------------- Saved tab
    page.goto(BASE + '/#/saved')
    page.wait_for_selector('.count')
    check('Saved tab shows the saved idea', page.inner_text('.count') == '1 saved idea' and 'Holding hands on the shore' in page.inner_text('.cards'))
    shot(page, '10_saved')

    # ---------------------------------------------------------------- Find inspiration
    page.goto(BASE + '/#/')
    page.locator('a.banner').click()
    page.get_by_label('place to search').fill('Hampi')
    page.get_by_role('button', name='Monument', exact=True).click()
    page.get_by_role('button', name='Couple', exact=True).click()
    page.get_by_role('button', name='Golden hour', exact=True).click()
    page.get_by_role('button', name='Find photos & reels').click()
    check('Results built for Hampi', page.locator('text=Inspiration for Hampi monument').is_visible())
    check('Hashtags shown', '#hampidiaries' in page.inner_text('.tags'))
    shot(page, '11_inspire_results')
    page.evaluate("window.__opened = null; window.open = (u) => { window.__opened = u; return null; }")
    page.get_by_label('open Photoshoot Shorts on YouTube').click()
    url = page.evaluate('window.__opened') or ''
    check('YouTube search link opens', url == 'https://www.youtube.com/results?search_query=Hampi+monument+couple+golden+hour+photoshoot+shorts')
    page.get_by_role('button', name='Copy hashtags').click()
    check('Hashtags copied', page.evaluate('navigator.clipboard.readText()').startswith('#hampi '))
    page.get_by_role('link', name='Pose ideas in Adaa for a monument').click()
    page.wait_for_selector('.card')
    check('Pose ideas open filtered to monument', 'Great at a monument' in page.locator('.card').first.inner_text())
    shot(page, '12_monument_ideas')

    check('No JavaScript errors', not errors)
    for e in errors[:10]:
        print('   JS error:', e)
    browser.close()

print(f'RESULT: {checks - len(fails)}/{checks} passed')
sys.exit(1 if fails else 0)
