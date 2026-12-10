"""Print the centre "x y" of the first on-screen UI node whose content-desc or text equals argv[2]
(or starts with it, when argv[2] ends with '*'). Nodes under the status bar or the bottom bar are skipped."""
import re, sys, xml.etree.ElementTree as ET
want = sys.argv[2]
prefix = want.endswith('*')
nodes = list(ET.parse(sys.argv[1]).iter('node'))
H = max(int(re.findall(r'\d+', n.get('bounds'))[3]) for n in nodes) if nodes else 2400
for n in nodes:
    vals = [n.get('content-desc') or '', n.get('text') or '']
    if any((v.startswith(want[:-1]) if prefix else v == want) for v in vals):
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
        cy = (y1 + y2) // 2
        if x2 - x1 < 4 or y2 - y1 < 4 or cy < 200 or cy > H - 260:
            continue
        print((x1 + x2) // 2, cy)
        sys.exit(0)
sys.exit('not found: ' + want)
