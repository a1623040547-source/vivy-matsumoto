from datetime import date
import json,unittest
from tools.methods import ROOT,review,suggest,export

class Knowledge(unittest.TestCase):
    def test_history(self):
        rows=json.loads((ROOT/'methods/catalog.json').read_text())
        now=date(2026,12,28)
        expected,old=review(rows,now)
        self.assertEqual(len(expected),8)
        self.assertIn('matsu_proof/summary_only',old)
        stale=[dict(rows[0],key=f'archive{i}',review='2026-11-01') for i in range(1024)]
        active,excluded=review(stale+rows,now)
        self.assertEqual(active,expected)
        self.assertEqual(len(excluded),1025)
        collision=dict(rows[0],key='conflict',steps='Contradictory advice')
        active,excluded=review(rows+[collision],now)
        self.assertEqual(excluded['matsu_lens/entry'],'conflicting guidance')
        self.assertNotIn('matsu_lens/conflict',active)
        self.assertEqual(len(review(rows+[dict(rows[0],key='same')],now)[0]),8)
        self.assertEqual(len(review(rows+[dict(collision,negative=True)],now)[0]),8)
        self.assertFalse(review(rows,date(2028,1,1))[0])
        self.assertEqual(suggest('ambiguous',expected,{'entry':['ambiguous'],'choice':['ambiguous']}),'none')
        self.assertEqual(suggest('test',expected,{'summary_only':['test']}),'none')
    def test_current_package(self):
        export()
