"""Smoke test only for the disposable DEC-006 catalog + UI checkout."""
import runpy
import subprocess
import time
import re
from pathlib import Path

smoke = runpy.run_path("tools/tv-smoke.py", run_name="mvp_helpers")
adb, press, focus = (smoke[x] for x in ("adb", "press", "expect_focus"))
out = Path("tv-results")
out.mkdir(exist_ok=True)
package = "com.cinebarmix"

def capture(label):
    (out / (label+".png")).write_bytes(subprocess.check_output(["adb","exec-out","screencap","-p"],timeout=20))

def move(key, step, expected):
    press(key)
    focus(step, expected)

def play(key, title, size, resume=False):
    move("DPAD_CENTER", key+"-details", "Смотреть")
    capture(key+"-details")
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
    move("BACK",key+"-return","Смотреть")
    move("BACK",key+"-card",title)

failed=[]
adb("install","-r","app/build/outputs/apk/debug/app-debug.apk",timeout=90)
print(adb("shell","am","start","-W","-n",package+"/com.cinebarmix.ratings.MainActivity",timeout=60))
focus("home","Главная")
time.sleep(3)
capture("home")
move("DPAD_RIGHT","shelf","Каталог")
move("DPAD_DOWN","poster","Большой Бак")
move("DPAD_RIGHT","tears","Слёзы стали")
play("Q1173161","Слёзы стали",[(1280,534)])
assert not failed, failed
move("DPAD_LEFT","first","Большой Бак")
move("DPAD_DOWN","continued","Слёзы стали")
time.sleep(1)
focus("scrolled","Слёзы стали")
assert "Продолжить просмотр" in (out/"scrolled.xml").read_text()
capture("continued")
print("MVP bookmark row PASS")
