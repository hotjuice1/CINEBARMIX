"""Start the two other approved catalog films from native search on an isolated TV."""
import runpy
import sys
import time
import re
from pathlib import Path

helpers = runpy.run_path("tools/tv-smoke.py", run_name="stream_helpers")
adb, press, focus, focus_one_of = (
    helpers[k] for k in ("adb", "press", "expect_focus", "expect_focus_one_of")
)
package = "com.cinebarmix"
query = sys.argv[1]
title, key = {
    "sintel": ("Синтел", "Q925587"),
    "bunny": ("Большой Бак", "Q282456"),
    "fhd": ("Большой Бак", "Q282456"),
    "strict": ("Большой Бак", "Q282456"),
    "dream": ("Мечта слонов", "Q825197")
}[query]
search_term = "bunny" if query in ("strict", "fhd") else query
out = Path("tv-results")
adb("shell", "am", "force-stop", package)
adb("shell", "am", "start", "-W", "-n", package+"/com.cinebarmix.ratings.MainActivity", timeout=60)
focus(query+"-home", "Главная")
if query == "strict":
    for _ in range(9):
        press("DPAD_DOWN")
    focus("strict-settings", "Настройки")
    press("DPAD_CENTER")
    press("DPAD_RIGHT")
    focus("strict-off", "Только 4K · Выкл")
    press("DPAD_CENTER")
    focus("strict-on", "Только 4K · Вкл")
    adb("shell", "am", "force-stop", package)
    adb("shell", "am", "start", "-W", "-n", package+"/com.cinebarmix.ratings.MainActivity", timeout=60)
    focus("strict-restarted", "Главная")
press("DPAD_DOWN")
focus(query+"-nav", "Поиск")
press("DPAD_CENTER")
press("DPAD_RIGHT")
focus(query+"-search", "Поиск по названию")
adb("shell", "input", "text", search_term)
if "mInputShown=true" in adb("shell", "dumpsys", "input_method"):
    press("BACK")
focus(query+"-typed", "Поиск по названию")
press("DPAD_DOWN")
focus(query+"-poster", title)
press("DPAD_CENTER")
action = focus_one_of(query+"-details", ("Смотреть", "Продолжить"))
if query == "strict":
    # The current catalog has one UHD source. Do not offer the two HD mirrors.
    assert "Источник" not in (out / "strict-details.xml").read_text()
if query in ("bunny", "fhd"):
    press("DPAD_RIGHT")
    focus(query+"-favorite", "В избранное")
    press("DPAD_RIGHT")
    if action == "Продолжить":
        focus(query+"-restart-option", "С начала")
        press("DPAD_RIGHT")
    focus(query+"-options", "Источник")
    press("DPAD_CENTER")
    focus(query+"-auto", "Авто · лучшее доступное качество")
    press("DPAD_DOWN")
    focus(query+"-uhd", "2160p · ftp.fau.de")
    if query == "fhd":
        press("DPAD_DOWN")
        focus("fhd-source", "1080p · ftp.fau.de")
    press("DPAD_CENTER")
    focus(query+"-ready", action)
    if action == "Продолжить":
        press("DPAD_RIGHT")
        focus(query+"-favorite-again", "В избранное")
        press("DPAD_RIGHT")
        focus(query+"-from-start", "С начала")
adb("logcat", "-c")
press("DPAD_CENTER")
try:
    if query == "strict":
        deadline = time.monotonic() + 20
        while time.monotonic() < deadline:
            logs = adb("logcat", "-d", "-v", "raw", "CINEBARMIX:I", "*:S")
            if "only4k=true" in logs:
                break
            time.sleep(1)
        else:
            raise TimeoutError("Strict UHD capability probe was not logged")
        if "hardwareUhd=true" in logs:
            size, ttff = helpers["expect_frame"]()
            assert size == (3840, 2160), size
            print("BBB strict decoded size and TTFF", size, ttff)
            logs = adb("logcat", "-d", "-v", "raw", "CINEBARMIX:I", "*:S")
            assert re.search(r"START titleKey=Q282456 attempt=1 height=2160\b", logs), logs
            assert not re.search(r"START titleKey=Q282456 .* height=1080\b", logs), logs
        else:
            time.sleep(2)
            logs = adb("logcat", "-d", "-v", "raw", "CINEBARMIX:I", "*:S")
            assert "START titleKey=Q282456" not in logs, logs
            xml = adb("exec-out", "rm -f /sdcard/strict-ui.xml; "
                "uiautomator dump /sdcard/strict-ui.xml >/dev/null && cat /sdcard/strict-ui.xml")
            assert "нет доступных видеоисточников" in xml, xml
            print("BBB strict correctly blocked without hardware UHD")
    elif query in ("bunny", "fhd"):
        size, ttff = helpers["expect_frame"](manual_fhd=query == "fhd")
        print("BBB decoded size and TTFF", size, ttff)
        measured, (elapsed, advanced, rendered, dropped) = helpers["check_controls"](size, manual_fhd=query == "fhd")
        print(f"REMOTE PASS pause seek resume query={query} size={measured} intervalMs={elapsed} "
              f"advancedMs={advanced} renderedDelta={rendered} droppedDelta={dropped} "
              f"renderedFps={rendered * 1000 / elapsed:.2f} realtimeRatio={advanced / elapsed:.3f}")
    else:
        deadline = time.monotonic() + 70
        while time.monotonic() < deadline:
            logs = adb("logcat", "-d", "-v", "raw", "CINEBARMIX:I", "*:S")
            attempt = logs.rsplit("START titleKey=", 1)[-1]
            if "FAILED " in attempt and query == "dream":
                raise RuntimeError(logs)
            evidence = helpers["playback_evidence"](logs, key)
            if evidence:
                size, _, _ = evidence
                expected = [(4096, 1744), (1920, 818)] if query == "sintel" else [(1024, 576)]
                assert size in expected, logs
                print(title, "decoded", logs)
                break
            time.sleep(2)
        else:
            raise TimeoutError("No matching frame and progress")
finally:
    (out / (query+"-stream.log")).write_text(adb("logcat", "-d", "-v", "raw", "CINEBARMIX:I", "AndroidRuntime:E", "*:S"))
