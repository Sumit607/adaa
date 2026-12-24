# Packs the font into the app screen so it works offline.
import base64, os, sys
from fontTools import subset
F = sys.argv[1] if len(sys.argv) > 1 else '../dl/node_modules/@fontsource/baloo-2/files'
css = ''
for w in (500, 700, 800):
    for part, text, rng in (('latin', None, ''), ('devanagari', '₹हिन्दीमराठी', 'unicode-range:U+20B9,U+900-97F;')):
        o = subset.Options(); o.flavor = 'woff2'; o.layout_features = ['*']
        f = subset.load_font(f'{F}/baloo-2-{part}-{w}-normal.woff2', o)
        if text:
            s = subset.Subsetter(o); s.populate(text=text); s.subset(f)
        subset.save_font(f, 'f.woff2', o)
        css += f"@font-face{{font-family:Baloo;font-weight:{w};{rng}src:url(data:font/woff2;base64,{base64.b64encode(open('f.woff2', 'rb').read()).decode()})}}\n"
os.remove('f.woff2'); os.makedirs('assets', exist_ok=True)
page = open('index.src.html', encoding='utf-8').read(); assert '/*FONTS*/' in page
open('assets/app.html', 'w', encoding='utf-8').write(page.replace('/*FONTS*/', css))
