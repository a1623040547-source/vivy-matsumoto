"""Create an isolated, provider-free context comparison. Only the catalog changes."""
from pathlib import Path
from hashlib import sha256
import json, sys
out = Path(sys.argv[1])
src = Path('integration/android/MatsuIndex.kt').read_text()
rows = [
    ('lake', 'Lake: return reusable crates by noon on the next business day. No deposit.', 20905),
    ('lakeOld', 'Lake: return reusable crates by 5pm on the same day. Deposit 10.', 20700),
    ('hill', 'Hill: return reusable crates within 48 hours. Deposit 20.', 20905),
    ('art', 'Illustrators use a charcoal line on crate icons.', 20905),
]
entries = []
for key, text, expiry in rows:
    words = 'illustrator|icons' if key=='art' else 'return|crate|deposit'
    topic = 'illustrator line icons' if key=='art' else key+' reusable crates containers return bring back deposit fee deadline'
    entries.append(f'Entry("{key}","@{key}:","{words}","{topic}","{sha256(text.encode()).hexdigest()}",{expiry}L),')
    (out/key).write_text(json.dumps(dict(entries=[dict(title=f'@{key}: rule', text=text)])))
anchor='private val entries=listOf('
assert src.count(anchor)==1
(out/'MatsuIndex.kt').write_text(src.replace(anchor,anchor+'\n'+'\n'.join(entries)))
