"""Smoke test for the native TV debug build in a disposable emulator."""
import sys
import xml.etree.ElementTree as ET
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
    saved = adb("shell", "run-as", package, "sh", "-c", "'cat shared_prefs/playback.xml 2>/dev/null || true'")
    has_position = bool(saved.strip()) and any(
        node.get("name") == key and int(node.get("value", "0")) > 0
        for node in ET.fromstring(saved).findall("long")
    )
    if resume:
        assert has_position, "missing saved position"
    focus(key+"-details", "Продолжить" if has_position else "Смотреть")
    if phase == "poster":
        move("DPAD_RIGHT","favorite","В избранное")
        if has_position:
            move("DPAD_RIGHT","restart","С начала")
        move("DPAD_RIGHT","sources","Источник")
        move("DPAD_CENTER","auto","Авто · лучшее доступное качество")
        move("DPAD_DOWN","webm","1920×800 · VP8")
        move("DPAD_DOWN","avc","1280×534 · AVC")
        move("DPAD_CENTER","ready","Продолжить" if has_position else "Смотреть")
        size = [(1280,534)]
    adb("logcat","-c")
    press("DPAD_CENTER")
    end=time.monotonic()+65
    while time.monotonic()<end:
        logs=adb("logcat","-d","-v","raw","CINEBARMIX:I","*:S")
        attempt = logs.rsplit("START titleKey=",1)[-1]
        frame=re.search(r"FIRST_FRAME titleKey="+key+r" width=(\d+) height=(\d+)",attempt)
        if frame and "PLAYING " in attempt:
            assert "audio=true" in attempt, attempt
            assert tuple(map(int,frame.groups())) in size, logs
            if resume: assert re.search(r"START titleKey="+key+r" .*resumeMs=[1-9]",logs),logs
            print("STREAM PASS",title,frame.group(), "resume",resume)
            break
        if "FAILED " in logs and "attempt=2 reason=" in logs: break
        time.sleep(2)
    else:
        print("Timeout",key)
    if not frame or "PLAYING " not in attempt:
        print("STREAM FAIL",key,logs[-1000:])
        (out/"decoder.log").write_text(adb("logcat","-d","-t","500"))
        failed.append(key)
    move("BACK",key+"-return","Продолжить")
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
if phase=="focus":
    search()
    adb("shell","input","text","stele")
    dismiss_ime()
    assert "Слёзы стали" in text_of("dismissed") and "Большой Бак" not in text_of("dismissed")
    adb("shell","input","dpad","keyevent","KEYCODE_DPAD_DOWN")
    focus("result","Слёзы стали")
    move("DPAD_LEFT","left","Поиск")
    move("DPAD_RIGHT","restore","Слёзы стали")
    move("DPAD_UP","edit","Поиск по названию")
    adb("shell","input","text","zzzzzzzz")
    dismiss_ime()
    assert "Ничего не найдено" in text_of("dismissed")
elif phase=="metadata":
    search()
    time.sleep(1)
    capture("search")
    adb("shell","input","text","animatsiya")
    dismiss_ime()
    xml=text_of("dismissed")
    assert "Большой Бак" in xml and "Мечта слонов" in xml and "Слёзы стали" not in xml
elif phase=="details":
    info()
    move("DPAD_CENTER","opened","Смотреть")
    move("DPAD_RIGHT","favorite","В избранное")
    move("DPAD_CENTER","saved","В избранном")
    move("BACK","return","Подробнее")
    for i in range(10):
        press("DPAD_CENTER")
        time.sleep(.65)
        press("BACK")
        time.sleep(.55)
    focus("after-ten", "Подробнее")
    logs=adb("logcat","-d","-v","raw","CINEBARMIX:I","*:S")
    assert logs.splitlines().count("DETAIL_OPEN")==11,logs[-1000:]
    assert logs.splitlines().count("DETAIL_CLOSE")==11,logs[-1000:]
elif phase=="playback":
    info()
    play("Q1173161","Подробнее",[(1920,800),(1280,534)])
    assert not failed
elif phase=="poster":
    logs=adb("logcat","-d","-v","raw","CINEBARMIX:I","*:S")
    timing=re.search(r"SPLASH ms=(\d+)",logs)
    print("SPLASH", timing and timing.group())
    search()
    adb("shell","input","text","steel")
    dismiss_ime()
    move("DPAD_DOWN","poster","Слёзы стали")
    play("Q1173161","Слёзы стали",[(1920,800),(1280,534)])
    assert not failed
    assert timing and int(timing[1]) <= 1500
elif phase=="resume":
    info()
    play("Q1173161","Подробнее",[(1920,800),(1280,534)])
    assert not failed
    play("Q1173161","Подробнее",[(1920,800),(1280,534)],resume=True)
    assert not failed
    move("DPAD_CENTER","again","Продолжить")
    move("DPAD_RIGHT","favorite","В избранное")
    move("DPAD_RIGHT","from-start","С начала")
    adb("logcat","-c")
    press("DPAD_CENTER")
    deadline=time.monotonic()+50
    while time.monotonic()<deadline:
        logs=adb("logcat","-d","-v","raw","CINEBARMIX:I","*:S")
        if "PLAYING " in logs:
            assert re.search(r"START titleKey=Q1173161 .*resumeMs=0\b",logs),logs
            print("RESTART PASS")
            break
        time.sleep(1)
    else:
        raise RuntimeError("No playback after restart")
    press("BACK")
elif phase=="visual":
    time.sleep(2)
    capture("home")
    logs=adb("logcat","-d","-v","raw","CINEBARMIX:I","*:S")
    timing=re.search(r"SPLASH ms=(\d+)",logs)
    print("SPLASH", timing and timing.group())
    info()
    move("DPAD_CENTER","opened","Смотреть")
    capture("details")
    move("DPAD_RIGHT","favorite","В избранном")
    assert timing and int(timing[1]) <= 1500
else:
    raise ValueError(phase)
print("MVP PASS",phase)
