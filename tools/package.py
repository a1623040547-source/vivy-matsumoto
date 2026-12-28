from pathlib import Path
import tempfile, subprocess, shutil, sys

for name in sys.argv[1:] or ['matsu_proof','matsu_lens','matsumoto']:
    assert name in ('matsu_proof','matsu_lens','matsumoto')
    folder='application/skills/'+name
    with tempfile.TemporaryDirectory() as tmp:
        shutil.copytree(folder,Path(tmp)/folder)
        def git(*argv):
            return subprocess.check_output(['git',*argv],cwd=tmp)
        git('init','-q')
        git('add',folder)
        Path('dist').mkdir(exist_ok=True)
        Path('dist',name+'.patch.txt').write_bytes(git('diff','--cached','--binary','--full-index','--no-color','--no-ext-diff'))
