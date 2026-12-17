"""Host tests for TV observations. No device or network required."""
from pathlib import Path
import runpy
import subprocess
import tempfile
import unittest
from unittest.mock import Mock, patch

FOCUSED = '<node package="com.cinebarmix" focused="true"><node text="Главная"/></node>'


class FocusTest(unittest.TestCase):
    def setUp(self):
        self.focus = runpy.run_path(str(Path(__file__).with_name("tv-smoke.py")))["expect_focus"]
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.dump = Path(folder.name) / "reload.xml"
        self.adb = Mock()
        self.clock = Mock()
        self.clock.monotonic.return_value = 0
        self.clock.sleep.side_effect = self.tick
        self.focus.__globals__.update(adb=self.adb, time=self.clock, RESULTS=self.dump.parent)

    def tick(self, seconds):
        self.clock.monotonic.return_value += seconds

    def test_transient_failures_do_not_replay_keys(self):
        self.adb.side_effect = [
            subprocess.CalledProcessError(1, "adb"), subprocess.TimeoutExpired("adb", 10),
            "<node", FOCUSED.replace("com.cinebarmix", "ime"), FOCUSED,
        ]
        self.focus("reload", "Главная")
        self.assertEqual(self.dump.read_text(), FOCUSED)
        self.assertEqual(self.adb.call_count, 5)
        for call in self.adb.call_args_list:
            self.assertEqual(call.args[0], "exec-out")
            self.assertIn("rm -f", call.args[1])
            self.assertNotIn("keyevent", call.args[1])

    def test_timeout_cannot_accept_stale_focus(self):
        self.dump.write_text(FOCUSED)
        self.adb.return_value = ""
        with patch("builtins.print") as output, self.assertRaisesRegex(RuntimeError, "reload"):
            self.focus("reload", "Главная")
        self.assertEqual(self.dump.read_text(), "")
        self.assertEqual(self.clock.monotonic(), 25)
        self.assertIn("::error", output.call_args.args[0])


class PlaybackTest(unittest.TestCase):
    start = "START titleKey=Q1 attempt=1 height=800 resumeMs=27\n"
    frame = "FIRST_FRAME titleKey=Q1 width=1920 height=800 codec=VP8 dropped=0 ttffMs=148\n"
    playing = "PLAYING width=1920 height=800 advancedMs=3000 dropped=0 audio=true\n"

    def setUp(self):
        self.measure = runpy.run_path(str(Path(__file__).with_name("tv-smoke.py")))["playback_evidence"]

    def test_complete_attempt(self):
        self.assertEqual(self.measure(self.start + self.frame + self.playing, "Q1"),
                         ((1920, 800), 148, 27))

    def test_cannot_mix_attempts_or_titles(self):
        good = self.start + self.frame + self.playing
        for logs in (good + "FAILED titleKey=Q1", good + self.start + self.playing,
                     self.start + self.playing + self.frame, good.replace("Q1", "Q10"),
                     good.replace("audio=true", "audio=false"), self.frame + self.playing):
            with self.subTest(logs=logs):
                self.assertIsNone(self.measure(logs, "Q1"))

    def test_reject_short_progress_and_resolution_changes(self):
        for playing in (self.playing.replace("3000", "2999"), self.playing.replace("1920", "1280")):
            with self.assertRaises(RuntimeError):
                self.measure(self.start + self.frame + playing, "Q1")


if __name__ == "__main__":
    unittest.main()
