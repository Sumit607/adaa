# Middle of the first text box on screen.
import re, sys
m = re.search(r'<node [^>]*class="android.widget.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', sys.stdin.read())
if m: x = list(map(int, m.groups())); print((x[0] + x[2]) // 2, (x[1] + x[3]) // 2)
