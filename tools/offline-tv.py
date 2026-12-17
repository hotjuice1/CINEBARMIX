"""Only run in a disposable TV namespace without an external route."""
import argparse
import runpy
import time
from pathlib import Path
import xml.etree.ElementTree as ET

parser = argparse.ArgumentParser()
parser.add_argument("--upgrade", type=Path)
upgrade = parser.parse_args().upgrade

helpers = runpy.run_path("tools/tv-smoke.py", run_name="offline")
adb, press, focus = (helpers[k] for k in ("adb", "press", "expect_focus"))
out = Path("tv-results")

def move(key, step, expected):
    press(key)
    focus(step, expected)

adb("shell","settings","put","secure","show_ime_with_hard_keyboard","0")
helpers["launch_tv"]()
focus("cold", "Главная")
time.sleep(2)
move("DPAD_DOWN", "nav", "Поиск")
move("DPAD_DOWN", "catalog", "Фильмы")
press("DPAD_CENTER")
move("DPAD_RIGHT", "controls", "Фильтры")
if upgrade:
    move("DPAD_CENTER", "filters", "Любой")
    for i in range(2):
        move("DPAD_DOWN", "source"+str(i), "Любой")
    move("DPAD_DOWN", "sort", "Исходный")
    move("DPAD_RIGHT", "year", "По году")
    press("DPAD_CENTER")
    
    # UiAutomation can return a null root while the input method is changing.
    # Wait for the focused node without replaying the key or reusing an old dump.
    move("DPAD_DOWN", "period", "Год от")
    move("DPAD_DOWN", "footer", "Применить")
    move("DPAD_CENTER", "applied", "Фильтры")
else:
    move("DPAD_CENTER", "genres", "Все жанры")
    move("DPAD_UP", "more", "Расширенный фильтр  ›")
    move("DPAD_CENTER", "advanced", "‹  Расширенный фильтр")
    for i, label in enumerate(["Жанр", "Тип контента", "Источник", "Год от", "Год до", "Рейтинг от", "Сортировка"]):
        move("DPAD_DOWN", "field-" + str(i), label)
    move("DPAD_CENTER", "orders", "По умолчанию")
    move("DPAD_DOWN", "popular", "Популярные")
    move("DPAD_DOWN", "newest", "Сначала новые")
    move("DPAD_CENTER", "draft", "Сортировка")
    move("DPAD_DOWN", "reset-option", "Сбросить всё")
    move("DPAD_DOWN", "footer", "Применить")
    move("DPAD_CENTER", "applied", "Фильтры · 1")
root = ET.parse(out / "applied.xml")
cards = [n for n in root.iter("node") if n.get("content-desc") in {
    "Большой Бак","Слёзы стали","Мечта слонов","Начало","Тёмный рыцарь","Синтел"}]
visible = [(n.get("content-desc"),n.get("bounds")) for n in cards if n.get("bounds") != "[0,0][0,0]"]
print("Displayed order",visible)
assert [title for title,_ in visible[:3]] == ["Слёзы стали","Синтел","Начало"]
print("MVP PASS offline year sort")
move("DPAD_DOWN", "first-card", "Слёзы стали")
for index, expected in enumerate([
    "Синтел", "Начало", "Большой Бак", "Тёмный рыцарь", "Мечта слонов",
    "Побег из Шоушенка", "Иван Васильевич меняет профессию", "Бриллиантовая рука"
]):
    move("DPAD_RIGHT", "card-" + str(index), expected)
title = "Бриллиантовая рука"
# Hold at the boundary, then ensure the opposite direction remains functional.
move("DPAD_RIGHT", "right-edge", title)
move("DPAD_LEFT", "previous-card", "Иван Васильевич меняет профессию")
move("DPAD_RIGHT", "last-again", title)
def bounds(step):
    root = ET.parse(out / (step + ".xml"))
    return next(n.get("bounds") for n in root.iter("node") if n.get("content-desc")==title)
move("DPAD_CENTER", "metadata", "В избранное")
assert "Смотреть" not in (out / "metadata.xml").read_text()
move("DPAD_CENTER", "metadata-favorite", "В избранном")
if not upgrade:
    move("DPAD_DOWN", "later", "Посмотреть позже")
    move("DPAD_CENTER", "saved-later", "Убрать из «Позже»")
    move("DPAD_RIGHT", "similar", "Похожие фильмы")
    move("DPAD_CENTER", "similar-list", "Иван Васильевич меняет профессию · 1973")
    move("BACK", "similar-close", "Похожие фильмы")
