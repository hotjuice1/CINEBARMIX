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
move("DPAD_CENTER", "filters", "Любой")
for i in range(2):
    move("DPAD_DOWN", "source"+str(i), "Любой")
move("DPAD_DOWN", "sort", "Исходный")
move("DPAD_RIGHT", "year", "По году")
press("DPAD_CENTER")

def current(step):
    time.sleep(.6)
    data = adb("exec-out", "rm -f /sdcard/step.xml; uiautomator dump /sdcard/step.xml >/dev/null && cat /sdcard/step.xml")
    (out / (step+".xml")).write_text(data)
    labels = helpers["focused_labels"](data)
    print(step,labels)
    return labels

press("DPAD_DOWN")
current("period")
# Hardware D-pad path. Do not send BACK to the dialog based on stale IME state.
press("DPAD_DOWN")
for step in range(3):
    labels=current("footer"+str(step))
    if "Применить" in labels:
        break
    assert "Сбросить" in labels or "Отмена" in labels,labels
    press("DPAD_LEFT")
else:
    raise RuntimeError("Cannot reach Apply")
move("DPAD_CENTER", "applied", "Фильтры")
root = ET.parse(out / "applied.xml")
cards = [n for n in root.iter("node") if n.get("content-desc") in {
    "Большой Бак","Слёзы стали","Мечта слонов","Начало","Тёмный рыцарь"}]
visible = [(n.get("content-desc"),n.get("bounds")) for n in cards if n.get("bounds") != "[0,0][0,0]"]
print("Displayed order",visible)
assert [title for title,_ in visible[:2]] == ["Слёзы стали","Начало"]
print("MVP PASS offline year sort")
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
