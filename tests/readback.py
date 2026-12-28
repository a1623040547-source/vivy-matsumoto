"""Compare an installed, isolated APK's assets/source.json with host and package inputs."""
from pathlib import Path
import json,sys,zipfile,hashlib,base64

base=json.loads(zipfile.ZipFile(sys.argv[1]).read('assets/source.json'))
installed=Path(sys.argv[2])
got=json.loads(zipfile.ZipFile(installed).read('assets/source.json') if installed.suffix=='.apk' else installed.read_text())
refs='.skill/skills.json'
pins=json.loads(base.get(refs,'{}'))
names=('matsu_proof','matsu_lens','matsumoto')
count=int(sys.argv[3]) if len(sys.argv)>3 else len(names)
assert 1<=count<=len(names)
for name in names[:count]:
    folder=Path('application/skills')/name
    pins[name]=json.loads((folder/'skill.json').read_text())['version']
    for p in folder.rglob('*'):
        if p.is_file():
            assert str(p) not in base
            base[str(p)]='base64:'+base64.b64encode(p.read_bytes()).decode() if p.suffix=='.png' else p.read_text()
    print(name,hashlib.sha256((Path('dist')/(name+'.patch.txt')).read_bytes()).hexdigest())
base.pop(refs,None)
assert json.loads(got.pop(refs))==pins
assert base==got,sorted(k for k in base.keys()|got.keys() if base.get(k)!=got.get(k))
print('PASS',len(got),'exact source entries and 1 semantically identical project pin map')
