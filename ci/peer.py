# Plays the other phone, over the real relay.  peer.py code | listen CODE FILE | send CODE RUPEES PAYER [KIND]
import base64, hashlib, json, os, secrets, sys, time, urllib.request
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
ABC = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'
cmd, *a = sys.argv[1:]
new = lambda n: ''.join(secrets.choice(ABC) for _ in range(n))
if cmd == 'code':
    print(new(26)); sys.exit()
h = lambda s: hashlib.sha256(s.encode()).digest()
url = 'https://ntfy.sh/galla' + h('topic:' + a[0])[:16].hex()
box = AESGCM(h('key:' + a[0]))
if cmd == 'send':
    m = dict(i=new(12), p=round(float(a[1]) * 100), w=a[2], r='', a='AX-MAHABK-S', t=int(time.time() * 1000), k=int(a[3]) if len(a) > 3 else 0)
    iv = os.urandom(12)
    body = base64.b64encode(iv + box.encrypt(iv, json.dumps(m).encode(), None))
    assert b'MAHABK' not in body
    print('relay', urllib.request.urlopen(urllib.request.Request(url, body, method='POST'), timeout=20).status)
else:
    since = str(int(time.time()))
    while True:
        try:
            for l in urllib.request.urlopen(url + '/json?since=' + since, timeout=100):
                o = json.loads(l)
                if o['event'] != 'message': continue
                since = o['id']; b = base64.b64decode(o['message'])
                m = json.loads(box.decrypt(b[:12], b[12:], None))
                print(f"got paise={m['p']} kind={m['k']} payer={m['w']}", file=open(a[1], 'a'), flush=True)
        except Exception as e:
            print('peer', e, file=sys.stderr); time.sleep(2)
