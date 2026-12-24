# Prints the middle of the element whose text matches, from a uiautomator dump on stdin.
import html, re, sys
t = sys.argv[1]; hit = None
for m in re.finditer(r'<node [^>]*>', sys.stdin.read()):
    n = m.group(0)
    get = lambda k: html.unescape((re.search(r' %s="([^"]*)"' % k, n) or [0, ''])[1]).strip()
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
    if b and t in (get('text'), get('content-desc'), get('hint')):
        x = list(map(int, b.groups()))
        if x[2] > x[0] and x[3] - x[1] > 25 and ((x[1] + x[3]) // 2 < 1990 or t in ('Settings', 'Payments', 'My QRs')):
            hit = ((x[0] + x[2]) // 2, (x[1] + x[3]) // 2)
            if len(sys.argv) < 3: break
if hit: print(*hit)
