from pathlib import Path
import json,unittest
from tools.run_metrics import summarize

root=Path(__file__).resolve().parents[1]/'evidence/live'

class LiveEvidence(unittest.TestCase):
    def test_budget(self):
        for path,total in [('usage.json',603250),('usage22.json',170401)]:
            rows=json.loads((root/path).read_text())
            self.assertEqual(summarize(rows)['measured_tokens'],total)
            with self.assertRaises(ValueError):summarize(rows+rows[:1])
            with self.assertRaises(ValueError):summarize([dict(rows[0],cached=rows[0]['prompt']+1)])

    def test_actual_decision(self):
        first,final=[json.loads((root/(key+'-report.json')).read_text()) for key in ['first','corrected']]
        self.assertEqual(final['revision'],first['revision']+1)
        # Derive the correct minimum from feasible allocations without evaluating model output.
        minimum=min(a*a+b*b+(7-a-b)**2 for a in range(3) for b in range(8-a))
        self.assertEqual(minimum,17)
        self.assertIn('9+9+1 = 17',first['report']['evidence'])
        self.assertNotEqual(minimum,9+9+1)
        self.assertIn('4+9+4 = '+str(minimum),final['report']['evidence'])
        self.assertIn('Bea=2, Cam=3, Ana=2',(root/'arithmetic.txt').read_text())

    def test_delegation_receipts(self):
        import hashlib
        records=json.loads((root/'roles.json').read_text())
        for item,receipt in zip(records,['usage.json','usage22.json']):
            rows={n['request']:n for n in json.loads((root/receipt).read_text())}
            self.assertIn('spawn_agent',rows[item['spawn']]['calls'])
            self.assertIn('wait_agent',rows[item['wait']]['calls'])
            self.assertFalse(item['waitReceipt']['timed_out'])
            self.assertEqual(item['childRequests'],list(range(item['wait']+1,item['parentResumed'])))
            for cmd in item['childCommands']:
                self.assertIn('exec_command',rows[cmd['request']]['calls'])
        for role,path in zip(records,[root.parents[1]/'tests/fixtures/first.html.txt',root/'arithmetic.txt']):
            last=role['childCommands'][-1]
            self.assertEqual(last['exit'],'0')
            self.assertEqual(last['output_sha256'],hashlib.sha256(path.read_bytes()).hexdigest())
