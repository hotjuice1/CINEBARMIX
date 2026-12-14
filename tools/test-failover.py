"""Run only on the disposable TV. Require real playback on both sides of each injected fault."""
import re
import runpy
import time
from pathlib import Path

helpers = runpy.run_path("tools/tv-smoke.py")
adb, logs = helpers["adb"], helpers["player_log"]
app = "com.cinebarmix.probe"


def validate(log, fault):
    if log.count("START titleKey=") != 2:
        raise RuntimeError("Expected exactly two source attempts")
    first, second = log.split("START titleKey=")[1:]
    injected = re.search(rf"INJECT fault={fault} positionMs=(\d+) rendered=(\d+)", first)
    failed = re.search(r"FAILED titleKey=Q282456 attempt=1 reason=(\S+) positionMs=(\d+)", first)
    if not injected or not failed or "FIRST_FRAME " not in first or "PLAYING " not in first:
        raise RuntimeError("No failure after confirmed playback")
    if int(injected[2]) <= 0 or int(failed[2]) < int(injected[1]):
        raise RuntimeError("Invalid counters or lost playback progress")
    if fault == "frames" and int(failed[2]) <= int(injected[1]):
        raise RuntimeError("Frame freeze must have advancing position")
    expected = {"frames": "FRAMES_STALLED", "network": "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED",
                "stall": "POSITION_STALLED"}
    if failed[1] != expected[fault]:
        raise RuntimeError(f"Unexpected failure for {fault}: {failed[1]}")
    helpers["verify_fallback"](log, 1)
    if "FAILED " in second or "FIRST_FRAME " not in second or "PLAYING " not in second:
        raise RuntimeError("Backup did not render and advance")
    print(f"FAULT PASS {fault} positionMs={injected[1]} resumeMs={failed[2]}")


def main():
    adb("install", "-r", "probe/probe.apk", timeout=90)
    for fault in ("stall", "frames", "network"):
        adb("shell", "am", "force-stop", app)
        adb("logcat", "-c")
        adb("shell", "am", "start", "-n", app + "/com.cinebarmix.ratings.MainActivity", "--es", "probe", fault)
        deadline = time.monotonic() + 115
        while time.monotonic() < deadline:
            log = logs()
            if log.count("START titleKey=") >= 2 and ("PLAYING " in log.rsplit("START titleKey=", 1)[1]
                                                      or log.count("FAILED titleKey=") >= 2):
                break
            time.sleep(2)
        Path(f"tv-results/{fault}.log").write_text(log)
        print(log)
        validate(log, fault)
    adb("shell", "am", "force-stop", app)


if __name__ == "__main__":
    main()
