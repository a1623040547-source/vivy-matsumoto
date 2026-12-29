from pathlib import Path
import tempfile, subprocess, shutil, sys

for name in sys.argv[1:] or ['matsu_proof','matsu_lens','matsumoto']:
    if name not in ('matsu_proof','matsu_lens','matsumoto'):
        raise ValueError('Unknown package')
    # Standalone patches place each package at its own top-level import path.
    parent=Path('application/skills/matsumoto')
    source=parent if name=='matsumoto' else parent/'skills'/name
    folder='application/skills/'+name
    with tempfile.TemporaryDirectory() as tmp:
        shutil.copytree(source,Path(tmp)/folder,ignore=shutil.ignore_patterns('skills'))
        def git(*argv):
            return subprocess.check_output(['git',*argv],cwd=tmp)
        git('init','-q')
        git('add',folder)
        Path('dist').mkdir(exist_ok=True)
        Path('dist',name+'.patch.txt').write_bytes(git('diff','--cached','--binary','--full-index','--no-color','--no-ext-diff'))
