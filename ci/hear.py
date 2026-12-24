# Writes down what was actually said in the recorded phone audio.
import glob, sys
from faster_whisper import WhisperModel
m = WhisperModel('small', compute_type='int8')
with open(sys.argv[1] + '/heard.txt', 'w') as o:
    for f in sorted(glob.glob(sys.argv[1] + '/*.opus')):
        s, _ = m.transcribe(f, language='en', vad_filter=True)
        print(f.split('/')[-1], '=>', ' | '.join(f'[{x.start:.0f}s] {x.text.strip()}' for x in s), file=o)
