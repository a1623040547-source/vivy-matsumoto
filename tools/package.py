from pathlib import Path
import tempfile, subprocess, shutil

folder='application/skills/matsumoto'
with tempfile.TemporaryDirectory() as tmp:
    shutil.copytree(folder,Path(tmp)/folder)
    def git(*argv):
        return subprocess.check_output(['git',*argv],cwd=tmp)
    git('init','-q')
    git('add',folder)
    Path('dist').mkdir(exist_ok=True)
    Path('dist/matsumoto.patch.txt').write_bytes(git('diff','--cached','--abbrev=12','--no-color','--no-ext-diff'))
