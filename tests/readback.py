"""Compare an installed, isolated APK's assets/source.json with host and package inputs."""
from pathlib import Path
import json,sys,zipfile,hashlib

base=json.loads(zipfile.ZipFile(sys.argv[1]).read('assets/source.json'))
got=json.loads(Path(sys.argv[2]).read_text())
refs='.skill/skills.json'
pins=json.loads(base.get(refs,'{}'))
for name in ('matsu_proof','matsu_lens','matsumoto'):
    folder=Path('application/skills')/name
    pins[name]=json.loads((folder/'skill.json').read_text())['version']
    for p in folder.rglob('*'):
        if p.is_file():
            assert str(p) not in base
            base[str(p)]=p.read_text()
    print(name,hashlib.sha256((Path('dist')/(name+'.patch.txt')).read_bytes()).hexdigest())
base.pop(refs,None)
assert json.loads(got.pop(refs))==pins
assert base==got,sorted(k for k in base.keys()|got.keys() if base.get(k)!=got.get(k))
print('PASS',len(got),'exact source entries and 1 semantically identical project pin map')
