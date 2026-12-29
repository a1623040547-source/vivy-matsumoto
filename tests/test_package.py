"""Verify the exact Git binary patches that Creator receives, outside the working tree."""
import json
from pathlib import Path
import struct
import subprocess
import tempfile
import unittest


class PackageTest(unittest.TestCase):
    def test_distribution(self):
        root = Path(__file__).resolve().parents[1]
        with tempfile.TemporaryDirectory() as directory:
            for name in ('matsu_proof', 'matsu_lens', 'matsumoto'):
                patch = root / 'dist' / (name + '.patch.txt')
                self.assertIn(b'GIT binary patch', patch.read_bytes())
                before = {p for p in Path(directory).rglob('*') if p.is_file()}
                subprocess.run(['git', 'apply', '--binary', str(patch)], cwd=directory, check=True)
                folder = Path('application/skills') / name
                dest = Path(directory) / folder
                manifest = json.loads((dest / 'skill.json').read_text())
                self.assertEqual(manifest['id'], name)
                expected = {
                    'matsumoto': {'inspect', 'report', 'refresh', 'recurring', 'practice', 'preference', 'recall', 'record', 'learn', 'work_refs'},
                    'matsu_lens': {'compare', 'scope'},
                    'matsu_proof': {'fingerprint_file', 'readback', 'quantity'},
                }
                self.assertCountEqual(manifest['actions'], expected[name])
                self.assertEqual(set(manifest['actionSpecs']), expected[name])
                self.assertTrue(manifest['agentGuide'].strip())
                if name == 'matsumoto':
                    self.assertCountEqual(manifest['members'], set(expected) - {name})
                    guide = json.loads((dest / manifest['resources']['workflow']).read_text())
                    self.assertTrue(guide['entries'])
                    reader = json.loads((dest / manifest['tools']['next_step']).read_text())
                    self.assertTrue(reader['tests'])
                self.assertEqual(manifest['iconSampling'], 'nearest')
                png = (dest / manifest['icon']).read_bytes()
                self.assertEqual(png, (root / 'artwork' / name / '192.png').read_bytes())
                self.assertLessEqual(len(png), 71994)
                self.assertEqual(struct.unpack('>IIBB', png[16:26]), (192, 192, 8, 6))
                source = root / 'application/skills/matsumoto'
                if name != 'matsumoto':
                    source = source / 'skills' / name
                owned = {p.relative_to(source): p.read_bytes() for p in source.rglob('*')
                         if p.is_file() and p.relative_to(source).parts[0] != 'skills'}
                actual = {p.relative_to(dest): p.read_bytes() for p in dest.rglob('*') if p.is_file()}
                self.assertEqual(actual, owned)
                added = {p for p in Path(directory).rglob('*') if p.is_file()} - before
                self.assertEqual(added, {dest / path for path in owned})
            def snapshot(base):
                return {p.relative_to(base): p.read_bytes() for p in
                        (base / 'application/skills').rglob('*') if p.is_file()}
            nested = Path('application/skills/matsumoto/skills')
            flat = {Path('application/skills') / k.relative_to(nested) if nested in k.parents else k: v
                    for k, v in snapshot(root).items()}
            self.assertEqual(snapshot(Path(directory)), flat)
