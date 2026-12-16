"""Start the two other approved catalog films from native search on an isolated TV."""
import runpy
import sys
import time
import re
from pathlib import Path

helpers = runpy.run_path("tools/tv-smoke.py", run_name="stream_helpers")
adb, press, focus = (helpers[k] for k in ("adb", "press", "expect_focus"))
package = "com.cinebarmix"
query = sys.argv[1]
title, key = {"bunny": ("Большой Бак", "Q282456"), "dream": ("Мечта слонов", "Q825197")}[query]
out = Path("tv-results")
adb("shell", "am", "force-stop", package)
adb("shell", "am", "start", "-W", "-n", package+"/com.cinebarmix.ratings.MainActivity", timeout=60)
focus(query+"-home", "Главная")
press("DPAD_DOWN")
focus(query+"-nav", "Поиск")
press("DPAD_CENTER")
press("DPAD_RIGHT")
focus(query+"-search", "Поиск по названию")
adb("shell", "input", "text", query)
if "mInputShown=true" in adb("shell", "dumpsys", "input_method"):
    press("BACK")
focus(query+"-typed", "Поиск по названию")
press("DPAD_DOWN")
focus(query+"-poster", title)
press("DPAD_CENTER")
focus(query+"-details", "Смотреть")
if query == "bunny":
    press("DPAD_RIGHT")
    focus("bunny-favorite", "В избранное")
    press("DPAD_RIGHT")
    focus("bunny-options", "Источник")
    press("DPAD_CENTER")
    focus("bunny-auto", "Авто · лучшее доступное качество")
    press("DPAD_DOWN")
    focus("bunny-uhd", "2160p · ftp.fau.de")
    press("DPAD_CENTER")
    focus("bunny-ready", "Смотреть")
adb("logcat", "-c")
press("DPAD_CENTER")
try:
    if query == "bunny":
        print("BBB decoded size and TTFF", helpers["expect_frame"]())
    else:
        deadline = time.monotonic() + 70
        while time.monotonic() < deadline:
            logs = adb("logcat", "-d", "-v", "raw", "CINEBARMIX:I", "*:S")
            if "FAILED " in logs:
                raise RuntimeError(logs)
            if "FIRST_FRAME titleKey="+key+" width=1024 height=576 " in logs and re.search(
                    r"PLAYING width=1024 height=576 advancedMs=([0-9]+)", logs):
                print("Elephants Dream decoded", logs)
                break
            time.sleep(2)
        else:
            raise TimeoutError("No matching frame and progress")
finally:
    (out / (query+"-stream.log")).write_text(adb("logcat", "-d", "-v", "raw", "CINEBARMIX:I", "AndroidRuntime:E", "*:S"))