move("BACK", "restored", title)
assert bounds("restored")==bounds("last-again"), (bounds("restored"),bounds("last-again"))
print("MVP PASS offline cold catalog, last card and exact return", bounds("restored"))

# The first poster is no longer composed after scrolling to the far edge.
move("DPAD_UP", "controls-from-end", "Фильтры" if upgrade else "Фильтры · 1")
move("DPAD_DOWN", "first-from-end", "Слёзы стали")
move("BACK", "home-again", "Главная")
def restart_into_favorites(prefix):
    adb("shell", "am", "force-stop", "com.cinebarmix")
    adb("shell", "am", "start", "-W", "-n", "com.cinebarmix/com.cinebarmix.ratings.MainActivity", timeout=60)
    focus(prefix + "-restart", "Главная")
    for _ in range(5):
        press("DPAD_DOWN")
    focus(prefix, "Избранное")
    press("DPAD_CENTER")
    move("DPAD_RIGHT", prefix + "-controls", "Фильтры")

def installed_version():
    dump = adb("shell", "dumpsys", "package", "com.cinebarmix")
    return int(dump.split("versionCode=", 1)[1].split()[0])

if upgrade:
    before = installed_version()
    adb("shell", "am", "force-stop", "com.cinebarmix")
    adb("install", "-r", "--no-streaming", str(upgrade), timeout=90)
    after = installed_version()
    assert after > before, (before, after)
    print("APK upgrade", before, "->", after)

restart_into_favorites("favorites")
move("DPAD_DOWN", "favorite-card", title)
print("MVP PASS favorite persisted across process restart", title)
move("MENU", "favorite-empty", "Фильтры")
empty = (out / "favorite-empty.xml").read_text()
assert "Пока здесь ничего нет." in empty and title not in empty, "Favorite was not removed"
move("DPAD_LEFT", "favorite-rail", "Избранное")
move("BACK", "home-after-favorite", "Главная")
print("MVP PASS focused favorite removal restores the empty shelf")

restart_into_favorites("removed")
reopened = (out / "removed-controls.xml").read_text()
assert "Пока здесь ничего нет." in reopened and title not in reopened, "Favorite returned after restart"
move("DPAD_LEFT", "removed-rail", "Избранное")
move("BACK", "home-after-removal-restart", "Главная")
print("MVP PASS favorite stays removed after restart")

if upgrade:
    (out / "upgrade.txt").write_text(f"PASS {before} -> {after}: {title} retained then removed after restart\n")
    raise SystemExit(0)

# Measure only rail navigation. No UIAutomator dump between key presses.
adb("shell", "dumpsys", "gfxinfo", "com.cinebarmix", "reset")
for _ in range(9):
    press("DPAD_DOWN")
    time.sleep(.16)
time.sleep(.4)
raw = adb("shell", "dumpsys", "gfxinfo", "com.cinebarmix", "framestats")
(out / "rail-frames.txt").write_text(raw)
summary = runpy.run_path("tools/tv-frames.py")["summarize"](raw)
print("EMULATOR rail frame durations", summary)
focus("settings", "Настройки")
press("DPAD_CENTER")
move("DPAD_RIGHT", "uhd-off", "Только 4K · Выкл")
move("DPAD_CENTER", "uhd-on", "Только 4K · Вкл")
move("DPAD_DOWN", "reload", "Перезагрузить приложение")
before_reload = adb("shell", "pidof", "-s", "com.cinebarmix").strip()
assert before_reload.isdigit(), before_reload
move("DPAD_CENTER", "reloaded", "Главная")
time.sleep(1.6)
move("DPAD_RIGHT", "filtered-hero", "Смотреть")
home = (out / "filtered-hero.xml").read_text()
assert "Большой Бак" in home and "Слёзы стали" not in home
after_reload = adb("shell", "pidof", "-s", "com.cinebarmix").strip()
assert after_reload == before_reload, (before_reload, after_reload)
crashes = adb("logcat", "-b", "crash", "-d", "-v", "raw")
(out / "crash.log").write_text(crashes)
assert "Process: com.cinebarmix," not in crashes, crashes
print("MVP PASS persistent UHD catalog filter and restart")
