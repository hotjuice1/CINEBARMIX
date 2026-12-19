"""Run against one freshly booted Android TV emulator with adb on PATH."""
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

APP = "com.cinebarmix"
RESULTS = Path("tv-results")


def adb(*args, timeout=20):
    result = subprocess.run(["adb", *args], stdout=subprocess.PIPE, timeout=timeout)
    if result.returncode:
        print(result.stdout.decode("utf-8", errors="replace"))
        result.check_returncode()
    return result.stdout.decode("utf-8")


def focused_labels(xml):
    # Compose buttons can expose the label on a child of the focused node.
    root = ET.fromstring(xml)
    return [
        child.get(attr)
        for node in root.iter("node")
        if node.get("package") == APP and node.get("focused") == "true"
        for child in node.iter("node")
        for attr in ("text", "content-desc") if child.get(attr)
    ]


def press(key):
    print(f"Key: {key}")
    adb("shell", "input", "keyevent", f"KEYCODE_{key}")


def read_ui(step, remote, deadline):
    # A null root during Activity/IME transitions may also make cat fail.
    # Retry only the observation, never the input event or a stale dump.
    try:
        xml = adb("exec-out", f"rm -f {remote} && uiautomator dump {remote} >/dev/null && cat {remote}",
                  timeout=min(10, max(1, deadline - time.monotonic())))
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired) as error:
        print(f"{step}: UI dump failed ({type(error).__name__})")
        xml = ""
    (RESULTS / f"{step}.xml").write_text(xml, encoding="utf-8")
    return xml


def expect_focus_one_of(step, labels):
    expected = tuple(labels)
    deadline = time.monotonic() + 25
    while time.monotonic() < deadline:
        # Do not reuse a previous dump if UiAutomation could not reach idle.
        remote = "/sdcard/cinebar-ui.xml"
        xml = read_ui(step, remote, deadline)
        try:
            actual = focused_labels(xml)
        except ET.ParseError:
            actual = []
        print(f"{step}: focused {actual}")
        if any(label in actual for label in expected):
            return next(label for label in expected if label in actual)
        time.sleep(1)
    message = f"{step}: expected focus on one of {expected!r}"
    print(f"::error file=tools/tv-smoke.py::{message}")
    raise RuntimeError(message)


def expect_focus(step, label):
    return expect_focus_one_of(step, (label,))


def playback_evidence(logs, key):
    """Match one decoder attempt, even if an earlier source played before failing."""
    _, marker, attempt = logs.rpartition("START titleKey=")
    if not marker or not attempt.startswith(key + " ") or "FAILED " in attempt:
        return None
    start = re.match(r"\S+ attempt=\d+ height=(\d+) resumeMs=(\d+)\b", attempt)
    frame = re.search(r"FIRST_FRAME titleKey=" + re.escape(key) +
                      r" width=(\d+) height=(\d+) .*?ttffMs=(\d+)\b", attempt)
    if not start or not frame:
        return None
    progress = re.search(r"PLAYING width=(\d+) height=(\d+) advancedMs=(\d+) .*?audio=true\b",
                         attempt[frame.end():])
    if not progress:
        return None
    width, height, ttff = map(int, frame.groups())
    if (width <= 0 or height <= 0 or height != int(start[1]) or
            (width, height) != tuple(map(int, progress.group(1, 2))) or int(progress[3]) < 3000):
        raise RuntimeError("Inconsistent decoder evidence: " + attempt)
    return (width, height), ttff, int(start[2])


def expect_frame(manual_fhd=False):
    deadline = time.monotonic() + 75
    while time.monotonic() < deadline:
        logs = adb("logcat", "-d", "-v", "raw", "CINEBARMIX:I", "*:S")
        evidence = playback_evidence(logs, "Q282456")
        if evidence:
            print(logs)
            size, ttff, _ = evidence
            first = re.search(r"START titleKey=Q282456 attempt=1 height=(\d+)", logs)
            if manual_fhd:
                if (not first or first[1] != "1080" or size != (1920, 1080) or
                        evidence[2] != 0 or logs.count("START titleKey=") != 1):
                    raise RuntimeError("Expected manual 1080p playback from the start")
                return size, ttff
            expected = 2160 if "hardwareUhd=true" in logs else 1080
            if not first or int(first[1]) != expected or size not in [(3840, 2160), (1920, 1080)]:
                raise RuntimeError("Unexpected decoder selection")
            return size, ttff
        time.sleep(2)
    raise RuntimeError("No confirmed first video frame for Big Buck Bunny in 75s")


def paused_position(step, size, expected=None):
    deadline = time.monotonic() + 25
    remote = "/sdcard/paused.xml"
    while time.monotonic() < deadline:
        xml = read_ui(step, remote, deadline)
        try:
            root = ET.fromstring(xml)
        except ET.ParseError:
            time.sleep(1)
            continue
        for node in root.iter("node"):
            label = node.get("text", "")
            match = re.search(r"Пауза\s*·\s*(\d+):(\d{2})\s*/", label)
            if node.get("package") != APP or not match or f"{size[0]} × {size[1]}" not in label:
                continue
            seconds = int(match[1]) * 60 + int(match[2])
            print(f"{step}: paused at {seconds}s, {size}")
            if expected is None or abs(seconds - expected) <= 1:
                return seconds
        time.sleep(1)
    raise RuntimeError(f"{step}: expected paused video panel at {expected}s")


