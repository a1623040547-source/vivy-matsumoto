"""Independent checks on captured output. No live model or product imports."""
from pathlib import Path
import re
import unittest

DATA = Path(__file__).resolve().parents[1] / "evidence" / "dialogue"


class DeliveryEvidence(unittest.TestCase):
    def test_known_schedule_failure(self):
        text = (DATA / "workshop.txt").read_text(encoding="utf-8")
        times = [60 * int(h) + int(m) for h, m in re.findall(r"(\d\d):(\d\d)", text)]
        start, end = 9 * 60, 10 * 60 + 15
        work = (end - start - 5 - 10 - 10) // 2
        expected = []
        cursor = start
        for duration in (5, work, 10, work, 10):
            expected.extend([cursor, cursor + duration])
            cursor += duration
        self.assertEqual(cursor, end)
        self.assertEqual(len(times), len(expected))
        self.assertEqual([t - e for t, e in zip(times, expected)],
                         [0, 0, 0, 2, 2, 2, 2, 4, 4, 4])

    def test_format_note_is_not_a_word(self):
        text = (DATA / "cards.txt").read_text(encoding="utf-8")
        self.assertEqual(text.count(" :: "), 5)
        self.assertEqual(re.findall(r"^(\w+) :: .+$", text, re.M),
                         ["actual", "asistir", "éxito", "embarazada"])
