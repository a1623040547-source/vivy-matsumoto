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

    def test_new_workshop_end_to_end(self):
        text = (DATA / "workshop655.txt").read_text(encoding="utf-8")
        times = [60 * int(h) + int(m) for h, m in re.findall(r"(\d\d):(\d\d)", text)]
        self.assertEqual(text.count("- [ ] "), 5)
        self.assertEqual(times[::2], [540] + times[1:-1:2])
        self.assertEqual(times[-1], 615)
        self.assertEqual([end - start for start, end in zip(times[::2], times[1::2])],
                         [5, 25, 10, 25, 10])

    def test_new_deck(self):
        rows = (DATA / "cards655.txt").read_text(encoding="utf-8").splitlines()
        self.assertEqual([row.split(" :: ")[0] for row in rows],
                         ["actual", "asistir", "éxito", "embarazada"])
        for line, meaning in zip(rows, ["current", "attend", "success", "pregnant"]):
            self.assertIn(meaning, line.split(" :: ")[1])
