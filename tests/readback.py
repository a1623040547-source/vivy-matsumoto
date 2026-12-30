"""Compare an installed, isolated APK's assets/source.json with host and package inputs."""
from pathlib import Path
import json,sys,zipfile,hashlib,base64

base=json.loads(zipfile.ZipFile(sys.argv[1]).read('assets/source.json'))
installed=Path(sys.argv[2])
got=json.loads(zipfile.ZipFile(installed).read('assets/source.json') if installed.suffix=='.apk' else installed.read_text())
refs='.skill/skills.json'
pins=json.loads(base.get(refs,'{}'))
names=('matsu_proof','matsu_lens','matsumoto')
if sys.argv[3:]==['--integrated']:
    assert got==base
    root=Path('application/skills/matsumoto')
    files={p.as_posix() for p in root.rglob('*') if p.is_file()}
    for src in Path("integration/android").glob("*.kt"):
        key=(root/"native"/src.name).as_posix()
        assert key not in files and got[key]==src.read_text(),key
        files.add(key)
    assert files=={k for k in got if k.startswith(root.as_posix()+'/')}
    for k in files:
        p=Path(k)
        if not p.exists():continue
        if p.name=='skill.json':
            manifest=json.loads(p.read_text())
            assert pins[manifest['id']]==manifest['version']
            manifest['sourceModule']='matsumoto'
            if p.parent==root:manifest['nativeEntry']='MatsumotoRoomModule'
            assert json.loads(got[k])==manifest,k
        elif p.suffix=='.png':
            assert got[k]=='base64:'+base64.b64encode(p.read_bytes()).decode(),k
        else:assert got[k]==p.read_text(),k
    print('PASS installed composite',len(files),'files and pins')
    sys.exit(0)
count=int(sys.argv[3]) if len(sys.argv)>3 else len(names)
assert 1<=count<=len(names)
for name in names[:count]:
    parent=Path('application/skills/matsumoto')
    folder=parent if name=='matsumoto' else parent/'skills'/name
    pins[name]=json.loads((folder/'skill.json').read_text())['version']
    for p in folder.rglob('*'):
        if p.is_file() and p.relative_to(folder).parts[0]!='skills':
            key=(Path('application/skills')/name/p.relative_to(folder)).as_posix()
            assert key not in base
            base[key]='base64:'+base64.b64encode(p.read_bytes()).decode() if p.suffix=='.png' else p.read_text()
    print(name,hashlib.sha256((Path('dist')/(name+'.patch.txt')).read_bytes()).hexdigest())
base.pop(refs,None)
assert json.loads(got.pop(refs))==pins
assert base==got,sorted(k for k in base.keys()|got.keys() if base.get(k)!=got.get(k))
print('PASS',len(got),'exact source entries and 1 semantically identical project pin map')
