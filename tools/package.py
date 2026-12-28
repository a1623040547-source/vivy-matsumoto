from pathlib import Path
import tempfile, subprocess, shutil

folder='application/skills/product_studio'
with tempfile.TemporaryDirectory() as tmp:
    shutil.copytree(folder,Path(tmp)/folder)
    def git(*argv):
        return subprocess.check_output(['git',*argv],cwd=tmp)
    git('init','-q')
    git('add',folder)
    Path('dist').mkdir(exist_ok=True)
    Path('dist/product_studio.patch.txt').write_bytes(git('diff','--cached','--abbrev=12','--no-color','--no-ext-diff'))
