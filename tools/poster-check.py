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
    focus(step, expected)

def play(key, title, size, resume=False):
    press("DPAD_CENTER")
    focus(key+"-details","Смотреть")
    adb("logcat","-c")
    press("DPAD_CENTER")
    end=time.monotonic()+65
    while time.monotonic()<end:
        logs=adb("logcat","-d","-v","raw","CINEBARMIX:I","*:S")
        frame=re.search(r"FIRST_FRAME titleKey="+key+r" width=(\d+) height=(\d+)",logs)
        if frame and "PLAYING " in logs:
            assert tuple(map(int,frame.groups())) in size, logs
            if resume: assert re.search(r"START titleKey="+key+r" .*resumeMs=[1-9]",logs),logs
            print("STREAM PASS",title,frame.group(), "resume",resume)
            break
        if "FAILED " in logs and key!="Q282456": break
        time.sleep(2)
    else:
        print("Timeout",key)
    if not frame or "PLAYING " not in logs:
        print("STREAM FAIL",key,logs[-1000:])
        (out/"decoder.log").write_text(adb("logcat","-d","-t","500"))
        failed.append(key)
    press("BACK")
    # Keep UiAutomation detached across the Activity transition on API 34.
    end=time.monotonic()+35
    while time.monotonic()<end:
        windows=adb("shell","dumpsys","window")
        if any("mCurrentFocus" in line and "MainActivity" in line for line in windows.splitlines()):
            break
        if not adb("shell","pidof",package).strip(): raise RuntimeError("App stopped")
        time.sleep(1)
    else:
        raise RuntimeError("No focus on main window")
    time.sleep(2)
    focus(key+"-return","Смотреть")
    move("BACK",key+"-card",title)

phase = sys.argv[1]
failed = []

def focus(step, label):
    check_focus(phase+"-"+step, label)

def text_of(step):
    return (out / (phase+"-"+step+".xml")).read_text()

def search():
    move("DPAD_DOWN","nav","Поиск")
    press("DPAD_CENTER")
    move("DPAD_RIGHT","input","Поиск по названию")

def dismiss_ime():
    if "mInputShown=true" in adb("shell","dumpsys","input_method"):
        press("BACK")
    focus("dismissed","Поиск по названию")
    assert "mInputShown=true" not in adb("shell","dumpsys","input_method")

def info():
    move("DPAD_RIGHT","hero","Смотреть")
    move("DPAD_RIGHT","info","Подробнее")

print("PROBE",phase)
adb("shell","am","force-stop",package)
adb("logcat","-c")
print(adb("shell","am","start","-W","-n",package+"/com.cinebarmix.ratings.MainActivity",timeout=50))
focus("home","Главная")
if phase=="poster":
    logs=adb("logcat","-d","-v","raw","CINEBARMIX:I","*:S")
    timing=re.search(r"SPLASH ms=(\d+)",logs)
    print("SPLASH", timing and timing.group())
    search()
    time.sleep(2)
    adb("shell","input","text","steel")
    dismiss_ime()
    move("DPAD_DOWN","poster","Слёзы стали")
    play("Q1173161","Слёзы стали",[(1280,534)])
    assert not failed
    assert timing and int(timing[1]) <= 1500
print("MVP PASS",phase)
