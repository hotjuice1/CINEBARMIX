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
            press("DPAD_UP")
            time.sleep(1)
            capture("player")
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
adb("logcat","-c")
adb("shell","cmd","connectivity","airplane-mode","enable")
adb("shell","svc","wifi","disable")
def ethernet(enabled):
    help_text=subprocess.run(["adb","shell","cmd","ethernet","help"],capture_output=True,timeout=10).stdout
    if b"set-ethernet-enabled" in help_text:
        adb("shell","cmd","ethernet","set-ethernet-enabled",str(enabled).lower())

ethernet(False)
time.sleep(2)
network=adb("shell","dumpsys","connectivity")
(out/"network.txt").write_text("\n".join(line for line in network.splitlines() if "Active default network" in line))
print("VISUAL", (out/"network.txt").read_text())
print(adb("shell","am","start","-W","-n",package+"/com.cinebarmix.ratings.MainActivity",timeout=60))
focus("home","Главная")
time.sleep(3)
capture("home")
logs=adb("logcat","-d","-v","raw","CINEBARMIX:I","*:S")
timing=re.search(r"SPLASH ms=(\d+)",logs)
print("SPLASH", timing and timing.group())
move("DPAD_RIGHT","hero","Смотреть")
move("DPAD_RIGHT","info","Подробнее")
move("DPAD_CENTER","details","Смотреть")
capture("details")
move("DPAD_RIGHT","favorite","В избранное")
move("DPAD_CENTER","saved","В избранном")
move("BACK","return","Подробнее")
press("DPAD_LEFT")
move("DPAD_DOWN","filters","Фильтры")
move("DPAD_CENTER","minimum","Любой")
capture("filters")
move("DPAD_RIGHT","threshold","6.0+")
press("DPAD_CENTER")
time.sleep(.4)
capture("selected")
move("BACK","closed","Фильтры")
move("DPAD_LEFT","menu","Главная")
move("DPAD_DOWN","find","Поиск")
press("DPAD_CENTER")
move("DPAD_RIGHT","field","Поиск по названию")
capture("search")
adb("shell","input","text","stele")
time.sleep(1)
capture("typo")
if "mInputShown=true" in adb("shell","dumpsys","input_method"): press("BACK")
move("DPAD_DOWN","result","Слёзы стали")
assert "Большой Бак" not in (out/"result.xml").read_text()
print("VISUAL controls PASS")
ethernet(True)
adb("shell","cmd","connectivity","airplane-mode","disable")
adb("shell","svc","wifi","enable")
time.sleep(5)
play("Q1173161","Слёзы стали",[(1280,534)])
assert not failed
assert timing and int(timing[1]) <= 1500
print("MVP TV PASS")
