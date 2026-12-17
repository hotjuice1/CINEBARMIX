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


class FrameStatsTest(unittest.TestCase):
    def test_android_jank_is_independent_of_sample_budget(self):
        summarize = runpy.run_path(str(Path(__file__).with_name("tv-frames.py")))["summarize"]
        stats = "Total frames rendered: 8\nJanky frames: 1 (12.50%)\nJanky frames (legacy): 3\n"
        raw = ("---PROFILEDATA---\nFlags,IntendedVsync,FrameCompleted\n"
               "0,1,20000001\n1,2,30000002\n---PROFILEDATA---\n")
        result = summarize(stats + raw)
        self.assertEqual(result["android_jank_pct"], 12.5)
        self.assertEqual((result["valid"], result["skipped"], result["over_60hz_budget"]), (1, 1, 1))
        window = "Window: com.cinebarmix/MainActivity\n" + stats + raw + "\n"
        trace = stats.replace(": 1 ", ": 2 ") + window
        self.assertEqual(summarize(trace)["android_jank_pct"], 12.5)
        self.assertNotIn("android_jank_pct", summarize(trace + window))
        for bad in ("", stats * 2, stats.replace("8", "0"), stats.replace(": 1 ", ": 9 ")):
            self.assertNotIn("android_jank_pct", summarize(bad + raw))


class TvEntryTest(unittest.TestCase):
    def setUp(self):
        helpers = runpy.run_path(str(Path(__file__).with_name("tv-smoke.py")))
        self.launch = helpers["launch_tv"]
        self.interval = helpers["interval"]
        self.adb = Mock()
        self.launch.__globals__["adb"] = self.adb
        self.component = "com.cinebarmix/com.cinebarmix.ratings.MainActivity"

    def test_launch_resolved_tv_activity(self):
        self.adb.side_effect = ["feature:android.software.leanback", self.component, "Status: ok"]
        self.assertEqual(self.launch(), self.component)
        for call in self.adb.call_args_list[1:]:
            self.assertIn("android.intent.category.LEANBACK_LAUNCHER", call.args)
        self.assertEqual(self.adb.call_args.args[-1], self.component)

    def test_reject_invalid_launcher_and_failed_start(self):
        for result in (["no TV"], ["android.software.leanback", "other/.MainActivity", ""],
                       ["android.software.leanback", self.component, "Error: failed"]):
            self.adb.side_effect = result
            with self.assertRaises(RuntimeError):
                self.launch()

    def test_remote_interval_requires_continuous_decoder_progress(self):
        start = "RESUME atMs=100 width=3840 height=2160 positionMs=2000 rendered=20 dropped=2 readyMs=40 bufferingMs=10 pausedMs=30 suppressedMs=0 otherMs=0\n"
        end = "PAUSED atMs=32100 width=3840 height=2160 positionMs=33000 rendered=820 dropped=6 readyMs=31040 bufferingMs=910 pausedMs=30 suppressedMs=100 otherMs=0"
        size = (3840, 2160)
        with patch("builtins.print") as output:
            previous = start.replace("RESUME", "PAUSED").replace("atMs=100", "atMs=70")
            self.assertEqual(self.interval(previous + start + end, size, 31), (32000, 31000, 800, 4))
        output.assert_any_call(f"STATES size={size} readyMs=31000 bufferingMs=900 pausedMs=0 "
                               "suppressedMs=100 otherMs=0 precedingPauseMs=30")
        for bad in (end.split(" readyMs")[0], end.replace("910", "911"),
                    end.replace("pausedMs=30", "pausedMs=20").replace("910", "920")):
            with self.assertRaises(RuntimeError):
                self.interval(start + bad, size, 31)
        for logs in (start + "START titleKey=Q282456\n" + end, start + end.replace("820", "20"),
                     start + end.replace("33000", "2000"), start + end.replace("3840", "1920")):
            with self.assertRaises(RuntimeError):
                self.interval(logs, size, 31)


class PlaybackTest(unittest.TestCase):
    start = "START titleKey=Q1 attempt=1 height=800 resumeMs=27\n"
    frame = "FIRST_FRAME titleKey=Q1 width=1920 height=800 codec=VP8 dropped=0 ttffMs=148\n"
    playing = "PLAYING width=1920 height=800 advancedMs=3000 dropped=0 audio=true\n"

    def setUp(self):
        self.measure = runpy.run_path(str(Path(__file__).with_name("tv-smoke.py")))["playback_evidence"]

    def test_complete_attempt(self):
        self.assertEqual(self.measure(self.start + self.frame + self.playing, "Q1"),
                         ((1920, 800), 148, 27))

    def test_manual_full_hd_on_uhd_device(self):
        expect = runpy.run_path(str(Path(__file__).with_name("tv-smoke.py")))["expect_frame"]
        logs = "hardwareUhd=true\n" + (self.start + self.frame + self.playing).replace(
            "Q1", "Q282456").replace("800", "1080").replace("resumeMs=27", "resumeMs=0")
        adb = Mock(return_value=logs)
        expect.__globals__["adb"] = adb
        self.assertEqual(expect(manual_fhd=True)[0], (1920, 1080))
        with self.assertRaises(RuntimeError):
            expect()
        for bad in (logs.replace("resumeMs=0", "resumeMs=9000"),
                    logs.replace("1080", "2160").replace("1920", "3840")):
            adb.return_value = bad
            with self.assertRaises(RuntimeError):
                expect(manual_fhd=True)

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
