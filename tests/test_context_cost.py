import unittest
import json
import hashlib
from pathlib import Path
from tools.context_cost import report


class CostTest(unittest.TestCase):
    def test_adjacent_scope(self):
        call = dict(input=100, output=10, cached=80, tools=['project_read'],
                    schema_bytes=10, same_schema=True, same_messages_bytes=100)
        result = report([call, dict(call, tools=['project_edit']), call])
        self.assertEqual(result, dict(calls=3, tokens=330, cached=240, before_write=110,
                                     write_calls=1, schema_bytes=30, repeated_schema_bytes=20,
                                     repeated_message_bytes=200))
        self.assertIsNone(report([call])['before_write'])

    def test_incomplete(self):
        for row in [[], [{}], [dict(input=1, output=2, cached=2, tools=[])]]:
            with self.assertRaises(ValueError):
                report(row)

    def test_saved_trials(self):
        record=json.loads(Path('evidence/team/context674.json').read_text())
        for trial in record['trials']:
            self.assertEqual(hashlib.sha256(trial['saved'].encode()).hexdigest(), trial['digest'])
            self.assertEqual(report(trial['calls'])['write_calls'], 1)
            self.assertTrue(all(c['scoped'] and c['tool_count']==3 for c in trial['calls']))
        self.assertEqual([report(t['calls'])['tokens'] for t in record['trials']], [35313,42935,43994])