def check_clean_pause(step):
    deadline = time.monotonic() + 25
    while time.monotonic() < deadline:
        xml = read_ui(step, "/sdcard/clean-pause.xml", deadline)
        try:
            root = ET.fromstring(xml)
        except ET.ParseError:
            continue
        labels = [node.get("text", "") for node in root.iter("node") if node.get("package") == APP]
        if (any(label.startswith("Пауза") for label in labels)
                and any(re.match(r"\d+:\d{2} / ", label) for label in labels)
                and "Пропущено кадров" not in xml):
            print(f"{step}: clean pause with timeline")
            return
        time.sleep(1)
    raise RuntimeError(f"{step}: expected pause with timeline and no diagnostics")


def check_controls(size, manual_fhd=False):
    press("DPAD_CENTER")
    check_clean_pause("default-pause")
    press("INFO")
    initial = paused_position("paused", size)
    press("INFO")
    check_clean_pause("info-closed")
    press("DPAD_DOWN")
    for _ in range(3):
        press("DPAD_RIGHT")
    press("DPAD_CENTER")
    expect_focus("volume-open", "Громкость · 100%")
    press("DPAD_LEFT")
    expect_focus("volume-down", "Громкость · 95%")
    with (RESULTS / "volume.png").open("wb") as screenshot:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=screenshot, check=True, timeout=20)
    press("DPAD_RIGHT")
    expect_focus("volume-restored", "Громкость · 100%")
    press("BACK")
    check_clean_pause("volume-closed")
    press("DPAD_DOWN")
    press("DPAD_UP")
    expect_focus("tracks-open", "Дорожки и качество")
    with (RESULTS / "tracks-open.png").open("wb") as screenshot:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=screenshot, check=True, timeout=20)
    press("BACK")
    press("INFO")
    paused_position("tracks-closed", size, initial)
    press("DPAD_DOWN")
    press("DPAD_UP")
    press("DPAD_RIGHT")
    forward = paused_position("forward", size, initial + 10)
    press("DPAD_LEFT")
    rewound = paused_position("rewind", size, forward - 10)
    # Android injects the initial press followed by one repeated key-down.
    adb("shell", "input", "keyevent", "--longpress", "KEYCODE_DPAD_RIGHT")
    held = paused_position("held-forward", size, rewound + 40)
    adb("shell", "input", "keyevent", "--longpress", "KEYCODE_DPAD_LEFT")
    rewound = paused_position("held-rewind", size, held - 40)
    for _ in range(3):
        before = player_log().count("START titleKey=")
        press("DPAD_CENTER")
        # Give the 20 s watchdog time to fire before pausing the player.
        time.sleep(32)
        logs = player_log()
        if logs.count("START titleKey=") == before:
            press("DPAD_CENTER")
            final = paused_position("resumed", size)
            logs = player_log()
            print(logs)
            return size, interval(logs, size, final - rewound)

        # A fresh decoder has fresh counters. Confirm progress, then start a new interval.
        if manual_fhd:
            raise RuntimeError("Source changed during manual 1080p measurement")
        size, _ = expect_frame()
        verify_fallback(player_log(), before)
        press("DPAD_CENTER")
        rewound = paused_position("fallback", size)
    raise RuntimeError("No stable source after recovery")


def player_log():
    return adb("logcat", "-d", "-v", "raw", "CINEBARMIX:I", "*:S")


def verify_fallback(logs, before):
    attempts = logs.split("START titleKey=")[1:]
    if not 1 <= before < len(attempts) <= 3:
        raise RuntimeError("Unexpected attempt count")
    for index in range(before, len(attempts)):
        failed = re.search(r"FAILED titleKey=Q282456 attempt=(\d+) reason=(\S+) positionMs=(\d+)",
                           attempts[index - 1])
        new = re.match(r"Q282456 attempt=(\d+) height=1080 resumeMs=(\d+)\b", attempts[index])
        if (not failed or not new or int(failed[1]) != index or int(new[1]) != index + 1
                or failed[3] != new[2] or int(new[2]) <= 0):
            raise RuntimeError("Fallback lost the bookmark or violated order")
        print(f"FALLBACK reason={failed[2]} resumeMs={new[2]} attempt={new[1]}")


