"""Screenshots for the store pages, from a rooted emulator (CI: screenshots.yml).

    python3 tools/shots/run.py AIReader.apk out/ [fa|en]
"""
import json
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from datetime import date, timedelta
from pathlib import Path
from xml.sax.saxutils import escape

PKG = "io.github.aliihjt.aireader"
DATA = f"/data/data/{PKG}"
HERE = Path(__file__).resolve().parent
LANG = sys.argv[3] if len(sys.argv) > 3 else "fa"
TEXT = {"fa": "golestan.txt", "en": "alice.txt"}[LANG]
BOOKS = {
    "fa": [("golestan", "گلستان", "سعدی", 420), ("hafez", "دیوان حافظ", "حافظ", 640), ("shahnameh", "شاهنامه", "فردوسی", 180),
           ("masnavi", "مثنوی معنوی", "مولوی", 60), ("rubaiyat", "رباعیات", "خیام", 1000)],
    "en": [("alice", "Alice’s Adventures in Wonderland", "Lewis Carroll", 420), ("pride", "Pride and Prejudice", "Jane Austen", 640),
           ("sherlock", "The Adventures of Sherlock Holmes", "Arthur Conan Doyle", 180), ("frankenstein", "Frankenstein", "Mary Shelley", 60),
           ("moby", "Moby-Dick", "Herman Melville", 1000)],
}[LANG]


def adb(*a, check=True):
    return subprocess.run(["adb", *a], check=check, capture_output=True, text=True).stdout


def sh(cmd, check=True):
    return adb("shell", cmd, check=check)


def prefs(theme):
    now = int(time.time() * 1000)
    lib = [{"uri": f"file://{DATA}/files/books/{k}.txt", "title": t, "type": "txt", "author": a, "pos": 0, "total": 1,
            "scroll": s, "opened": now - i * 3_600_000} for i, (k, t, a, s) in enumerate(BOOKS)]
    mins = {str(date.today() - timedelta(days=d)): m * 60 for d, m in enumerate([14, 25, 32, 21, 28, 40, 22, 0, 24, 31, 26])}
    s = {"lang": LANG, "theme": theme, "books": json.dumps(lib, ensure_ascii=False), "read_minutes": json.dumps(mins)}
    rows = "".join(f'<string name="{k}">{escape(v)}</string>' for k, v in s.items())
    return f'<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>{rows}<int name="read_goal" value="20" /></map>\n'


def seed(theme):
    sh(f"am force-stop {PKG}")
    Path("/tmp/p.xml").write_text(prefs(theme), encoding="utf-8")
    owner = sh(f"stat -c %u {DATA}").strip()
    sh(f"mkdir -p {DATA}/shared_prefs {DATA}/files/books")
    adb("push", "/tmp/p.xml", f"{DATA}/shared_prefs/aireader.xml")
    for k, *_ in BOOKS:
        adb("push", str(HERE / TEXT), f"{DATA}/files/books/{k}.txt")
    sh(f"chown -R {owner}:{owner} {DATA}/shared_prefs {DATA}/files; restorecon -R {DATA}")


def start(activity, extra=""):
    print(sh(f"am start -W -n {PKG}/.{activity} {extra}"))
    time.sleep(4)


def screen():
    for _ in range(5):  # uiautomator is sometimes killed on a busy emulator
        sh("uiautomator dump /sdcard/ui.xml", check=False)
        xml = sh("cat /sdcard/ui.xml; rm -f /sdcard/ui.xml", check=False)
        if xml.startswith("<?xml"):
            return list(ET.fromstring(xml).iter("node"))
        time.sleep(4)
    raise SystemExit("uiautomator gave no screen")


def tap(label):
    for swipe in ("", "input swipe 300 {y} 900 {y} 300", "input swipe 900 {y} 300 {y} 300", "input swipe 900 {y} 300 {y} 300"):
        if swipe:  # the reader's toolbar scrolls sideways
            sh(swipe.replace("{y}", "230"))
            time.sleep(1)
        nodes = screen()
        for n in nodes:
            if label in (n.get("content-desc"), n.get("text")):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                if x2 - x1 < 20:
                    continue
                sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
                time.sleep(3)
                return
    seen = [n.get("content-desc") or n.get("text") for n in nodes]
    raise SystemExit(f"{label!r} is not on the screen: {[s for s in seen if s]}")


def shot(out, name):
    with open(out / f"{name}.png", "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], check=True, stdout=f)
    print("saved", name)


def main():
    apk, out = sys.argv[1], Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    fa = json.loads((HERE.parent.parent / "i18n" / "fa.json").read_text(encoding="utf-8"))
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    adb("install", "-r", "-g", apk)
    sh("settings put global sysui_demo_allowed 1")
    for c in ("enter", "clock -e hhmm 1000", "battery -e level 100 -e plugged false", "notifications -e visible false",
              "network -e wifi show -e level 4 -e mobile hide"):
        sh(f"am broadcast -a com.android.systemui.demo -e command {c}")
    start("BooksActivity")  # makes the app's data folder
    seed("light")
    start("BooksActivity")
    shot(out, "1-home")
    book = f"--es uri file://{DATA}/files/books/{BOOKS[0][0]}.txt --es title '{BOOKS[0][1]}' --es type txt"
    start("ReaderActivity", book)
    shot(out, "2-reader")
    tap((fa["Ask {0}"] if LANG == "fa" else "Ask {0}").replace("{0}", "Claude"))
    shot(out, "3-ai")
    if LANG == "en":  # adb can't type Persian
        tap("Who is this character again?")
        sh("input text Alice")
        sh("input keyevent 66")
        time.sleep(4)
        shot(out, "7-who")
        print("who:", [n.get("text") for n in screen() if n.get("text")])
        tap("Ask Claude")
        shot(out, "check-asked")
        print("opened:", sh("dumpsys activity activities | grep -m3 -E 'claude|ResumedActivity|chooser'", check=False))
    seed("light")
    start("LibraryActivity")
    shot(out, "4-library")
    start("StatsActivity")
    shot(out, "5-stats")
    seed("dark")
    start("BooksActivity")
    shot(out, "6-dark")
    seed("light")
    start("SettingsActivity")
    for _ in range(6):
        sh("input swipe 500 1800 500 400 200")
    time.sleep(2)
    shot(out, "check-settings")
    crash = sh("logcat -d -b crash", check=False)
    if PKG in crash:
        raise SystemExit(crash)


main()
