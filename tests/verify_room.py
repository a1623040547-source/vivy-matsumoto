"""Check the real APK source inventory against the Git submodule, never upload the APK."""
from pathlib import Path
import json,hashlib,sys,zipfile,base64
root=Path(__file__).resolve().parents[1]
def inspect(apk):
    with zipfile.ZipFile(apk) as z:
        return json.loads(z.read('assets/source.json'))
public,private=map(inspect,sys.argv[1:3])
assert all('matsumoto' not in k.lower() and '/matsu_' not in k for k in public)
expected={}
for name in ('matsu_proof','matsu_lens','matsumoto'):
    for p in (root/'application/skills'/name).rglob('*'):
        if not p.is_file():continue
        key=p.relative_to(root).as_posix()
        expected[key]='base64:'+base64.b64encode(p.read_bytes()).decode() if p.suffix=='.png' else p.read_text()
for p in (root/'integration/android').glob('*.kt'):
    expected['application/skills/matsumoto/native/'+p.name]=p.read_text()
manifest='application/skills/matsumoto/skill.json'
s=json.loads(expected[manifest])
s['nativeEntry']='MatsumotoRoomModule'
expected[manifest]=json.dumps(s,ensure_ascii=False,indent=2)+'\n'
for path, body in expected.items():
    if path.endswith('/skill.json'):
        entry=json.loads(body)
        entry['sourceModule']='matsumoto'
        assert json.loads(private[path])==entry,path
        expected[path]=private[path]
    else:
        assert private.get(path)==body,path
assert 'SideRoom' in private['android/app/SessionMenu.kt']
assert not any(p.startswith(('external/','tests/','evidence/','.lab/')) for p in private)
print('Public APK excludes private files. Private APK matches',len(expected),'module entries.')
if len(sys.argv)==4:
    common=json.loads(Path(sys.argv[3]).read_text())
    refs='.skill/skills.json'
    pins=json.loads(common.get(refs,'{}'))
    for n in ('matsumoto','matsu_proof','matsu_lens'):
        pins[n]=json.loads(expected['application/skills/'+n+'/skill.json'])['version']
    assert pins==json.loads(private[refs])
    assert common|expected|{refs:private[refs]}==private
    print('Project bindings checked',pins)
    print('All',len(common),'files in the unmounted host seed match.')
for p in sys.argv[1:3]:
    print(hashlib.sha256(Path(p).read_bytes()).hexdigest(),Path(p).stat().st_size)
