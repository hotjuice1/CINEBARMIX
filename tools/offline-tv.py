"""Only run in a disposable TV namespace without an external route."""
import runpy
import time
from pathlib import Path
import xml.etree.ElementTree as ET

helpers = runpy.run_path("tools/tv-smoke.py", run_name="offline")
adb, press, focus = (helpers[k] for k in ("adb", "press", "expect_focus"))
out = Path("tv-results")

def move(key, step, expected):
    press(key)
    focus(step, expected)

print(adb("shell","am","start","-W","-n","com.cinebarmix/com.cinebarmix.ratings.MainActivity",timeout=60))
focus("cold", "Главная")
time.sleep(2)
move("DPAD_DOWN", "nav", "Поиск")
move("DPAD_DOWN", "catalog", "Фильмы")
press("DPAD_CENTER")
move("DPAD_RIGHT", "controls", "Фильтры")
press("DPAD_DOWN")
for _ in range(8):
    time.sleep(.45)
    press("DPAD_RIGHT")
title = "Бриллиантовая рука"
focus("right-edge", title)
def bounds(step):
    root = ET.parse(out / (step + ".xml"))
    return next(n.get("bounds") for n in root.iter("node") if n.get("content-desc")==title)
move("DPAD_CENTER", "metadata", "В избранное")
assert "Смотреть" not in (out / "metadata.xml").read_text()
move("BACK", "restored", title)
assert bounds("restored")==bounds("right-edge"), (bounds("restored"),bounds("right-edge"))
print("MVP PASS offline cold catalog, last card and exact return", bounds("restored"))
move("DPAD_UP", "up", "Фильтры")
move("DPAD_CENTER", "filters", "Любой")
for i in range(2):
    move("DPAD_DOWN", "source"+str(i), "Любой")
move("DPAD_DOWN", "sort", "Исходный")
move("DPAD_RIGHT", "year", "По году")
press("DPAD_CENTER")
press("DPAD_DOWN")
time.sleep(1)
if "mInputShown=true" in adb("shell","dumpsys","input_method"):
    press("BACK")
press("DPAD_DOWN")
time.sleep(.45)
press("DPAD_LEFT")
time.sleep(.45)
move("DPAD_LEFT", "apply", "Применить")
move("DPAD_CENTER", "applied", "Фильтры")
press("DPAD_DOWN")
for _ in range(6):
    time.sleep(.4)
    press("DPAD_LEFT")
    data = adb("exec-out","uiautomator dump /sdcard/left.xml >/dev/null && cat /sdcard/left.xml")
    if "Слёзы стали" in helpers["focused_labels"](data):
        break
focus("latest", "Слёзы стали")
print("MVP PASS offline filter order")