def interval(logs, size, seconds):
    samples = re.findall(
        r"(PAUSED|RESUME) atMs=(\d+) width=(\d+) height=(\d+) positionMs=(\d+) rendered=(\d+) dropped=(\d+)",
        logs.rsplit("START titleKey=", 1)[-1])
    if len(samples) < 2 or [row[0] for row in samples[-2:]] != ["RESUME", "PAUSED"]:
        raise RuntimeError("Missing uninterrupted resume/pause pair")
    a, b = [list(map(int, row[1:])) for row in samples[-2:]]
    if any(tuple(row[1:3]) != size for row in (a, b)):
        raise RuntimeError("Decoder changed within measurement")
    elapsed, advanced, rendered, dropped = [b[i] - a[i] for i in (0, 3, 4, 5)]
    print(f"INTERVAL size={size} ms={elapsed} advanced={advanced} rendered={rendered} dropped={dropped}")
    if elapsed < 30000 or advanced <= 0 or rendered <= 0 or dropped < 0 or seconds < 0:
        raise RuntimeError("Playback did not advance or counters reset")
    if abs(seconds * 1000 - advanced) > 1500:
        raise RuntimeError("Panel time and decoder position disagree")
    return elapsed, advanced, rendered, dropped


def check_update():
    adb("shell", "am", "force-stop", APP)
    def bookmark():
        xml = adb("exec-out", "run-as", APP, "cat", "shared_prefs/playback.xml")
        return int(ET.fromstring(xml).find("./long[@name='Q282456']").attrib["value"])
    def version():
        return int(re.search(r"versionCode=(\d+)\b", adb("shell", "dumpsys", "package", APP))[1])
    first = version()
    before = bookmark()
    print(adb("install", "-r", "upgrade/app-debug.apk", timeout=90))
    if before <= 0 or bookmark() != before or version() != first + 1:
        raise RuntimeError("Update lost playback data or version did not advance")
    print(f"UPDATE PASS {first} -> {first + 1} bookmarkMs={before}")


def launch_tv(*, return_output=False):
    """Resolve the installed TV entry point instead of assuming an activity name."""
    if "android.software.leanback" not in adb("shell", "pm", "list", "features"):
        raise RuntimeError("Expected an Android TV emulator")
    launcher = ("-a", "android.intent.action.MAIN", "-c", "android.intent.category.LEANBACK_LAUNCHER")
    resolved = adb("shell", "cmd", "package", "resolve-activity", "--brief", "--user", "0",
                   *launcher, "-p", APP).strip()
    print("Leanback resolver:", resolved)
    component = resolved.splitlines()[-1] if resolved else ""
    if not component.startswith(APP + "/") or not component.endswith(".MainActivity"):
        print(adb("shell", "pm", "list", "packages", "--user", "0", APP))
        raise RuntimeError("No matching TV launcher activity")
    launch = adb("shell", "am", "start", "-W", "--user", "0", *launcher, "-n", component, timeout=60)
    print(launch)
    if "Status: ok" not in launch:
        raise RuntimeError("Android did not start the resolved Leanback activity")
    return launch if return_output else component


def main():
    RESULTS.mkdir(exist_ok=True)
    adb("logcat", "-c")
    print(adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk", timeout=90))
    launch = launch_tv(return_output=True)
    expect_focus("home", "Главная")
    press("DPAD_DOWN")
    expect_focus("search", "Поиск")
    press("DPAD_CENTER")
    press("DPAD_RIGHT")
    expect_focus("input", "Поиск по названию")
    adb("shell", "input", "text", "bunny")
    if "mInputShown=true" in adb("shell", "dumpsys", "input_method"):
        press("BACK")
    expect_focus("dismissed", "Поиск по названию")
    adb("shell", "input", "dpad", "keyevent", "KEYCODE_DPAD_DOWN")
    expect_focus("poster", "Большой Бак")
    press("DPAD_CENTER")
    expect_focus("details", "Смотреть")
    press("DPAD_CENTER")
    size, ttff = expect_frame()
    print("UHD_DECODE", "PASS" if size == (3840, 2160) else "UNCONFIRMED", "ttffMs", ttff)
    measured_size, (elapsed, advanced, rendered, dropped) = check_controls(size)
    press("BACK")
    expect_focus("after-player", "Продолжить")
    press("BACK")
    expect_focus("after-details", "Большой Бак")
    press("DPAD_LEFT")
    expect_focus("return-search", "Поиск")
    press("BACK")
    expect_focus("return-home", "Главная")
    cold = int(re.search(r"TotalTime:\s*(\d+)", launch)[1])
    print("UHD_PERFORMANCE", "MEASURED" if measured_size == (3840, 2160) else "UNCONFIRMED")
    print("FUNCTIONAL PASS", size, "measured", measured_size)
    if cold > 3000 or advanced < 3000:
        print("::warning::Emulator performance below startup or progress target")
    print(f"PERFORMANCE emulator progress3sMet={advanced >= 3000} coldMs={cold} targetMet={cold <= 3000} ttffMs={ttff} "
          f"intervalMs={elapsed} advancedMs={advanced} renderedDelta={rendered} droppedDelta={dropped} "
          f"realtimeRatio={advanced / elapsed:.3f} renderedFps={rendered * 1000 / elapsed:.2f}")
    check_update()


if __name__ == "__main__":
    main()
