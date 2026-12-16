"""Smoke test only for the disposable DEC-006 catalog + UI checkout."""
import sys
import runpy
import subprocess
import time
import re
from pathlib import Path

smoke = runpy.run_path("tools/tv-smoke.py", run_name="mvp_helpers")
adb, press, check_focus = (smoke[x] for x in ("adb", "press", "expect_focus"))
out = Path("tv-results")
out.mkdir(exist_ok=True)
package = "com.cinebarmix"

def capture(label):
    (out / (label+".png")).write_bytes(subprocess.check_output(["adb","exec-out","screencap","-p"],timeout=20))

def move(key, step, expected):
    press(key)
    check_focus(step, expected)


adb("shell","am","start","-W","-n",package+"/com.cinebarmix.ratings.MainActivity",timeout=60)
check_focus("home","Главная")
time.sleep(2)
logs=adb("logcat","-d","-v","raw","CINEBARMIX:I","*:S")
timing=re.search(r"SPLASH ms=(\d+)",logs)
print("SPLASH", timing and timing.group())
capture("home")
move("DPAD_DOWN","nav","Поиск")
press("DPAD_CENTER")
time.sleep(2)
capture("search")
move("BACK","return","Главная")
move("DPAD_RIGHT","hero","Смотреть")
move("DPAD_RIGHT","info","Подробнее")
move("DPAD_CENTER","opened","Смотреть")
time.sleep(1)
capture("details")
for label in ("home","search","details"):
    header=(out/(label+".png")).read_bytes()[:24]
    assert int.from_bytes(header[16:20],"big")==3840 and int.from_bytes(header[20:24],"big")==2160
assert timing and int(timing[1]) <= 1500
print("MVP PASS native viewport 3840x2160")
