"""Use synthetic repositories and a real gitlink. No network or credentials."""
import json
from pathlib import Path
import shutil, subprocess, tempfile, unittest

class StageTest(unittest.TestCase):
    def test_private_stage(self):
        src=Path(__file__).resolve().parents[1]
        with tempfile.TemporaryDirectory() as tmp:
            host=Path(tmp)/'host'
            module=Path(tmp)/'module'
            def git(root,*args):
                subprocess.run(['git','-c','user.name=Stage Test','-c','user.email=stage@example.invalid',
                                '-c','commit.gpgsign=false','-c','protocol.file.allow=always',*args],
                               cwd=root,check=True,capture_output=True)
            for root in (host,module):root.mkdir();git(root,'init','-q')
            for name in ('application/skills','integration'):
                shutil.copytree(src/name,module/name)
            git(module,'add','.')
            git(module,'commit','-qm','Fixture')
            bridge=host/'android/app/SideRoom.kt'
            bridge.parent.mkdir(parents=True)
            bridge.touch()
            git(host,'submodule','add',str(module),'external/matsumoto')
            git(host,'add','.')
            git(host,'commit','-qm','Pin')
            refs=host/'.skill/skills.json'
            refs.parent.mkdir()
            def stage():
                return subprocess.run(['python3','external/matsumoto/integration/stage.py','--private-staging'],
                                      cwd=host,text=True,capture_output=True)
            for denial in (False,'0.1.0'):
                refs.write_text(json.dumps({'matsumoto':denial}))
                self.assertIn('Respect existing denial',stage().stderr)
                self.assertEqual(json.loads(refs.read_text()),{'matsumoto':denial})
                self.assertFalse((host/'application/skills').exists())
            refs.write_text('{"other":false}')
            self.assertEqual(stage().returncode,0)
            pins=json.loads(refs.read_text())
            self.assertFalse(pins.pop('other'))
            self.assertEqual(set(pins),{'matsumoto','matsu_proof','matsu_lens'})
            for name,version in pins.items():
                manifest=json.loads((host/'application/skills'/name/'skill.json').read_text())
                self.assertEqual(manifest['version'],version)
            self.assertIn('Skill already installed',stage().stderr)
