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


def expect_focus(step, label):
    deadline = time.monotonic() + 25
    while time.monotonic() < deadline:
        # Do not reuse a previous dump if UiAutomation could not reach idle.
        remote = "/sdcard/cinebar-ui.xml"
        xml = adb("exec-out", f"rm -f {remote}; uiautomator dump {remote} >/dev/null && cat {remote}")
        (RESULTS / f"{step}.xml").write_text(xml, encoding="utf-8")
        try:
            labels = focused_labels(xml)
        except ET.ParseError:
            labels = []
        print(f"{step}: focused {labels}")
        if label in labels:
            return
        time.sleep(1)
    raise RuntimeError(f"{step}: expected focus on {label!r}")


def expect_frame():
    deadline = time.monotonic() + 75
    while time.monotonic() < deadline:
        logs = adb("logcat", "-d", "-v", "raw", "CINEBARMIX:I", "*:S")
        if re.search(r"START titleKey=Q282456 attempt=1\b", logs) and re.search(
            r"FIRST_FRAME titleKey=Q282456 width=[1-9]\d* height=[1-9]\d*\b", logs
        ) and re.search(r"PLAYING width=[1-9]\d* height=[1-9]\d* advancedMs=\d+", logs):
            print(logs)
            return
        time.sleep(2)
    raise RuntimeError("No confirmed first video frame for Big Buck Bunny in 75s")


def paused_position(step, expected=None):
    deadline = time.monotonic() + 25
    remote = "/sdcard/paused.xml"
    while time.monotonic() < deadline:
        xml = adb("exec-out", f"rm -f {remote}; uiautomator dump {remote} >/dev/null && cat {remote}")
        (RESULTS / f"{step}.xml").write_text(xml, encoding="utf-8")
        try:
            root = ET.fromstring(xml)
        except ET.ParseError:
            continue
        for node in root.iter("node"):
            label = node.get("text", "")
            match = re.search(r"Пауза\s*·\s*(\d+):(\d{2})\s*/", label)
            if node.get("package") != APP or not match or "3840 × 2160" not in label:
                continue
            seconds = int(match[1]) * 60 + int(match[2])
            print(f"{step}: paused at {seconds}s, UHD")
            if expected is None or abs(seconds - expected) <= 1:
                return seconds
        time.sleep(1)
    raise RuntimeError(f"{step}: expected paused UHD panel at {expected}s")


def check_controls():
    press("DPAD_CENTER")
    initial = paused_position("paused")
    press("DPAD_RIGHT")
    forward = paused_position("forward", initial + 10)
    press("DPAD_LEFT")
    rewound = paused_position("rewind", forward - 10)
    press("DPAD_CENTER")
    time.sleep(12)
    press("DPAD_CENTER")
    final = paused_position("resumed")
    logs = adb("logcat", "-d", "-v", "raw", "CINEBARMIX:I", "*:S")
    print(logs)
    samples = re.findall(r"PAUSED width=3840 height=2160 positionMs=\d+ rendered=(\d+)", logs)
    if len(samples) < 2 or int(samples[-1]) <= int(samples[0]) or final < rewound + 3:
        raise RuntimeError("Resume did not advance UHD frames and playback time")


def main():
    RESULTS.mkdir(exist_ok=True)
    if "android.software.leanback" not in adb("shell", "pm", "list", "features"):
        raise RuntimeError("Expected an Android TV emulator")
    adb("logcat", "-c")
    print(adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk", timeout=90))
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
    expect_focus("home", "Все")
    press("DPAD_DOWN")
    expect_focus("shelf", "Каталог")
    press("DPAD_DOWN")
    expect_focus("poster", "Большой Бак")
    press("DPAD_CENTER")
    expect_focus("details", "Смотреть")
    press("DPAD_CENTER")
    expect_frame()
    check_controls()
    press("BACK")
    expect_focus("after-player", "Смотреть")
    press("BACK")
    expect_focus("after-details", "Большой Бак")
    press("DPAD_UP")
    expect_focus("return-shelf", "Каталог")
    press("DPAD_UP")
    expect_focus("return-home", "Все")


if __name__ == "__main__":
    main()
