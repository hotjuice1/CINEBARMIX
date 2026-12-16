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

adb("shell","settings","put","secure","show_ime_with_hard_keyboard","0")
print(adb("shell","am","start","-W","-n","com.cinebarmix/com.cinebarmix.ratings.MainActivity",timeout=60))
focus("cold", "Главная")
time.sleep(2)
move("DPAD_DOWN", "nav", "Поиск")
move("DPAD_DOWN", "catalog", "Фильмы")
press("DPAD_CENTER")
move("DPAD_RIGHT", "controls", "Фильтры")
press("DPAD_DOWN")
title = "Бриллиантовая рука"
for step in range(10):
    time.sleep(.8)
    data = adb("exec-out", "rm -f /sdcard/step.xml; uiautomator dump /sdcard/step.xml >/dev/null && cat /sdcard/step.xml")
    try:
        labels = helpers["focused_labels"](data)
    except ET.ParseError:
        continue
    print("position",step,labels)
    if title in labels:
        break
    if not labels: continue
    assert "Фильтры" not in labels
    press("DPAD_RIGHT")
focus("right-edge", title)
def bounds(step):
    root = ET.parse(out / (step + ".xml"))
    return next(n.get("bounds") for n in root.iter("node") if n.get("content-desc")==title)
move("DPAD_CENTER", "metadata", "В избранное")
assert "Смотреть" not in (out / "metadata.xml").read_text()
move("BACK", "restored", title)
assert bounds("restored")==bounds("right-edge"), (bounds("restored"),bounds("right-edge"))
print("MVP PASS offline cold catalog, last card and exact return", bounds("restored"))
