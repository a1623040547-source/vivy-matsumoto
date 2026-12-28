"""Materialise only the pinned module in a disposable, non-publishing Vivy checkout."""
from pathlib import Path
import json, subprocess, shutil, sys
module=Path(__file__).resolve().parents[1]
host=module.parent.parent
def git(*args):
    return subprocess.check_output(['git','-C',str(host),*args],text=True).strip()
if sys.argv[1:]!=['--private-staging'] or module!=host/'external/matsumoto':
    sys.exit('Run only inside an isolated external/matsumoto submodule with --private-staging')
pin=git('ls-tree','HEAD','external/matsumoto').split()
if pin[:2]!=['160000','commit'] or pin[2]!=git('-C',str(module),'rev-parse','HEAD'):
    sys.exit('Unpinned submodule')
if git('status','--porcelain','--untracked-files=no') or git('-C',str(module),'status','--porcelain'):
    sys.exit('Expected clean copies')
if not (host/'android/app/SideRoom.kt').is_file(): sys.exit('Missing host interface')
dest=host/'application/skills'
refs=host/'.skill/skills.json'
pins=json.loads(refs.read_text()) if refs.exists() else {}
if not isinstance(pins,dict):sys.exit('Invalid project bindings')
for name in ('matsu_lens','matsu_proof','matsumoto'):
    if (dest/name).exists():sys.exit('Skill already installed')
    version=json.loads((module/'application/skills'/name/'skill.json').read_text())['version']
    if name in pins and pins[name]!=version:sys.exit('Respect existing denial or version pin')
    pins[name]=version
for name in ('matsu_lens','matsu_proof','matsumoto'):
    shutil.copytree(module/'application/skills'/name,dest/name)
for p in (module/'integration/android').glob('*.kt'):
    shutil.copyfile(p,dest/'matsumoto/native'/p.name)
p=dest/'matsumoto/skill.json'
data=json.loads(p.read_text())
data['nativeEntry']='MatsumotoRoomModule'
p.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n')
refs.parent.mkdir(exist_ok=True)
refs.write_text(json.dumps(pins,sort_keys=True,separators=(',',':'))+'\n')
print('Private overlay from',pin[2])
