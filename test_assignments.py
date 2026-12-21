import unittest
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch, MagicMock

import extract_assignments as sync
from parse_assignments import parse_capture


def sample():
    return {
        "last_synced": "2031-12-31T22:00:00+05:30",
        "categories": {
            name: {"status": "captured", "content": [{"text": text}]}
            for name, text in {
                "Upcoming": "Jan 1st\nPuzzle\nDue at 9:00 AM\nMath\n1 point\nEssay\nDue at 14:00",
                "Past due": "Dec 30\nQuiz\nDue at 10:30 PM\nScience\n2.5 points",
                "Completed": "December 1, 2030\nMap\nSubmitted at 10:00\nGeography\nTurned in",
            }.items()
        },
    }


class SyncTests(unittest.TestCase):
    def test_categories(self):
        result = parse_capture(sample())
        first, second = result["upcoming"]
        self.assertEqual(first["due_date"], "2032-01-01")
        self.assertEqual(first["points"], 1)
        self.assertIsNone(second["subject"])
        self.assertEqual(result["past_due"][0]["points"], 2.5)
        self.assertEqual(result["completed"][0]["date_group"], "2030-12-01")
        self.assertEqual(result["completed"][0]["status"], "turned_in")

    def test_previous_year(self):
        raw = sample()
        raw["last_synced"] = "2032-01-02T12:00:00"
        self.assertEqual(parse_capture(raw)["past_due"][0]["due_date"], "2031-12-30")

    def test_empty(self):
        raw = sample()
        for name, section in raw["categories"].items():
            section["content"][0]["text"] = f"No {name} assignments."
        self.assertEqual([parse_capture(raw)[key] for key in sync.CATEGORIES.values()], [[], [], []])

    def test_teams_empty_message(self):
        raw = sample()
        section = raw["categories"]["Past due"]
        section["content"][0]["text"] = "Past due\nNo past-due assignments right now! ✅"
        self.assertEqual(parse_capture(raw)["past_due"], [])

    def test_failed_capture_preserves_files(self):
        with TemporaryDirectory() as folder:
            a, b = Path(folder)/"raw", Path(folder)/"parsed"
            with patch.multiple(sync, INPUT=a, OUTPUT=b), patch.object(sync, "collect") as collect:
                collect.return_value = sample()
                sync.refresh()
                before = a.read_bytes(), b.read_bytes()
                for text in ("", "Loading", "Jan 1\nQuiz\nDue at invalid"):
                    collect.return_value["categories"]["Past due"]["content"][0]["text"] = text
                    with self.assertRaises(ValueError):
                        sync.refresh()
                collect.return_value["categories"]["Upcoming"]["status"] = "not_found"
                with self.assertRaises(ValueError):
                    sync.refresh()
                collect.side_effect = TimeoutError
                with self.assertRaises(TimeoutError):
                    sync.refresh()
                self.assertEqual(before, (a.read_bytes(), b.read_bytes()))

    def test_stale_frame(self):
        frame = MagicMock(parent_frame=None)
        page = MagicMock(frames=[frame])
        context = MagicMock(pages=[page])
        frame.locator.return_value.inner_text.side_effect = [
            "Today\nPuzzle\nDue at 10:00", "No past due assignments", "No past due assignments"]
        _, signature = sync.read_category(context, page, "Past due", sync.datetime.now().date(),
                                          [("Puzzle", "10:00", None)])
        self.assertEqual(signature, [])
        self.assertEqual(page.wait_for_timeout.call_count, 3)

    def test_identity_and_local_time(self):
        raw = sample()
        original = parse_capture(raw)
        self.assertEqual(original["schema_version"], 1)
        row = original["upcoming"][0]
        self.assertEqual(row["local_due_at"], "2032-01-01T09:00")
        raw["categories"]["Upcoming"]["content"][0]["text"] = "No upcoming assignments"
        raw["categories"]["Past due"]["content"][0]["text"] = "Jan 1, 2032\nPuzzle\nDue at 09:00\nMath"
        self.assertEqual(parse_capture(raw)["past_due"][0]["id"], row["id"])

    def test_duplicates(self):
        raw = sample()
        content = raw["categories"]["Upcoming"]["content"]
        content.append(content[0].copy())
        self.assertEqual(len(parse_capture(raw)["upcoming"]), 2)
        content[1]["text"] = content[1]["text"].replace("1 point", "2 points")
        with self.assertRaises(ValueError):
            parse_capture(raw)

    def test_overlap_and_release(self):
        with TemporaryDirectory() as folder:
            a, b = Path(folder)/"raw", Path(folder)/"parsed"
            with sync.sync_lock(a, b), self.assertLogs(level="ERROR"):
                with self.assertRaises(OSError), sync.sync_lock(a, b):
                    self.fail("Unexpected second writer")
            with sync.sync_lock(a, b):
                self.assertFalse(a.exists())

    def test_recovery(self):
        for failure in (PermissionError, KeyboardInterrupt):
            with self.subTest(failure=failure), TemporaryDirectory() as folder:
                a, b = Path(folder)/"raw", Path(folder)/"parsed"
                a.write_bytes(b'{"old":1}')
                b.write_bytes(b'{"old":2}')
                def write(path, data):
                    if path == b:
                        raise failure
                    sync.save_json(path, data)
                with self.assertLogs(level="WARNING"):
                    with patch("parse_assignments.save_json", side_effect=write):
                        with self.assertRaises(failure), sync.sync_lock(a, b):
                            sync.save_pair(a, b, {}, {})
                    if failure is PermissionError:
                        self.assertEqual(a.read_bytes(), b'{"old":1}')
                    with sync.sync_lock(a, b):
                        self.assertEqual(a.read_bytes(), b'{"old":1}')
                        self.assertEqual(b.read_bytes(), b'{"old":2}')
                        self.assertFalse(a.with_suffix(".rollback").exists())
