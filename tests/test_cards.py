import unittest
from xml.etree import ElementTree as ET

import cards


class CardTests(unittest.TestCase):
    def test_real_rounds(self):
        for k in 'ABC':
            designs = [cards.render(cards.DEFAULT, k, n) for n in range(5)]
            self.assertEqual(len(set(designs)), 5)
            for n, svg in enumerate(designs):
                self.assertEqual(svg, cards.render(cards.DEFAULT, k, n))
                self.assertTrue(all(i['passed'] for i in cards.verify(svg, cards.DEFAULT)))

    def test_content_and_bounds(self):
        for k in 'ABC':
            for goal in [cards.DEFAULT, '阅读 · Poetry 🐦 & <book> "🌿"', '🌱'*100,
                         'W'*100, '文'*100, '👩‍🎨'*33, '？'*100, '  空 格  ',
                         'A\r\nB', '<script>alert("test")</script>']:
                with self.subTest(key=k, goal=goal[:10]):
                    svg = cards.render(goal, k, 0)
                    doc = ET.fromstring(svg)
                    self.assertEqual(doc.get('viewBox'), '0 0 720 480')
                    text = doc.findall(f'{{{cards.NS}}}text')
                    self.assertEqual(''.join(t.text for t in text if t.get('data-role') == 'goal'), goal)
                    for t in text:
                        for key in ['x', 'y', 'font-size']:
                            float(t.attrib[key])
                    checks = cards.verify(svg, goal)
                    self.assertEqual(len(checks), 3)
                    for item in checks:
                        self.assertEqual(set(item), {'name', 'passed', 'detail'})
                        self.assertIs(item['passed'], True, item)

    def test_tampering(self):
        goal = '邀请测试'
        svg = cards.render(goal, 'C', 0)
        self.assertFalse(cards.verify(svg, goal+'x')[0]['passed'])
        for x in ['-2', 'nan', '710', 'oops']:
            broken = svg.replace('data-role="goal" x="360"', f'data-role="goal" x="{x}"')
            self.assertFalse(cards.verify(broken, goal)[1]['passed'])
        for payload in ['<script/>','<image href="https://invalid.example/"/>',
                        '<g onload="test()"/>', '<path fill="url(#sample)"/>']:
            self.assertFalse(cards.verify(svg.replace('</svg>',payload+'</svg>'),goal)[2]['passed'])
        self.assertFalse(any(i['passed'] for i in cards.verify('not xml', goal)))

    def test_invalid_inputs(self):
        for args in [('', 'A', 0), ('a'*101,'B',1), ('title','D',0), ('title','C',-1)]:
            with self.assertRaises(ValueError):
                cards.render(*args)


if __name__ == '__main__':
    unittest.main()
