from pathlib import Path
import unittest
from tools.constraints import compare

class Quantities(unittest.TestCase):
    def test_real_delivery(self):
        folder=Path('evidence/team')
        r=compare((folder/'brief667.txt').read_text(),(folder/'handbook667.txt').read_text())
        self.assertEqual([row['value'] for row in r['untraced']],['4周'])
        self.assertFalse(r['not_seen'])

    def test_cross_domain(self):
        self.assertEqual(compare('08:30 5 kg','1. 08:30 ５kg\n2. 5 hours'),
                         {'untraced':[{'line':2,'value':'5hours'}],'not_seen':[]})
        self.assertEqual(compare('20% off','2.5% off')['not_seen'],['20%'])
        self.assertEqual(compare('12 people','12 seats')['untraced'][0]['value'],'12seats')
