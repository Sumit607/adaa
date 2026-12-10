"""Print the centre "x y" of the first UI node whose content-desc or text equals argv[2]
(or starts with it, when argv[2] ends with '*')."""
import re, sys, xml.etree.ElementTree as ET
want = sys.argv[2]
prefix = want.endswith('*')
for n in ET.parse(sys.argv[1]).iter('node'):
    vals = [n.get('content-desc') or '', n.get('text') or '']
    if any((v.startswith(want[:-1]) if prefix else v == want) for v in vals):
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
        if x2 - x1 < 4 or y2 - y1 < 4:
            continue
        print((x1 + x2) // 2, (y1 + y2) // 2)
        sys.exit(0)
sys.exit('not found: ' + want)
